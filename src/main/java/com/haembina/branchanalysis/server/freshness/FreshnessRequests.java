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
import java.io.OutputStream;
import java.util.List;

import org.sonar.api.server.ws.Request;
import org.sonar.api.server.ws.Response;
import org.sonar.api.server.ws.WebService;
import org.sonar.db.DbClient;
import org.sonar.db.DbSession;
import org.sonar.db.permission.ProjectPermission;
import org.sonar.db.project.ProjectDto;
import org.sonar.server.user.UserSession;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

final class FreshnessRequests {

    static final String PROJECTS_PARAMETER = "projects";
    static final int MAX_PROJECTS = 100;

    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .defaultPropertyInclusion(JsonInclude.Value.construct(JsonInclude.Include.NON_NULL, JsonInclude.Include.USE_DEFAULTS))
        .build();

    private FreshnessRequests() {
    }

    static void defineProjects(WebService.NewAction action) {
        action.createParam(PROJECTS_PARAMETER)
            .setDescription("Comma-separated project keys")
            .setRequired(true)
            .setMaxValuesAllowed(MAX_PROJECTS);
    }

    static List<ProjectDto> visibleProjects(DbClient dbClient, UserSession userSession, DbSession dbSession, Request request) {
        List<String> keys = request.mandatoryParamAsStrings(PROJECTS_PARAMETER);
        return userSession.keepAuthorizedEntities(ProjectPermission.USER, dbClient.projectDao().selectProjectsByKeys(dbSession, keys));
    }

    static void write(Response response, Object body) throws IOException {
        Response.Stream stream = response.stream();
        stream.setMediaType("application/json");
        stream.setStatus(200);
        try (OutputStream output = stream.output()) {
            OBJECT_MAPPER.writeValue(output, body);
        }
    }
}
