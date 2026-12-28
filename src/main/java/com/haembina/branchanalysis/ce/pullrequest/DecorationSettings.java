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
package com.haembina.branchanalysis.ce.pullrequest;

import java.util.List;

import org.sonar.api.CoreProperties;
import org.sonar.api.PropertyType;
import org.sonar.api.config.Configuration;
import org.sonar.api.config.PropertyDefinition;
import org.sonar.api.config.PropertyDefinition.ConfigScope;
import org.sonar.ce.task.projectanalysis.component.ConfigurationRepository;

public class DecorationSettings {

    public static final String SUMMARY_COMMENT_SKIPPED_WHEN_CLEAN = "com.haembina.branchanalysis.pullrequest.summary-comment.skip-when-clean";
    public static final String GITHUB_ANNOTATIONS_ENABLED = "com.haembina.branchanalysis.pullrequest.github.annotations.enabled";
    public static final String BRANCH_DECORATION_ENABLED = "com.haembina.branchanalysis.branch-decoration.enabled";
    public static final String GITHUB_INLINE_COMMENTS_ENABLED = "com.haembina.branchanalysis.pullrequest.github.inline-comments.enabled";

    public static final String SUMMARY_COMMENT_MODE = "com.haembina.branchanalysis.pullrequest.summary-comment.mode";
    public static final String GITHUB_SUMMARY_COMMENT_MODE = "com.haembina.branchanalysis.pullrequest.github.summary-comment.mode";
    public static final String GITLAB_SUMMARY_COMMENT_MODE = "com.haembina.branchanalysis.pullrequest.gitlab.summary-comment.mode";
    public static final String AZURE_DEVOPS_SUMMARY_COMMENT_MODE = "com.haembina.branchanalysis.pullrequest.azure-devops.summary-comment.mode";
    public static final String GITEA_SUMMARY_COMMENT_MODE = "com.haembina.branchanalysis.pullrequest.gitea.summary-comment.mode";

    static final String NEW_COMMENT = "new";
    static final String EDIT_COMMENT = "edit";
    static final String SAME_AS_ALL_PLATFORMS = "inherit";

    private final ConfigurationRepository configurationRepository;

    public DecorationSettings(ConfigurationRepository configurationRepository) {
        this.configurationRepository = configurationRepository;
    }

    public static List<PropertyDefinition> definitions() {
        return List.of(
            booleanSetting(SUMMARY_COMMENT_SKIPPED_WHEN_CLEAN, false)
                .name("Skip the summary comment on a clean pass")
                .description("Post no summary comment on a pull request whose quality gate passes with no new issues. "
                    + "A summary comment already on the pull request is still updated.")
                .build(),
            booleanSetting(GITHUB_ANNOTATIONS_ENABLED, true)
                .name("Annotate GitHub check runs")
                .description("Add each new issue as an annotation on the GitHub check run. "
                    + "When disabled, the check run carries only the quality gate and the summary.")
                .build(),
            booleanSetting(BRANCH_DECORATION_ENABLED, false)
                .name("Decorate branch analyses")
                .description("Show the quality gate of a branch analysis, such as main, on its commit: "
                    + "a check run on GitHub and a commit status on GitLab.")
                .build(),
            booleanSetting(GITHUB_INLINE_COMMENTS_ENABLED, false)
                .name("Comment GitHub issues inline")
                .description("Post each new issue as a review comment on its line of a GitHub pull request, "
                    + "and resolve its thread once the issue is fixed.")
                .build(),
            selectSetting(SUMMARY_COMMENT_MODE, NEW_COMMENT, NEW_COMMENT, EDIT_COMMENT)
                .name("Summary comment on all platforms")
                .description("What each analysis does with the summary comment of a pull request. "
                    + "\"new\" posts a new comment and deletes the previous one, so the result shows at the end of the conversation and notifies. "
                    + "\"edit\" updates the existing comment where it stands, without a notification.")
                .build(),
            platformSummaryCommentMode(GITHUB_SUMMARY_COMMENT_MODE, "GitHub"),
            platformSummaryCommentMode(GITLAB_SUMMARY_COMMENT_MODE, "GitLab"),
            platformSummaryCommentMode(AZURE_DEVOPS_SUMMARY_COMMENT_MODE, "Azure DevOps"),
            platformSummaryCommentMode(GITEA_SUMMARY_COMMENT_MODE, "Gitea and Forgejo"));
    }

    public boolean isSummaryCommentEdited(String platformMode) {
        Configuration configuration = configurationRepository.getConfiguration();
        return configuration.get(platformMode)
            .filter(mode -> !SAME_AS_ALL_PLATFORMS.equals(mode))
            .or(() -> configuration.get(SUMMARY_COMMENT_MODE))
            .filter(EDIT_COMMENT::equals)
            .isPresent();
    }

    public boolean isGithubInlineCommentsEnabled() {
        return isEnabled(GITHUB_INLINE_COMMENTS_ENABLED, false);
    }

    public boolean isBranchDecorationEnabled() {
        return isEnabled(BRANCH_DECORATION_ENABLED, false);
    }

    public boolean isSummaryCommentSkippedWhenClean() {
        return isEnabled(SUMMARY_COMMENT_SKIPPED_WHEN_CLEAN, false);
    }

    public boolean isGithubAnnotationsEnabled() {
        return isEnabled(GITHUB_ANNOTATIONS_ENABLED, true);
    }

    private boolean isEnabled(String key, boolean defaultValue) {
        return configurationRepository.getConfiguration().getBoolean(key).orElse(defaultValue);
    }

    private static PropertyDefinition platformSummaryCommentMode(String key, String platform) {
        return selectSetting(key, SAME_AS_ALL_PLATFORMS, SAME_AS_ALL_PLATFORMS, NEW_COMMENT, EDIT_COMMENT)
            .name("Summary comment on " + platform)
            .description("Overrides \"Summary comment on all platforms\" for " + platform + ". \"inherit\" follows that setting.")
            .build();
    }

    private static PropertyDefinition.Builder booleanSetting(String key, boolean defaultValue) {
        return setting(key)
            .type(PropertyType.BOOLEAN)
            .defaultValue(Boolean.toString(defaultValue));
    }

    private static PropertyDefinition.Builder selectSetting(String key, String defaultValue, String... options) {
        return setting(key)
            .type(PropertyType.SINGLE_SELECT_LIST)
            .options(List.of(options))
            .defaultValue(defaultValue);
    }

    private static PropertyDefinition.Builder setting(String key) {
        return PropertyDefinition.builder(key)
            .category(CoreProperties.CATEGORY_GENERAL)
            .subCategory(CoreProperties.SUBCATEGORY_BRANCHES_AND_PULL_REQUESTS)
            .onConfigScopes(ConfigScope.PROJECT);
    }
}
