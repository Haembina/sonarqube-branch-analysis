/*
 * Copyright (C) 2026 Haembina
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301, USA.
 *
 */
package com.haembina.branchanalysis.server.freshness;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.sonar.api.server.ws.Request;
import org.sonar.api.server.ws.RequestHandler;
import org.sonar.api.server.ws.Response;
import org.sonar.db.DbClient;
import org.sonar.db.DbSession;
import org.sonar.db.component.BranchDto;
import org.sonar.db.component.SnapshotDto;
import org.sonar.db.project.ProjectDto;
import org.sonar.server.user.UserSession;

public class MainStateAction implements RequestHandler {

    static final int MAX_CONCURRENT_READS = 8;
    static final String THREAD_NAME = "haembina-main-head-reader";

    private final DbClient dbClient;
    private final UserSession userSession;
    private final MainHeadReader mainHeadReader;

    public MainStateAction(DbClient dbClient, UserSession userSession, MainHeadReader mainHeadReader) {
        this.dbClient = dbClient;
        this.userSession = userSession;
        this.mainHeadReader = mainHeadReader;
    }

    static Thread readerThread(Runnable runnable) {
        Thread thread = new Thread(runnable, THREAD_NAME);
        thread.setDaemon(true);
        return thread;
    }

    @Override
    public void handle(Request request, Response response) throws IOException {
        List<ProjectDto> projects;
        List<MainCommit> commits;
        try (DbSession dbSession = dbClient.openSession(false)) {
            projects = FreshnessRequests.visibleProjects(dbClient, userSession, dbSession, request);
            commits = projects.stream().flatMap(project -> mainCommit(dbSession, project).stream()).toList();
        }
        Map<String, MainState> states = readAll(commits);
        FreshnessRequests.write(response, new MainStateResponse(projects.stream()
            .map(project -> new ProjectMainState(project.getKey(), states.getOrDefault(project.getKey(), MainState.UNKNOWN)))
            .toList()));
    }

    private Optional<MainCommit> mainCommit(DbSession dbSession, ProjectDto project) {
        return dbClient.branchDao().selectByProject(dbSession, project).stream().filter(BranchDto::isMain).findFirst()
            .flatMap(main -> dbClient.snapshotDao().selectLastAnalysesByRootComponentUuids(dbSession, List.of(main.getUuid())).stream()
                .findFirst()
                .map(SnapshotDto::getRevision)
                .map(revision -> new MainCommit(project, main.getKey(), revision)));
    }

    private Map<String, MainState> readAll(List<MainCommit> commits) {
        if (commits.isEmpty()) {
            return Map.of();
        }
        try (ExecutorService pool = Executors.newFixedThreadPool(Math.min(MAX_CONCURRENT_READS, commits.size()), MainStateAction::readerThread)) {
            List<CompletableFuture<ProjectMainState>> reads = commits.stream()
                .map(commit -> CompletableFuture.supplyAsync(() -> read(commit), pool))
                .toList();
            return reads.stream().map(CompletableFuture::join)
                .collect(Collectors.toMap(ProjectMainState::key, ProjectMainState::mainState));
        }
    }

    private ProjectMainState read(MainCommit commit) {
        try (DbSession dbSession = dbClient.openSession(false)) {
            MainState state = mainHeadReader.read(dbSession, commit.project(), commit.branch())
                .map(head -> head.equals(commit.revision()) ? MainState.CURRENT : MainState.MOVED)
                .orElse(MainState.UNKNOWN);
            return new ProjectMainState(commit.project().getKey(), state);
        }
    }

    private record MainCommit(ProjectDto project, String branch, String revision) {
    }

    record MainStateResponse(List<ProjectMainState> projects) {
    }

    record ProjectMainState(String key, MainState mainState) {
    }

    enum MainState {
        CURRENT, MOVED, UNKNOWN
    }
}
