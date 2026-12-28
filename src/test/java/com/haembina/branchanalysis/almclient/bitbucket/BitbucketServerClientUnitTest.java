/*
 * Copyright (C) 2021-2026 Michael Clarke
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

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ObjectReader;
import com.haembina.branchanalysis.almclient.ChangeRequestState;
import com.haembina.branchanalysis.almclient.bitbucket.insights.AnnotationUploadLimit;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsAnnotation;
import com.haembina.branchanalysis.almclient.bitbucket.insights.CodeInsightsReport;
import com.haembina.branchanalysis.almclient.bitbucket.insights.DataValue;
import com.haembina.branchanalysis.almclient.bitbucket.insights.Link;
import com.haembina.branchanalysis.almclient.bitbucket.insights.ReportStatus;
import com.haembina.branchanalysis.almclient.bitbucket.server.Annotation;
import com.haembina.branchanalysis.almclient.bitbucket.server.BitbucketServerConfiguration;
import com.haembina.branchanalysis.almclient.bitbucket.server.CreateReportRequest;
import com.haembina.branchanalysis.almclient.bitbucket.server.ErrorResponse;
import com.haembina.branchanalysis.almclient.bitbucket.server.ServerProperties;
import com.google.common.collect.Sets;
import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BitbucketServerClientUnitTest {

    private final JsonMapper mapper = spy();
    private final OkHttpClient client = mock();
    private final BitbucketServerClient underTest = new BitbucketServerClient(new BitbucketServerConfiguration("project", "repository", "https://my-server.org"), mapper, client);

    @Test
    void testSupportsCodeInsightsIsFalse() throws IOException {
        // given
        ServerProperties serverProperties = new ServerProperties("5.0");

        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("test");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ServerProperties.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(serverProperties);

        // when
        boolean result = underTest.supportsCodeInsights();

        // then
        assertFalse(result);
    }

    @Test
    void testSupportsCodeInsightsIsTrueWhenVersionEqual() throws IOException {
        // given
        ServerProperties serverProperties = new ServerProperties("5.15");

        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("test");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ServerProperties.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(serverProperties);

        // when
        boolean result = underTest.supportsCodeInsights();

        // then
        assertTrue(result);
    }

    @Test
    void testSupportsCodeInsightsIsTrueIfVersionIsHigher() throws IOException {
        // given
        ServerProperties serverProperties = new ServerProperties("6.0");

        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("test");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ServerProperties.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(serverProperties);

        // when
        boolean result = underTest.supportsCodeInsights();

        // then
        assertTrue(result);
    }

    @Test
    void testSupportsCodeInsightsIsFalseWhenException() throws IOException {
        // given
        Call call = mock();
        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenThrow(new IOException());

        // when
        boolean result = underTest.supportsCodeInsights();

        // then
        assertFalse(result);
    }

    @Test
    void testGetServerProperties() throws IOException {
        // given
        ServerProperties serverProperties = new ServerProperties("5.0");

        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("{version: '5.0'}");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ServerProperties.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(serverProperties);

        // when
        ServerProperties result = underTest.getServerProperties();

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertEquals("GET", request.method());
        assertEquals("https://my-server.org/rest/api/1.0/application-properties", request.url().toString());
        assertEquals("5.0", result.getVersion());
        assertEquals("no-check", request.header("x-atlassian-token"));
    }

    @Test
    void testUploadReport() throws IOException {
        // given
        CodeInsightsReport report = mock();
        Call call = mock();
        Response response = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);

        when(mapper.writeValueAsString(report)).thenReturn("{payload}");

        // when
        underTest.uploadReport("commit", report, "reportKey");

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertEquals("PUT", request.method());
        assertEquals("https://my-server.org/rest/insights/1.0/projects/project/repos/repository/commits/commit/reports/reportKey", request.url().toString());
    }

    @Test
    void testUploadReportFailsWithMessage() throws IOException {
        // given
        ErrorResponse.ErrorMessage error = new ErrorResponse.ErrorMessage("error!");
        ErrorResponse errorResponse = new ErrorResponse(Sets.newHashSet(error));

        CodeInsightsReport report = mock();
        Call call = mock();
        Response response = mock();
        ResponseBody responseBody = mock();
        ObjectReader reader = mock();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(false);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("error!");
        when(response.code()).thenReturn(400);

        when(mapper.writeValueAsString(report)).thenReturn("{payload}");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ErrorResponse.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(errorResponse);


        // when,then
        assertThatThrownBy(() -> underTest.uploadReport("commit", report, "reportKey"))
                .isInstanceOf(BitbucketException.class)
                .hasMessage("error!")
                .extracting(e -> ((BitbucketException) e).isError(400))
                .isEqualTo(true);
    }

    @Test
    void testUploadAnnotations() throws IOException {
        // given
        Annotation annotation = mock();
        when(annotation.getLine()).thenReturn(12);
        when(annotation.getMessage()).thenReturn("hello");
        when(annotation.getSeverity()).thenReturn("severe");
        when(annotation.getPath()).thenReturn("path");
        when(annotation.getExternalId()).thenReturn("external ID");
        when(annotation.getLink()).thenReturn("link");
        when(annotation.getType()).thenReturn("type");
        Set<CodeInsightsAnnotation> annotations = Sets.newHashSet(annotation);
        Call call = mock();
        Response response = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);

        // when
        underTest.uploadAnnotations("commit", annotations, "reportKey");

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertEquals("POST", request.method());
        assertEquals("https://my-server.org/rest/insights/1.0/projects/project/repos/repository/commits/commit/reports/reportKey/annotations", request.url().toString());

        try (Buffer bodyContent = new Buffer()) {
            request.body().writeTo(bodyContent);
            assertEquals("{\"annotations\":[{\"externalId\":\"external ID\",\"line\":12,\"type\":\"type\",\"link\":\"link\",\"message\":\"hello\",\"path\":\"path\",\"severity\":\"severe\"}]}", bodyContent.readUtf8());
        }
    }

    @Test
    void testUploadAnnotationsWithEmptyAnnotations() throws IOException {
        // given
        Set<CodeInsightsAnnotation> annotations = Sets.newHashSet();

        // when
        underTest.uploadAnnotations("commit", annotations, "reportKey");

        // then
        verify(client, never()).newCall(any());
    }

    @Test
    void testDeleteAnnotations() throws IOException {
        // given
        Call call = mock();
        Response response = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);

        // when
        underTest.deleteAnnotations("commit", "reportKey");

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertEquals("DELETE", request.method());
        assertEquals("https://my-server.org/rest/insights/1.0/projects/project/repos/repository/commits/commit/reports/reportKey/annotations", request.url().toString());
        assertEquals("no-check", request.header("x-atlassian-token"));
    }

    @Test
    void testCreateAnnotationForServer() {
        // given
        // when
        CodeInsightsAnnotation annotation = underTest.createCodeInsightsAnnotation("issueKey", 12, "http://localhost:9000/dashboard", "Failed", "/path/to/file", "MAJOR", "BUG");

        // then
        assertInstanceOf(Annotation.class, annotation);
        assertEquals("issueKey", ((Annotation) annotation).getExternalId());
        assertEquals(12, annotation.getLine());
        assertEquals("http://localhost:9000/dashboard", ((Annotation) annotation).getLink());
        assertEquals("/path/to/file", annotation.getPath());
        assertEquals("MAJOR", annotation.getSeverity());
        assertEquals("BUG", ((Annotation) annotation).getType());
    }

    @Test
    void testCreateDataLinkForServer() {
        // given
        // when
        DataValue data = underTest.createLinkDataValue("https://localhost:9000/any/project");

        // then
        assertInstanceOf(Link.class, data);
        assertEquals("https://localhost:9000/any/project", ((Link) data).getHref());
    }

    @Test
    void testUploadLimit() {
        // given
        // when
        AnnotationUploadLimit annotationUploadLimit = underTest.getAnnotationUploadLimit();

        // then
        assertEquals(1000, annotationUploadLimit.getAnnotationBatchSize());
        assertEquals(1000, annotationUploadLimit.getTotalAllowedAnnotations());
    }

    @Test
    void testCreateCloudReport() {
        // given

        // when
        CodeInsightsReport result = underTest.createCodeInsightsReport(new ArrayList<>(), "reportDescription", Instant.now(), "dashboardUrl", "logoUrl", ReportStatus.FAILED);

        // then
        assertInstanceOf(CreateReportRequest.class, result);
        assertEquals(0, result.getData().size());
        assertEquals("reportDescription", result.getDetails());
        assertEquals("dashboardUrl", result.getLink());
        assertEquals("logoUrl", ((CreateReportRequest) result).getLogoUrl());
        assertEquals("FAIL", result.getResult());
    }

    @Test
    void testCreateServerReportForPassedGate() {
        CodeInsightsReport result = underTest.createCodeInsightsReport(new ArrayList<>(), "reportDescription", Instant.now(), "dashboardUrl", "logoUrl", ReportStatus.PASSED);

        assertEquals("PASS", result.getResult());
    }

    @Test
    void shouldSubmitBuildStatusToServer() throws IOException {
        // given
        Call call = mock();
        Response response = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);

        when(mapper.writeValueAsString(any())).thenReturn("{payload}");

        BuildStatus buildStatus = new BuildStatus(BuildStatus.State.INPROGRESS, "key", "name", "url");

        // when
        underTest.submitBuildStatus("commit", buildStatus);

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.url()).hasToString("https://my-server.org/rest/api/1.0/projects/project/repos/repository/commits/commit/builds");

        verify(mapper).writeValueAsString(buildStatus);
    }

    @CsvSource({"shortReportKey, shortReportKey", "fiftyCharactersLongReportKey123456789012, fiftyCharactersLongReportKey123456789012",
            "exactlyFiftyCharactersLongReportKey123456789012345, exactlyFiftyCharactersLongReportKey123456789012345",
            "moreThanFiftyCharactersLongReportKey12345678901234567890, t-FiftyCharactersLongReportKey12345678901234567890"})
    @ParameterizedTest
   void shouldNormaliseReportKeyToFiftyCharacters(String input, String expected) {
        String result = underTest.normaliseReportKey(input);

        assertThat(result).hasSizeLessThanOrEqualTo(50)
                .isEqualTo(expected);
    }


    @Test
    void shouldRetrieveRepositoryForServer() throws IOException {
        // given
        Repository repository = new Repository("repo-slug");

        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();

        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("{\"slug\": \"repo-slug\"}");

        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(Repository.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(repository);

        // when
        Repository result = underTest.retrieveRepository();

        // then
        verify(client).newCall(captor.capture());
        Request request = captor.getValue();
        assertEquals("GET", request.method());
        assertEquals("https://my-server.org/rest/api/1.0/projects/project/repos/repository", request.url().toString());
        assertEquals("repo-slug", result.getSlug());
        assertEquals("no-check", request.header("x-atlassian-token"));
    }

    static Stream<Arguments> requestsRejectedByTheServer() {
        return Stream.of(
                Arguments.of("deleteAnnotations", (ServerCall) client -> client.deleteAnnotations("commit", "reportKey")),
                Arguments.of("uploadAnnotations", (ServerCall) client -> client.uploadAnnotations("commit",
                        Set.of(client.createCodeInsightsAnnotation("issueKey", 12, "https://sonar/issue", "Failed", "/path", "MAJOR", "BUG")), "reportKey")),
                Arguments.of("retrieveRepository", (ServerCall) BitbucketServerClient::retrieveRepository),
                Arguments.of("submitBuildStatus", (ServerCall) client -> client.submitBuildStatus("commit",
                        new BuildStatus(BuildStatus.State.FAILED, "key", "name", "url"))),
                Arguments.of("getServerProperties", (ServerCall) BitbucketServerClient::getServerProperties),
                Arguments.of("retrievePullRequestState", (ServerCall) client -> client.retrievePullRequestState("5")),
                Arguments.of("retrieveBranchHead", (ServerCall) client -> client.retrieveBranchHead("main")));
    }

    private void respondWith(String json) throws IOException {
        Call call = mock();
        Response response = mock();
        ResponseBody responseBody = mock();
        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn(json);
    }

    private Request sentRequest() {
        ArgumentCaptor<Request> captor = ArgumentCaptor.captor();
        verify(client).newCall(captor.capture());
        return captor.getValue();
    }

    @Test
    void shouldReadAnOpenPullRequestAsOpen() throws IOException {
        respondWith("{\"id\":5,\"state\":\"OPEN\"}");

        assertThat(underTest.retrievePullRequestState("5")).isEqualTo(ChangeRequestState.OPEN);
        assertEquals("https://my-server.org/rest/api/1.0/projects/project/repos/repository/pull-requests/5", sentRequest().url().toString());
    }

    @Test
    void shouldReadAMergedPullRequestAsClosedWhenItClosed() throws IOException {
        respondWith("{\"id\":5,\"state\":\"MERGED\",\"closedDate\":1759312800000}");

        assertThat(underTest.retrievePullRequestState("5").closedTime()).contains(Instant.ofEpochMilli(1_759_312_800_000L));
    }

    @Test
    void shouldReadTheCommitOfTheBranchNamedExactly() throws IOException {
        respondWith("{\"values\":[{\"displayId\":\"feature/one-more\",\"latestCommit\":\"other\"},"
                + "{\"displayId\":\"feature/one\",\"latestCommit\":\"abc123\"}]}");

        assertThat(underTest.retrieveBranchHead("feature/one")).contains("abc123");
        assertEquals("https://my-server.org/rest/api/1.0/projects/project/repos/repository/branches?filterText=feature%2Fone",
                sentRequest().url().toString());
    }

    @Test
    void shouldReadNoCommitForADeletedBranch() throws IOException {
        respondWith("{\"values\":[]}");

        assertThat(underTest.retrieveBranchHead("gone")).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("requestsRejectedByTheServer")
    void shouldThrowTheServerErrorWhenARequestIsRejected(String name, ServerCall serverCall) throws IOException {
        Call call = mock();
        Response response = mock();
        ResponseBody responseBody = mock();
        ObjectReader reader = mock();
        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(false);
        when(response.code()).thenReturn(500);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("{}");
        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ErrorResponse.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(new ErrorResponse(Sets.newHashSet(new ErrorResponse.ErrorMessage("rejected"))));

        assertThatThrownBy(() -> serverCall.call(underTest))
                .isInstanceOf(BitbucketException.class)
                .hasMessage("rejected");
    }

    @CsvSource({"5.0, DEBUG, Your Bitbucket Server installation is version 5.0",
            "5.0, INFO, Bitbucket Server version is too old. 5.15 is the minimum version that supports Code Insights",
            "5.15, DEBUG, Your Bitbucket Server installation is version 5.15"})
    @ParameterizedTest
    void shouldLogTheServerVersionWhenCheckingForCodeInsights(String version, String level, String message) throws IOException {
        Call call = mock();
        Response response = mock();
        ObjectReader reader = mock();
        ResponseBody responseBody = mock();
        when(client.newCall(any())).thenReturn(call);
        when(call.execute()).thenReturn(response);
        when(response.isSuccessful()).thenReturn(true);
        when(response.body()).thenReturn(responseBody);
        when(responseBody.string()).thenReturn("{}");
        when(mapper.reader()).thenReturn(reader);
        when(reader.forType(ServerProperties.class)).thenReturn(reader);
        when(reader.readValue(any(String.class))).thenReturn(new ServerProperties(version));
        Logger clientLogger = (Logger) LoggerFactory.getLogger(BitbucketServerClient.class);
        Level previousLevel = clientLogger.getLevel();
        ListAppender<ILoggingEvent> logged = new ListAppender<>();
        logged.start();
        clientLogger.addAppender(logged);
        clientLogger.setLevel(Level.DEBUG);
        try {
            underTest.supportsCodeInsights();
        } finally {
            clientLogger.detachAppender(logged);
            clientLogger.setLevel(previousLevel);
        }

        assertThat(logged.list).filteredOn(event -> event.getLevel() == Level.toLevel(level))
                .extracting(ILoggingEvent::getFormattedMessage)
                .containsExactly(message);
    }

    @FunctionalInterface
    interface ServerCall {
        void call(BitbucketServerClient client) throws IOException;
    }

    @Test
    void shouldThrowAnIoExceptionWhenAResponseIsNotJson() throws IOException {
        respondWith("<html>");

        assertThatThrownBy(underTest::retrieveRepository).isExactlyInstanceOf(IOException.class)
                .hasMessageStartingWith("Could not read the Bitbucket Server response: ");
        assertThatThrownBy(() -> underTest.retrieveBranchHead("main")).isExactlyInstanceOf(IOException.class)
                .hasMessageStartingWith("Could not read the Bitbucket Server response: ");
    }

    @Test
    void shouldNotSupportCodeInsightsWhenTheVersionIsNotJson() throws IOException {
        respondWith("<html>");

        assertThat(underTest.supportsCodeInsights()).isFalse();
    }
}
