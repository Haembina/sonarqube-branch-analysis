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
package com.haembina.branchanalysis.ce.pullrequest.forge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.sonar.api.ce.posttask.QualityGate;
import org.sonar.db.alm.setting.AlmSettingDto;
import org.sonar.db.alm.setting.ProjectAlmSettingDto;

import com.haembina.branchanalysis.almclient.azuredevops.AzureDevopsClient;
import com.haembina.branchanalysis.almclient.azuredevops.AzureDevopsClientFactory;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.Comment;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThread;
import com.haembina.branchanalysis.almclient.azuredevops.ConnectionData;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CreateCommentRequest;
import com.haembina.branchanalysis.almclient.azuredevops.IdentityRef;
import com.haembina.branchanalysis.almclient.azuredevops.Project;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.PullRequest;
import com.haembina.branchanalysis.almclient.azuredevops.Repository;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThreadStatus;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentType;
import com.haembina.branchanalysis.ce.pullrequest.AnalysisDetails;
import com.haembina.branchanalysis.ce.pullrequest.DecorationSettings;
import com.haembina.branchanalysis.ce.pullrequest.markup.MarkdownFormatterFactory;
import com.haembina.branchanalysis.ce.pullrequest.report.AnalysisSummary;
import com.haembina.branchanalysis.ce.pullrequest.report.ReportGenerator;

class AzureDevOpsPullRequestDecoratorSummaryCommentTest {

    private static final String PROJECT = "azure-project";
    private static final String REPOSITORY = "azure-repo";
    private static final int PULL_REQUEST_ID = 321;
    private static final String USER_ID = "sonarqube";

    private final AzureDevopsClient client = mock();
    private final AzureDevopsClientFactory clientFactory = mock();
    private final ReportGenerator reportGenerator = mock();
    private final MarkdownFormatterFactory markdownFormatterFactory = mock();
    private final DecorationSettings decorationSettings = mock();
    private final AnalysisDetails analysisDetails = mock();
    private final AlmSettingDto almSettingDto = mock();
    private final ProjectAlmSettingDto projectAlmSettingDto = mock();

    private final AzureDevOpsPullRequestDecorator underTest = new AzureDevOpsPullRequestDecorator(mock(), clientFactory,
            reportGenerator, markdownFormatterFactory, decorationSettings);

    @BeforeEach
    void setUp() throws IOException {
        AnalysisSummary analysisSummary = mock();
        when(analysisSummary.format(markdownFormatterFactory)).thenReturn("new summary");
        when(reportGenerator.createAnalysisSummary(any())).thenReturn(analysisSummary);
        when(analysisDetails.getPullRequestId()).thenReturn(Integer.toString(PULL_REQUEST_ID));
        when(analysisDetails.getQualityGateStatus()).thenReturn(QualityGate.Status.ERROR);
        when(projectAlmSettingDto.getAlmSlug()).thenReturn(PROJECT);
        when(projectAlmSettingDto.getAlmRepo()).thenReturn(REPOSITORY);
        when(projectAlmSettingDto.getInlineAnnotationsEnabled()).thenReturn(false);
        when(clientFactory.createClient(any(), any())).thenReturn(client);
        when(client.getConnectionData()).thenReturn(new ConnectionData(new ConnectionData.Identity(USER_ID)));

        Project project = mock();
        when(project.getName()).thenReturn(PROJECT);
        Repository repository = mock();
        when(repository.getProject()).thenReturn(project);
        when(repository.getName()).thenReturn(REPOSITORY);
        when(repository.getRemoteUrl()).thenReturn("https://remote.url/path/to/repo");
        PullRequest pullRequest = mock();
        when(pullRequest.getId()).thenReturn(PULL_REQUEST_ID);
        when(pullRequest.getRepository()).thenReturn(repository);
        when(client.retrievePullRequest(any(), any(), anyInt())).thenReturn(pullRequest);
    }

    @Test
    void shouldReplaceThePreviousSummaryWhenInlineCommentsAreOff() throws IOException {
        CommentThread previous = summaryThread(7, CommentThreadStatus.ACTIVE);
        when(client.retrieveThreads(PROJECT, REPOSITORY, PULL_REQUEST_ID)).thenReturn(List.of(previous));

        decorate();

        verify(client).deletePullRequestThreadComment(PROJECT, REPOSITORY, PULL_REQUEST_ID, 7, 70);
        verify(client).createThread(eq(PROJECT), eq(REPOSITORY), eq(PULL_REQUEST_ID), any());
        verify(client, never()).editPullRequestThreadComment(any(), any(), anyInt(), anyInt(), anyInt(), any());
    }

    @ParameterizedTest
    @CsvSource({"OK, ACTIVE, 1, 0", "OK, CLOSED, 0, 0", "ERROR, CLOSED, 0, 1", "ERROR, ACTIVE, 0, 0"})
    void shouldEditTheSummaryAndLetItsThreadFollowTheQualityGate(QualityGate.Status status, CommentThreadStatus threadStatus,
                                                                 int timesResolved, int timesReopened) throws IOException {
        when(decorationSettings.isSummaryCommentEdited(DecorationSettings.AZURE_DEVOPS_SUMMARY_COMMENT_MODE)).thenReturn(true);
        when(analysisDetails.getQualityGateStatus()).thenReturn(status);
        CommentThread summary = summaryThread(7, threadStatus);
        when(client.retrieveThreads(PROJECT, REPOSITORY, PULL_REQUEST_ID)).thenReturn(List.of(summary));

        decorate();

        ArgumentCaptor<CreateCommentRequest> comment = ArgumentCaptor.captor();
        verify(client).editPullRequestThreadComment(eq(PROJECT), eq(REPOSITORY), eq(PULL_REQUEST_ID), eq(7), eq(70), comment.capture());
        assertThat(comment.getValue().getContent()).isEqualTo("new summary");
        verify(client, times(timesResolved)).resolvePullRequestThread(PROJECT, REPOSITORY, PULL_REQUEST_ID, 7);
        verify(client, times(timesReopened)).reopenPullRequestThread(PROJECT, REPOSITORY, PULL_REQUEST_ID, 7);
        verify(client, never()).createThread(any(), any(), anyInt(), any());
        verify(client, never()).deletePullRequestThreadComment(any(), any(), anyInt(), anyInt(), anyInt());
    }

    @Test
    void shouldReportASummaryAzureDevopsRefusedToEdit() throws IOException {
        when(decorationSettings.isSummaryCommentEdited(DecorationSettings.AZURE_DEVOPS_SUMMARY_COMMENT_MODE)).thenReturn(true);
        CommentThread summary = summaryThread(7, CommentThreadStatus.ACTIVE);
        when(client.retrieveThreads(PROJECT, REPOSITORY, PULL_REQUEST_ID)).thenReturn(List.of(summary));
        doThrow(new IOException("down")).when(client).editPullRequestThreadComment(any(), any(), anyInt(), anyInt(), anyInt(), any());

        assertThatThrownBy(this::decorate)
                .isExactlyInstanceOf(IllegalStateException.class)
                .hasMessage("Could not edit summary comment on Azure Devops")
                .hasCauseInstanceOf(IOException.class);
    }

    private void decorate() {
        underTest.decorateQualityGateStatus(analysisDetails, almSettingDto, projectAlmSettingDto);
    }

    private static CommentThread summaryThread(int id, CommentThreadStatus status) {
        IdentityRef author = mock();
        when(author.getId()).thenReturn(USER_ID);
        Comment comment = mock();
        when(comment.getId()).thenReturn(id * 10);
        when(comment.getAuthor()).thenReturn(author);
        when(comment.getCommentType()).thenReturn(CommentType.TEXT);
        when(comment.getContent()).thenReturn("Summary\n[View in SonarQube](http://host.domain/dashboard?id=projectKey&pullRequest=321)");
        CommentThread thread = mock();
        when(thread.getId()).thenReturn(id);
        when(thread.getStatus()).thenReturn(status);
        when(thread.getComments()).thenReturn(List.of(comment));
        return thread;
    }
}
