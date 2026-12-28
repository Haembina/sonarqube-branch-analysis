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

import com.haembina.branchanalysis.almclient.ChangeRequestState;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CommentThread;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CreateCommentRequest;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.CreateCommentThreadRequest;
import com.haembina.branchanalysis.almclient.azuredevops.status.GitPullRequestStatus;
import com.haembina.branchanalysis.almclient.azuredevops.pullrequest.PullRequest;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public interface AzureDevopsClient {

    PullRequest retrievePullRequest(String projectName, String repositoryName, int pullRequestId) throws IOException;

    int retrievePullRequestIterationIdForCommit(String projectName, String repositoryName, int pullRequestId, String commitSha) throws IOException;

    List<Commit> getPullRequestCommits(String projectName, String repositoryName, int pullRequestId) throws IOException;

    List<CommentThread> retrieveThreads(String projectName, String repositoryName, int pullRequestId) throws IOException;

    CommentThread createThread(String projectName, String repositoryName, int pullRequestId, CreateCommentThreadRequest commentThreadRequest) throws IOException;

    void addCommentToThread(String projectName, String repositoryName, int pullRequestId, int threadId, CreateCommentRequest comment) throws IOException;

    void resolvePullRequestThread(String projectName, String repositoryName, int pullRequestId, int threadId) throws IOException;

    void reopenPullRequestThread(String projectName, String repositoryName, int pullRequestId, int threadId) throws IOException;

    void editPullRequestThreadComment(String projectName, String repositoryName, int pullRequestId, int threadId, int commentId, CreateCommentRequest comment) throws IOException;

    void submitPullRequestStatus(String projectName, String repositoryName, int pullRequestId, GitPullRequestStatus status) throws IOException;

    Repository getRepository(String projectName, String repositoryName) throws IOException;

    void deletePullRequestThreadComment(String projectName, String repositoryName, int pullRequestId, int threadId, int commentId) throws IOException;

    ConnectionData getConnectionData() throws IOException;

    ChangeRequestState retrievePullRequestState(String projectName, String repositoryName, int pullRequestId) throws IOException;

    Optional<String> retrieveBranchHead(String projectName, String repositoryName, String branch) throws IOException;

}
