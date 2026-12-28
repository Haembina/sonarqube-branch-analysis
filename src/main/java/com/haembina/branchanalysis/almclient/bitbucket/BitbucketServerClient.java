/*
 * Copyright (C) 2020-2026 Mathias Åhsberg, Michael Clarke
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
package com.haembina.branchanalysis.almclient.bitbucket;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.haembina.branchanalysis.almclient.ChangeRequestState;
import com.haembina.branchanalysis.almclient.JsonResponse;
import com.haembina.branchanalysis.almclient.bitbucket.insights.AnnotationUploadLimit;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsAnnotation;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsReport;
import com.haembina.branchanalysis.almclient.bitbucket.insights.DataValue;
import com.haembina.branchanalysis.almclient.bitbucket.insights.Link;
import com.haembina.branchanalysis.almclient.bitbucket.insights.ReportData;
import com.haembina.branchanalysis.almclient.bitbucket.insights.ReportStatus;
import com.haembina.branchanalysis.almclient.bitbucket.server.Annotation;
import com.haembina.branchanalysis.almclient.bitbucket.server.BitbucketServerConfiguration;
import com.haembina.branchanalysis.almclient.bitbucket.server.CreateAnnotationsRequest;
import com.haembina.branchanalysis.almclient.bitbucket.server.CreateReportRequest;
import com.haembina.branchanalysis.almclient.bitbucket.server.ErrorResponse;
import com.haembina.branchanalysis.almclient.bitbucket.server.ServerProperties;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.String.format;

class BitbucketServerClient implements BitbucketClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(BitbucketServerClient.class);
    private static final MediaType APPLICATION_JSON_MEDIA_TYPE = MediaType.get("application/json");
    private static final String API_NAME = "Bitbucket Server";
    private static final String TITLE = "SonarQube";
    private static final String REPORTER = "SonarQube";
    private static final String LINK_TEXT = "Go to SonarQube";
    private static final String X_ATLASSIAN_TOKEN_HEADER_NAME = "x-atlassian-token";
    private static final String NO_CHECK_HEADER_VALUE = "no-check";

    private final BitbucketServerConfiguration config;
    private final JsonMapper jsonMapper;
    private final OkHttpClient okHttpClient;

    BitbucketServerClient(BitbucketServerConfiguration config, JsonMapper jsonMapper, OkHttpClient okHttpClient) {
        this.config = config;
        this.jsonMapper = jsonMapper;
        this.okHttpClient = okHttpClient;
    }

    @Override
    public CodeInsightsAnnotation createCodeInsightsAnnotation(String issueKey, int line, String issueUrl, String message, String path, String severity, String type) {
        return new Annotation(issueKey,
                line,
                issueUrl,
                message,
                path,
                severity,
                type);
    }

    @Override
    public CodeInsightsReport createCodeInsightsReport(List<ReportData> reportData, String reportDescription, Instant creationDate, String dashboardUrl, String logoUrl, ReportStatus status) {
        return new CreateReportRequest(
                reportData,
                reportDescription,
                TITLE,
                REPORTER,
                creationDate,
                dashboardUrl,
                logoUrl,
                ReportStatus.FAILED == status ? "FAIL" : "PASS"
        );
    }

    @Override
    public void deleteAnnotations(String commit, String reportKey) throws IOException {
        Request req = new Request.Builder()
                .delete()
                .header(X_ATLASSIAN_TOKEN_HEADER_NAME, NO_CHECK_HEADER_VALUE)
                .url(format("%s/rest/insights/1.0/projects/%s/repos/%s/commits/%s/reports/%s/annotations", config.getUrl(), config.getProject(), config.getRepository(), commit, reportKey))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public void uploadAnnotations(String commit, Set<CodeInsightsAnnotation> annotations, String reportKey) throws IOException {
        if (annotations.isEmpty()) {
            return;
        }
        Set<Annotation> annotationSet = annotations.stream().map(Annotation.class::cast).collect(Collectors.toSet());
        CreateAnnotationsRequest request = new CreateAnnotationsRequest(annotationSet);
        Request req = new Request.Builder()
                .post(RequestBody.create(jsonMapper.writeValueAsString(request), APPLICATION_JSON_MEDIA_TYPE))
                .url(format("%s/rest/insights/1.0/projects/%s/repos/%s/commits/%s/reports/%s/annotations", config.getUrl(), config.getProject(), config.getRepository(), commit, reportKey))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public DataValue createLinkDataValue(String dashboardUrl) {
        return new Link(LINK_TEXT, dashboardUrl);
    }

    @Override
    public void uploadReport(String commit, CodeInsightsReport codeInsightReport, String reportKey) throws IOException {
        String body = jsonMapper.writeValueAsString(codeInsightReport);
        Request req = new Request.Builder()
                .put(RequestBody.create(body, APPLICATION_JSON_MEDIA_TYPE))
                .url(format("%s/rest/insights/1.0/projects/%s/repos/%s/commits/%s/reports/%s", config.getUrl(), config.getProject(), config.getRepository(), commit, reportKey))
                .build();

        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public boolean supportsCodeInsights() {
        try {
            ServerProperties server = getServerProperties();
            LOGGER.atDebug()
                    .setMessage("Your Bitbucket Server installation is version {}")
                    .addArgument(server::getVersion)
                    .log();
            if (server.hasCodeInsightsApi()) {
                return true;
            } else {
                LOGGER.atInfo().setMessage("Bitbucket Server version is too old. {} is the minimum version that supports Code Insights")
                        .addArgument(ServerProperties.CODE_INSIGHT_VERSION)
                        .log();
            }
        } catch (IOException e) {
            LOGGER.error("Could not determine Bitbucket Server version", e);
            return false;
        }
        return false;
    }

    @Override
    public AnnotationUploadLimit getAnnotationUploadLimit() {
        return new AnnotationUploadLimit(1000, 1000);
    }

    @Override
    public Repository retrieveRepository() throws IOException {
        Request req = new Request.Builder()
                .get()
                .header(X_ATLASSIAN_TOKEN_HEADER_NAME, NO_CHECK_HEADER_VALUE)
                .url(format("%s/rest/api/1.0/projects/%s/repos/%s", config.getUrl(), config.getProject(), config.getRepository()))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);

            try (ResponseBody responseBody = response.body()) {
                return readResponse(responseBody, Repository.class);
            }
        }
    }

    @Override
    public void submitBuildStatus(String commitSha, BuildStatus buildStatus) throws IOException {
        Request req = new Request.Builder()
                .post(RequestBody.create(jsonMapper.writeValueAsString(buildStatus), APPLICATION_JSON_MEDIA_TYPE))
                .url(format("%s/rest/api/1.0/projects/%s/repos/%s/commits/%s/builds", config.getUrl(), config.getProject(), config.getRepository(), commitSha))
                .build();

        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public String normaliseReportKey(String reportKey) {
        if (reportKey.length() <= 50) {
            return reportKey;
        }
        return "t-" + reportKey.substring(reportKey.length() - 48);
    }

    public ServerProperties getServerProperties() throws IOException {
        Request req = new Request.Builder()
                .get()
                .header(X_ATLASSIAN_TOKEN_HEADER_NAME, NO_CHECK_HEADER_VALUE)
                .url(format("%s/rest/api/1.0/application-properties", config.getUrl()))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);

            try (ResponseBody responseBody = response.body()) {
                return readResponse(responseBody, ServerProperties.class);
            }
        }
    }

    @Override
    public ChangeRequestState retrievePullRequestState(String pullRequestId) throws IOException {
        JsonNode pullRequest = readTree(format("%s/rest/api/1.0/projects/%s/repos/%s/pull-requests/%s", config.getUrl(), config.getProject(), config.getRepository(), pullRequestId));
        if ("OPEN".equals(pullRequest.path("state").asString())) {
            return ChangeRequestState.OPEN;
        }
        return ChangeRequestState.closedAtMillis(pullRequest.path("closedDate").asLong());
    }

    @Override
    public Optional<String> retrieveBranchHead(String branch) throws IOException {
        JsonNode branches = readTree(format("%s/rest/api/1.0/projects/%s/repos/%s/branches?filterText=%s", config.getUrl(), config.getProject(), config.getRepository(),
            URLEncoder.encode(branch, StandardCharsets.UTF_8)));
        for (JsonNode candidate : branches.path("values")) {
            if (branch.equals(candidate.path("displayId").asString())) {
                return Optional.of(candidate.path("latestCommit").asString());
            }
        }
        return Optional.empty();
    }

    private JsonNode readTree(String url) throws IOException {
        Request req = new Request.Builder()
                .get()
                .header(X_ATLASSIAN_TOKEN_HEADER_NAME, NO_CHECK_HEADER_VALUE)
                .url(url)
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);

            try (ResponseBody responseBody = response.body()) {
                String json = responseBody.string();
                return JsonResponse.read(API_NAME, () -> jsonMapper.readTree(json));
            }
        }
    }

    private <T> T readResponse(ResponseBody responseBody, Class<T> type) throws IOException {
        String json = responseBody.string();
        return JsonResponse.read(API_NAME, () -> jsonMapper.reader().forType(type).readValue(json));
    }

    void validate(Response response) throws IOException {
        if (!response.isSuccessful()) {
            ErrorResponse errors;
            try (ResponseBody responseBody = response.body()) {
                errors = readResponse(responseBody, ErrorResponse.class);
            }
            throw new BitbucketException(response.code(), errors);
        }
    }
}
