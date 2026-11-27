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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sonar.api.server.ws.Request;
import org.sonar.api.server.ws.Response;
import org.sonar.db.DbClient;
import org.sonar.db.DbSession;
import org.sonar.db.component.BranchDao;
import org.sonar.db.component.BranchDto;
import org.sonar.db.component.BranchType;
import org.sonar.db.component.SnapshotDao;
import org.sonar.db.component.SnapshotDto;
import org.sonar.db.permission.ProjectPermission;
import org.sonar.db.project.ProjectDao;
import org.sonar.db.project.ProjectDto;
import org.sonar.server.user.UserSession;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MainStateActionTest {

    private static final long ANALYZED = 1_760_000_000_000L;
    private static final long WAIT_SECONDS = 5;

    private final DbClient dbClient = mock();
    private final DbSession dbSession = mock();
    private final ProjectDao projectDao = mock();
    private final BranchDao branchDao = mock();
    private final SnapshotDao snapshotDao = mock();
    private final UserSession userSession = mock();
    private final MainHeadReader mainHeadReader = mock();
    private final Request request = mock();
    private final Response response = mock();
    private final Response.Stream stream = mock();
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final ProjectDto first = new ProjectDto().setUuid("first-uuid").setKey("first");
    private final ProjectDto second = new ProjectDto().setUuid("second-uuid").setKey("second");
    private final MainStateAction underTest = new MainStateAction(dbClient, userSession, mainHeadReader);

    @BeforeEach
    void setUp() {
        when(dbClient.openSession(false)).thenReturn(dbSession);
        when(dbClient.projectDao()).thenReturn(projectDao);
        when(dbClient.branchDao()).thenReturn(branchDao);
        when(dbClient.snapshotDao()).thenReturn(snapshotDao);
        when(request.mandatoryParamAsStrings(FreshnessRequests.PROJECTS_PARAMETER)).thenReturn(List.of("first", "second"));
        when(projectDao.selectProjectsByKeys(dbSession, List.of("first", "second"))).thenReturn(List.of(first, second));
        when(userSession.keepAuthorizedEntities(ProjectPermission.USER, List.of(first, second))).thenReturn(List.of(first, second));
        when(branchDao.selectByProject(eq(dbSession), any())).thenReturn(List.of());
        when(response.stream()).thenReturn(stream);
        when(stream.output()).thenReturn(output);
    }

    private void mainAnalyzedAt(ProjectDto project, String revision) {
        BranchDto main = new BranchDto().setUuid(project.getKey() + "-main").setKey("main").setBranchType(BranchType.BRANCH).setIsMain(true);
        BranchDto feature = new BranchDto().setUuid(project.getKey() + "-feature").setKey("feature").setBranchType(BranchType.BRANCH).setIsMain(false);
        when(branchDao.selectByProject(dbSession, project)).thenReturn(List.of(feature, main));
        List<SnapshotDto> snapshots = revision == null ? List.of()
            : List.of(new SnapshotDto().setRootComponentUuid(main.getUuid()).setAnalysisDate(ANALYZED).setRevision(revision));
        when(snapshotDao.selectLastAnalysesByRootComponentUuids(dbSession, List.of(main.getUuid()))).thenReturn(snapshots);
    }

    private String answer() throws IOException {
        underTest.handle(request, response);
        verify(stream).setMediaType("application/json");
        return output.toString(StandardCharsets.UTF_8);
    }

    @Test
    void saysWhetherEachProjectsMainMovedSinceItsLastAnalysis() throws IOException {
        mainAnalyzedAt(first, "abc123");
        mainAnalyzedAt(second, "def456");
        when(mainHeadReader.read(dbSession, first, "main")).thenReturn(Optional.of("abc123"));
        when(mainHeadReader.read(dbSession, second, "main")).thenReturn(Optional.of("fff999"));

        assertThat(answer()).isEqualTo("{\"projects\":[{\"key\":\"first\",\"mainState\":\"CURRENT\"},"
            + "{\"key\":\"second\",\"mainState\":\"MOVED\"}]}");
    }

    @Test
    void readsTheForgeHeadsConcurrently() throws IOException {
        mainAnalyzedAt(first, "abc123");
        mainAnalyzedAt(second, "def456");
        CountDownLatch bothReading = new CountDownLatch(2);
        when(mainHeadReader.read(eq(dbSession), any(), eq("main"))).thenAnswer(invocation -> {
            bothReading.countDown();
            return Optional.of(bothReading.await(WAIT_SECONDS, TimeUnit.SECONDS) ? "abc123" : "timed-out");
        });

        assertThat(answer()).isEqualTo("{\"projects\":[{\"key\":\"first\",\"mainState\":\"CURRENT\"},"
            + "{\"key\":\"second\",\"mainState\":\"MOVED\"}]}");
    }

    @Test
    void cannotTellWhenTheForgeGivesNoHead() throws IOException {
        mainAnalyzedAt(first, "abc123");
        when(mainHeadReader.read(dbSession, first, "main")).thenReturn(Optional.empty());

        assertThat(answer()).contains("{\"key\":\"first\",\"mainState\":\"UNKNOWN\"}");
    }

    @Test
    void cannotTellWithoutAnAnalyzedRevisionAndAsksNoForge() throws IOException {
        mainAnalyzedAt(first, null);
        mainAnalyzedAt(second, null);
        when(snapshotDao.selectLastAnalysesByRootComponentUuids(dbSession, List.of("second-main")))
            .thenReturn(List.of(new SnapshotDto().setRootComponentUuid("second-main").setAnalysisDate(ANALYZED)));

        assertThat(answer()).isEqualTo("{\"projects\":[{\"key\":\"first\",\"mainState\":\"UNKNOWN\"},"
            + "{\"key\":\"second\",\"mainState\":\"UNKNOWN\"}]}");
        verify(mainHeadReader, never()).read(any(), any(), any());
    }

    @Test
    void cannotTellForAProjectWithNoMainBranch() throws IOException {
        assertThat(answer()).isEqualTo("{\"projects\":[{\"key\":\"first\",\"mainState\":\"UNKNOWN\"},"
            + "{\"key\":\"second\",\"mainState\":\"UNKNOWN\"}]}");
    }

    @Test
    void leavesOutProjectsTheUserCannotBrowse() throws IOException {
        when(userSession.keepAuthorizedEntities(ProjectPermission.USER, List.of(first, second))).thenReturn(List.of());

        assertThat(answer()).isEqualTo("{\"projects\":[]}");
    }

    @Test
    void namesItsReaderThreadsAndLetsTheServerStopWithoutThem() {
        Thread thread = MainStateAction.readerThread(() -> {
        });

        assertThat(thread.getName()).isEqualTo(MainStateAction.THREAD_NAME);
        assertThat(thread.isDaemon()).isTrue();
    }
}
