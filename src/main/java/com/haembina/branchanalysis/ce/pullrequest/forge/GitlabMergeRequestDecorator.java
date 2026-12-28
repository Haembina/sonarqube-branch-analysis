/*
 * Copyright (C) 2020-2025 Markus Heberling, Michael Clarke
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

import com.haembina.branchanalysis.almclient.gitlab.GitlabClient;
import com.haembina.branchanalysis.almclient.gitlab.GitlabClientFactory;
import com.haembina.branchanalysis.almclient.gitlab.GitlabReviewPublisher;
import com.haembina.branchanalysis.almclient.gitlab.Commit;
import com.haembina.branchanalysis.almclient.gitlab.CommitNote;
import com.haembina.branchanalysis.almclient.gitlab.Discussion;
import com.haembina.branchanalysis.almclient.gitlab.MergeRequest;
import com.haembina.branchanalysis.almclient.gitlab.MergeRequestNote;
import com.haembina.branchanalysis.almclient.gitlab.Note;
import com.haembina.branchanalysis.almclient.gitlab.PipelineStatus;
import com.haembina.branchanalysis.almclient.gitlab.User;
import com.haembina.branchanalysis.ce.pullrequest.AnalysisDetails;
import com.haembina.branchanalysis.ce.pullrequest.DecorationSettings;
import com.haembina.branchanalysis.ce.pullrequest.DiscussionAwarePullRequestDecorator;
import com.haembina.branchanalysis.ce.pullrequest.PostAnalysisIssueVisitor;
import com.haembina.branchanalysis.ce.pullrequest.markup.MarkdownFormatterFactory;
import com.haembina.branchanalysis.ce.pullrequest.report.AnalysisIssueSummary;
import com.haembina.branchanalysis.ce.pullrequest.report.AnalysisSummary;
import com.haembina.branchanalysis.ce.pullrequest.report.ReportGenerator;
import org.apache.commons.lang3.tuple.Pair;
import org.sonar.api.ce.posttask.QualityGate;
import org.sonar.ce.task.projectanalysis.scm.ScmInfoRepository;
import org.sonar.db.alm.setting.ALM;
import org.sonar.db.alm.setting.AlmSettingDto;
import org.sonar.db.alm.setting.ProjectAlmSettingDto;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

public class GitlabMergeRequestDecorator extends DiscussionAwarePullRequestDecorator<GitlabClient, MergeRequest, User, Discussion, Note> {

    public static final String PULLREQUEST_GITLAB_PROJECT_URL = "sonar.pullrequest.gitlab.projectUrl";
    public static final String PULLREQUEST_GITLAB_PIPELINE_ID =
            "com.haembina.branchanalysis.pullrequest.gitlab.pipelineId";

    private final GitlabClientFactory gitlabClientFactory;
    private final MarkdownFormatterFactory formatterFactory;
    private final DecorationSettings decorationSettings;

    public GitlabMergeRequestDecorator(ScmInfoRepository scmInfoRepository, GitlabClientFactory gitlabClientFactory, ReportGenerator reportGenerator,
                                       MarkdownFormatterFactory formatterFactory, DecorationSettings decorationSettings) {
        super(scmInfoRepository, reportGenerator);
        this.gitlabClientFactory = gitlabClientFactory;
        this.formatterFactory = formatterFactory;
        this.decorationSettings = decorationSettings;
    }

    @Override
    public List<ALM> alm() {
        return Collections.singletonList(ALM.GITLAB);
    }

    @Override
    protected boolean isInlineCommentsEnabled(ProjectAlmSettingDto projectAlmSettingDto) {
        return true;
    }

    @Override
    protected GitlabClient createClient(AlmSettingDto almSettingDto, ProjectAlmSettingDto projectAlmSettingDto) {
        return gitlabClientFactory.createClient(projectAlmSettingDto, almSettingDto);
    }

    @Override
    protected Optional<String> createFrontEndUrl(MergeRequest mergeRequest, AnalysisDetails analysis) {
        return Optional.of(analysis.getScannerProperty(PULLREQUEST_GITLAB_PROJECT_URL)
                .map(url -> String.format("%s/merge_requests/%s", url, mergeRequest.getIid()))
                .orElse(mergeRequest.getWebUrl()));
    }

    @Override
    protected MergeRequest getPullRequest(GitlabClient client, AlmSettingDto almSettingDto, ProjectAlmSettingDto projectAlmSettingDto, AnalysisDetails analysis) {
        String projectId = projectAlmSettingDto.getAlmRepo();
        long mergeRequestIid;
        try {
            mergeRequestIid = Long.parseLong(analysis.getPullRequestId());
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Could not parse Merge Request ID", ex);
        }
        try {
            return client.getMergeRequest(projectId, mergeRequestIid);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not retrieve Merge Request details", ex);
        }
    }

    @Override
    protected User getCurrentUser(GitlabClient gitlabClient) {
        try {
            return gitlabClient.getCurrentUser();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not retrieve current user details", ex);
        }
    }

    @Override
    protected List<String> getCommitIdsForPullRequest(GitlabClient gitlabClient, MergeRequest mergeRequest) {
        try {
            return gitlabClient.getMergeRequestCommits(mergeRequest.getTargetProjectId(), mergeRequest.getIid()).stream()
                    .map(Commit::getId)
                    .toList();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not retrieve commit details for Merge Request", ex);
        }
    }

    @Override
    protected void submitPipelineStatus(GitlabClient gitlabClient, MergeRequest mergeRequest, AnalysisDetails analysis,
                                        AnalysisSummary analysisSummary, ProjectAlmSettingDto projectAlmSettingDto) {
        try {
            PipelineStatus pipelineStatus = createPipelineStatus(analysis, analysisSummary.getDashboardUrl(),
                    analysisSummary.getTotalCoverage(), projectAlmSettingDto);
            gitlabClient.setMergeRequestPipelineStatus(mergeRequest.getTargetProjectId(), analysis.getCommitSha(), pipelineStatus);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not update pipeline status in Gitlab", ex);
        }
    }

    @Override
    public boolean decorateBranchQualityGateStatus(AnalysisDetails analysis, AlmSettingDto almSettingDto,
                                                   ProjectAlmSettingDto projectAlmSettingDto) {
        GitlabClient gitlabClient = createClient(almSettingDto, projectAlmSettingDto);
        try {
            long projectId = gitlabClient.getProject(projectAlmSettingDto.getAlmRepo()).getId();
            PipelineStatus pipelineStatus = createPipelineStatus(analysis, getReportGenerator().createBranchDashboardUrl(analysis),
                    null, projectAlmSettingDto);
            gitlabClient.setMergeRequestPipelineStatus(projectId, analysis.getCommitSha(), pipelineStatus);
            return true;
        } catch (IOException ex) {
            throw new IllegalStateException("Could not set the branch commit status in Gitlab", ex);
        }
    }

    private static PipelineStatus createPipelineStatus(AnalysisDetails analysis, String targetUrl, BigDecimal coverage,
                                                       ProjectAlmSettingDto projectAlmSettingDto) {
        Long pipelineId = analysis.getScannerProperty(PULLREQUEST_GITLAB_PIPELINE_ID)
                .map(Long::parseLong)
                .orElse(null);
        boolean isMonorepo = Boolean.TRUE.equals(projectAlmSettingDto.getMonorepo());
        return new PipelineStatus("SonarQube" + (isMonorepo ? " - " + analysis.getAnalysisProjectKey() : ""),
                "SonarQube Status" + (isMonorepo ? " - " + analysis.getAnalysisProjectName() : ""),
                analysis.getQualityGateStatus() == QualityGate.Status.OK ? PipelineStatus.State.SUCCESS : PipelineStatus.State.FAILED,
                targetUrl,
                coverage,
                pipelineId);
    }

    @Override
    protected void submitNewComments(GitlabClient client, MergeRequest mergeRequest, AnalysisDetails analysis,
                                     List<Pair<PostAnalysisIssueVisitor.ComponentIssue, String>> issues) {
        if (issues.isEmpty()) {
            return;
        }

        List<MergeRequestNote> notes = new ArrayList<>();
        for (Pair<PostAnalysisIssueVisitor.ComponentIssue, String> issue : issues) {
            notes.add(createCommitNote(mergeRequest, issue.getLeft(), issue.getRight(),
                    getReportGenerator().createAnalysisIssueSummary(issue.getLeft(), analysis)));
        }
        boolean published;
        try {
            published = new GitlabReviewPublisher().publish(client, mergeRequest.getTargetProjectId(), mergeRequest.getIid(), notes);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not publish SonarQube review to Gitlab", ex);
        }
        if (!published) {
            super.submitNewComments(client, mergeRequest, analysis, issues);
        }
    }

    private CommitNote createCommitNote(MergeRequest mergeRequest, PostAnalysisIssueVisitor.ComponentIssue issue,
                                        String path, AnalysisIssueSummary analysisIssueSummary) {
        Integer line = Optional.ofNullable(issue.getIssue().getLine()).orElseThrow(() -> new IllegalStateException("No line is associated with this issue"));
        return new CommitNote(analysisIssueSummary.format(formatterFactory),
                mergeRequest.getDiffRefs().getBaseSha(), mergeRequest.getDiffRefs().getStartSha(),
                mergeRequest.getDiffRefs().getHeadSha(), path, path, line);
    }

    @Override
    protected void submitCommitNoteForIssue(GitlabClient client, MergeRequest mergeRequest, PostAnalysisIssueVisitor.ComponentIssue issue, String path, AnalysisDetails analysis, AnalysisIssueSummary analysisIssueSummary) {
        try {
            client.addMergeRequestDiscussion(mergeRequest.getTargetProjectId(), mergeRequest.getIid(),
                    createCommitNote(mergeRequest, issue, path, analysisIssueSummary));
        } catch (IOException ex) {
            throw new IllegalStateException("Could not submit commit comment to Gitlab", ex);
        }
    }

    @Override
    protected void submitSummaryNote(GitlabClient client, MergeRequest mergeRequest, AnalysisDetails analysis, AnalysisSummary analysisSummary) {
        try {
            Discussion summaryComment = client.addMergeRequestDiscussion(mergeRequest.getTargetProjectId(),
                    mergeRequest.getIid(),
                    new MergeRequestNote(analysisSummary.format(formatterFactory)));
            if (analysis.getQualityGateStatus() == QualityGate.Status.OK) {
                client.resolveMergeRequestDiscussion(mergeRequest.getTargetProjectId(), mergeRequest.getIid(), summaryComment.getId());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not submit summary comment to Gitlab", ex);
        }

    }

    @Override
    protected Optional<SummaryEditor<GitlabClient, MergeRequest, Discussion, Note>> summaryEditor() {
        return decorationSettings.isSummaryCommentEdited(DecorationSettings.GITLAB_SUMMARY_COMMENT_MODE)
                ? Optional.of(this::editSummaryNote)
                : Optional.empty();
    }

    private void editSummaryNote(GitlabClient client, Discussion discussion, Note note, MergeRequest mergeRequest,
                                 AnalysisDetails analysis, AnalysisSummary analysisSummary) {
        long projectId = mergeRequest.getTargetProjectId();
        boolean passed = analysis.getQualityGateStatus() == QualityGate.Status.OK;
        try {
            client.editMergeRequestDiscussionNote(projectId, mergeRequest.getIid(), discussion.getId(), note.getId(),
                    analysisSummary.format(formatterFactory));
            if (passed && !note.isResolved()) {
                client.resolveMergeRequestDiscussion(projectId, mergeRequest.getIid(), discussion.getId());
            } else if (!passed && note.isResolved()) {
                client.reopenMergeRequestDiscussion(projectId, mergeRequest.getIid(), discussion.getId());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not edit summary comment on Gitlab", ex);
        }
    }

    @Override
    protected List<Discussion> getDiscussions(GitlabClient client, MergeRequest pullRequest) {
        try {
            return client.getMergeRequestDiscussions(pullRequest.getTargetProjectId(), pullRequest.getIid());
        } catch (IOException ex) {
            throw new IllegalStateException("Could not retrieve Merge Request discussions", ex);
        }
    }

    @Override
    protected boolean isNoteFromCurrentUser(Note note, User user) {
        return user.getUsername().equals(note.getAuthor().getUsername());
    }

    @Override
    protected String getNoteContent(GitlabClient client, Note note) {
        return note.getBody();
    }

    @Override
    protected List<Note> getNotesForDiscussion(GitlabClient client, Discussion discussion) {
        return discussion.getNotes();
    }

    @Override
    protected boolean isClosed(Discussion discussion, List<Note> notesInDiscussion) {
        return notesInDiscussion.stream()
                .findFirst()
                .map(Note::isResolved)
                .orElse(true);
    }

    @Override
    protected boolean isUserNote(Note note) {
        return !note.isSystem();
    }

    @Override
    protected void addNoteToDiscussion(GitlabClient client, Discussion discussion, MergeRequest pullRequest, String note) {
        try {
            client.addMergeRequestDiscussionNote(pullRequest.getTargetProjectId(), pullRequest.getIid(), discussion.getId(), note);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not add note to Merge Request discussion", ex);
        }
    }

    @Override
    protected void resolveDiscussion(GitlabClient client, Discussion discussion, MergeRequest pullRequest) {
        try {
            client.resolveMergeRequestDiscussion(pullRequest.getTargetProjectId(), pullRequest.getIid(), discussion.getId());
        } catch (IOException ex) {
            throw new IllegalStateException("Could not resolve Merge Request discussion", ex);
        }
    }

    @Override
    protected void deleteDiscussion(GitlabClient client, Discussion discussion, MergeRequest pullRequest, List<Note> notesForDiscussion) {
        try {
            for (Note note : notesForDiscussion) {
                client.deleteMergeRequestDiscussionNote(pullRequest.getTargetProjectId(), pullRequest.getIid(), discussion.getId(), note.getId());
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Could not delete Merge Request discussion", ex);
        }
    }

}
