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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.sonar.api.PropertyType;
import org.sonar.api.config.Configuration;
import org.sonar.api.config.PropertyDefinition;
import org.sonar.ce.task.projectanalysis.component.ConfigurationRepository;

class DecorationSettingsTest {

    private final Configuration configuration = mock();
    private final ConfigurationRepository configurationRepository = mock();
    private final DecorationSettings decorationSettings = new DecorationSettings(configurationRepository);

    @BeforeEach
    void setUp() {
        when(configurationRepository.getConfiguration()).thenReturn(configuration);
        when(configuration.getBoolean(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void shouldKeepTodaysDecorationWhenNothingIsSet() {
        assertThat(decorationSettings.isSummaryCommentSkippedWhenClean()).isFalse();
        assertThat(decorationSettings.isGithubAnnotationsEnabled()).isTrue();
        assertThat(decorationSettings.isBranchDecorationEnabled()).isFalse();
        assertThat(decorationSettings.isGithubInlineCommentsEnabled()).isFalse();
    }

    @Test
    void shouldReadEachSettingFromTheProject() {
        when(configuration.getBoolean(DecorationSettings.SUMMARY_COMMENT_SKIPPED_WHEN_CLEAN)).thenReturn(Optional.of(true));
        when(configuration.getBoolean(DecorationSettings.GITHUB_ANNOTATIONS_ENABLED)).thenReturn(Optional.of(false));
        when(configuration.getBoolean(DecorationSettings.BRANCH_DECORATION_ENABLED)).thenReturn(Optional.of(true));
        when(configuration.getBoolean(DecorationSettings.GITHUB_INLINE_COMMENTS_ENABLED)).thenReturn(Optional.of(true));

        assertThat(decorationSettings.isSummaryCommentSkippedWhenClean()).isTrue();
        assertThat(decorationSettings.isGithubAnnotationsEnabled()).isFalse();
        assertThat(decorationSettings.isBranchDecorationEnabled()).isTrue();
        assertThat(decorationSettings.isGithubInlineCommentsEnabled()).isTrue();
    }

    @Test
    void shouldDefineEachSettingWithTodaysBehaviorAsItsDefault() {
        assertThat(DecorationSettings.definitions())
            .extracting(PropertyDefinition::key, PropertyDefinition::defaultValue)
            .containsExactly(
                tuple(DecorationSettings.SUMMARY_COMMENT_SKIPPED_WHEN_CLEAN, "false"),
                tuple(DecorationSettings.GITHUB_ANNOTATIONS_ENABLED, "true"),
                tuple(DecorationSettings.BRANCH_DECORATION_ENABLED, "false"),
                tuple(DecorationSettings.GITHUB_INLINE_COMMENTS_ENABLED, "false"),
                tuple(DecorationSettings.SUMMARY_COMMENT_MODE, "new"),
                tuple(DecorationSettings.GITHUB_SUMMARY_COMMENT_MODE, "inherit"),
                tuple(DecorationSettings.GITLAB_SUMMARY_COMMENT_MODE, "inherit"),
                tuple(DecorationSettings.AZURE_DEVOPS_SUMMARY_COMMENT_MODE, "inherit"),
                tuple(DecorationSettings.GITEA_SUMMARY_COMMENT_MODE, "inherit"));
    }

    @Test
    void shouldNameTheSectionItsSettingsStandIn() {
        ResourceBundle messages = ResourceBundle.getBundle("org.sonar.l10n.haembinabranchanalysis", Locale.ENGLISH);

        assertThat(DecorationSettings.definitions())
            .extracting(definition -> messages.getString("property.category." + definition.category() + "." + definition.subCategory()))
            .containsOnly("Branches and Pull Requests");
    }

    @Test
    void shouldOfferTheSummaryCommentModesToChooseFrom() {
        assertThat(DecorationSettings.definitions())
            .filteredOn(definition -> definition.type() == PropertyType.SINGLE_SELECT_LIST)
            .extracting(PropertyDefinition::key, PropertyDefinition::options)
            .containsExactly(
                tuple(DecorationSettings.SUMMARY_COMMENT_MODE, List.of("new", "edit")),
                tuple(DecorationSettings.GITHUB_SUMMARY_COMMENT_MODE, List.of("inherit", "new", "edit")),
                tuple(DecorationSettings.GITLAB_SUMMARY_COMMENT_MODE, List.of("inherit", "new", "edit")),
                tuple(DecorationSettings.AZURE_DEVOPS_SUMMARY_COMMENT_MODE, List.of("inherit", "new", "edit")),
                tuple(DecorationSettings.GITEA_SUMMARY_COMMENT_MODE, List.of("inherit", "new", "edit")));
    }

    @ParameterizedTest
    @CsvSource({
        ", , false",
        "new, , false",
        "edit, , true",
        "new, inherit, false",
        "edit, inherit, true",
        "new, edit, true",
        "edit, new, false",
        ", edit, true"})
    void shouldLetAPlatformOverrideTheSummaryCommentModeOfAllPlatforms(String allPlatforms, String github, boolean edited) {
        when(configuration.get(DecorationSettings.SUMMARY_COMMENT_MODE)).thenReturn(Optional.ofNullable(allPlatforms));
        when(configuration.get(DecorationSettings.GITHUB_SUMMARY_COMMENT_MODE)).thenReturn(Optional.ofNullable(github));

        assertThat(decorationSettings.isSummaryCommentEdited(DecorationSettings.GITHUB_SUMMARY_COMMENT_MODE)).isEqualTo(edited);
    }
}
