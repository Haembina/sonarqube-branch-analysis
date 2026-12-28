/*
 * Copyright (C) 2020-2026 Marvin Wichmann, Michael Clarke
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

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.haembina.branchanalysis.almclient.ChangeRequestState;
import com.haembina.branchanalysis.almclient.JsonResponse;
import com.haembina.branchanalysis.almclient.bitbucket.insights.AnnotationUploadLimit;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsAnnotation;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsReport;
import com.haembina.branchanalysis.almclient.bitbucket.insights.DataValue;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CloudLink;
import com.haembina.branchanalysis.almclient.bitbucket.insights.ReportData;
import com.haembina.branchanalysis.almclient.bitbucket.insights.ReportStatus;
import com.haembina.branchanalysis.almclient.bitbucket.cloud.CloudAnnotation;
import com.haembina.branchanalysis.almclient.bitbucket.cloud.CloudCreateReportRequest;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static java.lang.String.format;
import static java.net.HttpURLConnection.HTTP_NOT_FOUND;

class BitbucketCloudClient implements BitbucketClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(BitbucketCloudClient.class);
    private static final MediaType APPLICATION_JSON_MEDIA_TYPE = MediaType.get("application/json");
    private static final String API_NAME = "Bitbucket Cloud";
    private static final String TITLE = "SonarQube";
    private static final String REPORTER = "SonarQube";
    private static final String LINK_TEXT = "Go to SonarQube";

    private final JsonMapper jsonMapper;
    private final OkHttpClient okHttpClient;
    private final BitbucketConfiguration bitbucketConfiguration;


    BitbucketCloudClient(JsonMapper jsonMapper, OkHttpClient okHttpClient, BitbucketConfiguration bitbucketConfiguration) {
        this.jsonMapper = jsonMapper;
        this.okHttpClient = okHttpClient;
        this.bitbucketConfiguration = bitbucketConfiguration;
    }

    static String negotiateBearerToken(String clientId, String clientSecret, JsonMapper jsonMapper, OkHttpClient okHttpClient) {
        Request request = new Request.Builder()
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8)))
                .url("https://bitbucket.org/site/oauth2/access_token")
                .post(RequestBody.create("grant_type=client_credentials", MediaType.parse("application/x-www-form-urlencoded")))
                .build();

        try (Response response = okHttpClient.newCall(request).execute()) {
            String json = response.body().string();
            return JsonResponse.read(API_NAME, () -> jsonMapper.readValue(json, BitbucketCloudClient.AuthToken.class)).getAccessToken();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not retrieve bearer token", ex);
        }
    }

    @Override
    public CodeInsightsAnnotation createCodeInsightsAnnotation(String issueKey, int line, String issueUrl, String message,
                                                               String path, String severity, String type) {
        return new CloudAnnotation(issueKey,
                line,
                issueUrl,
                message,
                path,
                severity,
                type);
    }

    @Override
    public CodeInsightsReport createCodeInsightsReport(List<ReportData> reportData, String reportDescription,
                                                       Instant creationDate, String dashboardUrl, String logoUrl,
                                                       ReportStatus status) {
        return new CloudCreateReportRequest(
                reportData,
                reportDescription,
                TITLE,
                REPORTER,
                creationDate,
                dashboardUrl, // you need to change this to a real https URL for local debugging since localhost will get declined by the API
                logoUrl,
                "COVERAGE",
                ReportStatus.FAILED == status ? "FAILED" : "PASSED"
        );
    }

    @Override
    public void deleteAnnotations(String commitSha, String reportKey) {
        // not needed here.
    }

    @Override
    public void uploadAnnotations(String commit, Set<CodeInsightsAnnotation> baseAnnotations, String reportKey) throws IOException {
        Set<CloudAnnotation> annotations = baseAnnotations.stream().map(CloudAnnotation.class::cast).collect(Collectors.toSet());

        if (annotations.isEmpty()) {
            return;
        }

        Request req = new Request.Builder()
                .post(RequestBody.create(jsonMapper.writeValueAsString(annotations), APPLICATION_JSON_MEDIA_TYPE))
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s/commit/%s/reports/%s/annotations", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(), commit, reportKey))
                .build();

        LOGGER.info("Creating annotations on bitbucket cloud");
        LOGGER.atDebug().setMessage("Create annotations: {}").addArgument(() -> {
            try {
                return jsonMapper.writeValueAsString(annotations);
            } catch (JacksonException e) {
                return "An error occurred whilst converting annotations to JSON: " + e.getClass().getName() + ": " + e.getMessage();
            }
        }).log();


        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public DataValue createLinkDataValue(String dashboardUrl) {
        return new CloudLink(LINK_TEXT, dashboardUrl);
    }

    @Override
    public void uploadReport(String commit, CodeInsightsReport codeInsightReport, String reportKey) throws IOException {
        deleteExistingReport(commit, reportKey);

        String targetUrl = format("https://api.bitbucket.org/2.0/repositories/%s/%s/commit/%s/reports/%s", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(), commit, reportKey);
        String body = jsonMapper.writeValueAsString(codeInsightReport);
        Request req = new Request.Builder()
                .put(RequestBody.create(body, APPLICATION_JSON_MEDIA_TYPE))
                .url(targetUrl)
                .build();

        LOGGER.info("Create report on bitbucket cloud: {}", targetUrl);
        LOGGER.debug("Create report: {}", body);

        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public boolean supportsCodeInsights() {
        return true;
    }

    @Override
    public AnnotationUploadLimit getAnnotationUploadLimit() {
        return new AnnotationUploadLimit(100, 1000);
    }

    @Override
    public Repository retrieveRepository() throws IOException {
        Request req = new Request.Builder()
                .get()
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository()))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);

            String json = response.body().string();
            return JsonResponse.read(API_NAME, () -> jsonMapper.reader().forType(Repository.class).readValue(json));
        }
    }

    @Override
    public void submitBuildStatus(String commitSha, BuildStatus buildStatus) throws IOException {
        Request req = new Request.Builder()
                .post(RequestBody.create(jsonMapper.writeValueAsString(buildStatus), APPLICATION_JSON_MEDIA_TYPE))
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s/commit/%s/statuses/build", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(), commitSha))
                .build();

        LOGGER.info("Submitting build status to bitbucket cloud");

        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
        }
    }

    @Override
    public String normaliseReportKey(String reportKey) {
        return reportKey;
    }

    void deleteExistingReport(String commit, String reportKey) throws IOException {
        Request req = new Request.Builder()
                .delete()
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s/commit/%s/reports/%s", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(), commit, reportKey))
                .build();

        LOGGER.info("Deleting existing reports on bitbucket cloud");

        try (Response response = okHttpClient.newCall(req).execute()) {
            LOGGER.debug("Got status code {} when deleting existing report with key {}", response.code(), reportKey);
            // we don't need to validate the output here since most of the time this call will just return a 404
        }
    }

    @Override
    public ChangeRequestState retrievePullRequestState(String pullRequestId) throws IOException {
        Request req = new Request.Builder()
                .get()
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s/pullrequests/%s", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(), pullRequestId))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            validate(response);
            JsonNode pullRequest = readTree(response);
            return "OPEN".equals(pullRequest.path("state").asString())
                ? ChangeRequestState.OPEN
                : ChangeRequestState.closedAt(pullRequest.path("updated_on").asString(null));
        }
    }

    @Override
    public Optional<String> retrieveBranchHead(String branch) throws IOException {
        Request req = new Request.Builder()
                .get()
                .url(format("https://api.bitbucket.org/2.0/repositories/%s/%s/refs/branches/%s", bitbucketConfiguration.getProject(), bitbucketConfiguration.getRepository(),
                    URLEncoder.encode(branch, StandardCharsets.UTF_8)))
                .build();
        try (Response response = okHttpClient.newCall(req).execute()) {
            return response.code() == HTTP_NOT_FOUND ? Optional.empty() : Optional.of(branchHash(response));
        }
    }

    private String branchHash(Response response) throws IOException {
        validate(response);
        return readTree(response).path("target").path("hash").asString();
    }

    private JsonNode readTree(Response response) throws IOException {
        String json = response.body().string();
        return JsonResponse.read(API_NAME, () -> jsonMapper.readTree(json));
    }

    void validate(Response response) throws IOException {
        if (!response.isSuccessful()) {
            throw new BitbucketCloudException(response.code(), response.body().string());
        }
    }

    private static class AuthToken {

        private final String accessToken;

        @JsonCreator
        AuthToken(@JsonProperty("access_token") String accessToken) {
            this.accessToken = accessToken;
        }

        String getAccessToken() {
            return accessToken;
        }
    }
}
