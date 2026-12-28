/*
 * Copyright (C) 2021-2026 Michael Clarke, Sebastiaan Speck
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
package com.haembina.branchanalysis.almclient.azuredevops;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import com.haembina.branchanalysis.almclient.ChangeRequestState;
import com.haembina.branchanalysis.almclient.JsonResponse;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThread;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThreadResponse;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CreateCommentRequest;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CreateCommentThreadRequest;
import com.haembina.branchanalysis.almclient.azuredevops.status.GitPullRequestStatus;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.PullRequest;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.PullRequestIteration;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.PullRequestIterationList;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.UpdateCommentThreadStatusRequest;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThreadStatus;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.RequestBuilder;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

public class AzureDevopsRestClient implements AzureDevopsClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(AzureDevopsRestClient.class);
    private static final String API_VERSION = "4.1";
    private static final String API_VERSION_PREVIEW = API_VERSION + "-preview";

    private final String authToken;
    private final String apiUrl;
    private final JsonMapper jsonMapper;
    private final Supplier<CloseableHttpClient> httpClientFactory;

    AzureDevopsRestClient(String apiUrl, String authToken, JsonMapper jsonMapper, Supplier<CloseableHttpClient> httpClientFactory) {
        super();
        this.apiUrl = apiUrl;
        this.authToken = authToken;
        this.jsonMapper = jsonMapper;
        this.httpClientFactory = httpClientFactory;
    }

    @Override
    public void submitPullRequestStatus(String projectId, String repositoryName, int pullRequestId, GitPullRequestStatus status) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/statuses?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION_PREVIEW);
        execute(url, "post", jsonMapper.writeValueAsString(status), null);
    }

    @Override
    public Repository getRepository(String projectId, String repositoryName) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), API_VERSION);
        return execute(url, "get", null, Repository.class);
    }

    @Override
    public List<CommentThread> retrieveThreads(String projectId, String repositoryName, int pullRequestId) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        return Objects.requireNonNull(execute(url, "get", null, CommentThreadResponse.class)).getValue();
    }

    @Override
    public CommentThread createThread(String projectId, String repositoryName, int pullRequestId, CreateCommentThreadRequest thread) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        return execute(url, "post", jsonMapper.writeValueAsString(thread), CommentThread.class);
    }

    @Override
    public void addCommentToThread(String projectId, String repositoryName, int pullRequestId, int threadId, CreateCommentRequest comment) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads/%s/comments?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, threadId, API_VERSION);
        execute(url, "post", jsonMapper.writeValueAsString(comment), null);
    }

    @Override
    public void resolvePullRequestThread(String projectId, String repositoryName, int pullRequestId, int threadId) throws IOException {
        setPullRequestThreadStatus(projectId, repositoryName, pullRequestId, threadId, CommentThreadStatus.CLOSED);
    }

    @Override
    public void reopenPullRequestThread(String projectId, String repositoryName, int pullRequestId, int threadId) throws IOException {
        setPullRequestThreadStatus(projectId, repositoryName, pullRequestId, threadId, CommentThreadStatus.ACTIVE);
    }

    @Override
    public void editPullRequestThreadComment(String projectId, String repositoryName, int pullRequestId, int threadId, int commentId, CreateCommentRequest comment) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads/%s/comments/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, threadId, commentId, API_VERSION);
        execute(url, "patch", jsonMapper.writeValueAsString(comment), null);
    }

    private void setPullRequestThreadStatus(String projectId, String repositoryName, int pullRequestId, int threadId, CommentThreadStatus status) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, threadId, API_VERSION);

        UpdateCommentThreadStatusRequest commentThread = new UpdateCommentThreadStatusRequest(status);
        execute(url, "patch", jsonMapper.writeValueAsString(commentThread), null);
    }

    @Override
    public void deletePullRequestThreadComment(String projectId, String repositoryName, int pullRequestId, int threadId, int commentId) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/threads/%s/comments/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, threadId, commentId, API_VERSION);

        execute(url, "delete", null, null);
    }

    @Override
    public PullRequest retrievePullRequest(String projectId, String repositoryName, int pullRequestId) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        return execute(url, "get", null, PullRequest.class);
    }

    @Override
    public int retrievePullRequestIterationIdForCommit(String projectId, String repositoryName, int pullRequestId, String commitSha) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/iterations?includeCommits=true&api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        PullRequestIterationList iterationList = Objects.requireNonNull(execute(url, "get", null, PullRequestIterationList.class));
        return iterationList.getValue().stream()
                .filter(iteration -> iteration.getSourceRefCommit() != null && commitSha.equals(iteration.getSourceRefCommit().getCommitId()))
                .mapToInt(PullRequestIteration::getId)
                .findFirst()
                .orElse(1);
    }

    @Override
    public List<Commit> getPullRequestCommits(String projectId, String repositoryName, int pullRequestId) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s/commits?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        return Objects.requireNonNull(execute(url, "get", null, Commits.class)).getValue();
    }

    @Override
    public ConnectionData getConnectionData() throws IOException {
        String url = String.format("%s/_apis/ConnectionData?api-version=%s", apiUrl, API_VERSION_PREVIEW);
        return Objects.requireNonNull(execute(url, "get", null, ConnectionData.class));
    }


    @Override
    public ChangeRequestState retrievePullRequestState(String projectId, String repositoryName, int pullRequestId) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/pullRequests/%s?api-version=%s", apiUrl, encode(projectId), encode(repositoryName), pullRequestId, API_VERSION);
        JsonNode pullRequest = Objects.requireNonNull(execute(url, "get", null, JsonNode.class));
        if ("active".equals(pullRequest.path("status").asString())) {
            return ChangeRequestState.OPEN;
        }
        return ChangeRequestState.closedAt(pullRequest.path("closedDate").asString(null));
    }

    @Override
    public Optional<String> retrieveBranchHead(String projectId, String repositoryName, String branch) throws IOException {
        String url = String.format("%s/%s/_apis/git/repositories/%s/refs?filter=%s&api-version=%s", apiUrl, encode(projectId), encode(repositoryName), encode("heads/" + branch), API_VERSION);
        JsonNode refs = Objects.requireNonNull(execute(url, "get", null, JsonNode.class));
        String name = "refs/heads/" + branch;
        for (JsonNode ref : refs.path("value")) {
            if (name.equals(ref.path("name").asString())) {
                return Optional.of(ref.path("objectId").asString());
            }
        }
        return Optional.empty();
    }

    private <T> T execute(String url, String method, String content, Class<T> type) throws IOException {
        RequestBuilder requestBuilder = RequestBuilder.create(method.toUpperCase(Locale.ENGLISH))
                .setUri(url)
                .addHeader("Authorization", "Basic " + authToken)
                .addHeader("Content-type", ContentType.APPLICATION_JSON.withCharset(StandardCharsets.UTF_8).toString());

        Optional.ofNullable(content).ifPresent(body -> requestBuilder.setEntity(new StringEntity(body, StandardCharsets.UTF_8)));
        Optional.ofNullable(type).ifPresent(responseType -> requestBuilder.addHeader("Accept", ContentType.APPLICATION_JSON.getMimeType()));

        try (CloseableHttpClient httpClient = httpClientFactory.get()) {
            HttpResponse httpResponse = httpClient.execute(requestBuilder.build());

            validateResponse(httpResponse);

            return null == type ? null : readResponse(httpResponse, type);
        }
    }

    private <T> T readResponse(HttpResponse httpResponse, Class<T> type) throws IOException {
        String json = EntityUtils.toString(httpResponse.getEntity(), StandardCharsets.UTF_8);
        return JsonResponse.read("Azure DevOps", () -> jsonMapper.readValue(json, type));
    }

    private static void validateResponse(HttpResponse httpResponse) {
        if (httpResponse.getStatusLine().getStatusCode() == 200) {
            return;
        }

        LOGGER.atError().setMessage("Azure Devops response status did not match expected value. Expected: 200 {}{}{}{}")
                .addArgument(System::lineSeparator)
                .addArgument(httpResponse::getStatusLine)
                .addArgument(System::lineSeparator)
                .addArgument(() -> Optional.ofNullable(httpResponse.getEntity()).map(entity -> {
                    try {
                        return EntityUtils.toString(entity, StandardCharsets.UTF_8);
                    } catch (IOException ex) {
                        LOGGER.warn("Could not decode response entity", ex);
                        return "";
                    }
                }).orElse(""))
                .log();


        throw new IllegalStateException("An unexpected response code was returned from the Azure Devops API - Expected: 200, Got: " + httpResponse.getStatusLine().getStatusCode());
    }

    private static String encode(String input) {
        return URLEncoder.encode(input, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
