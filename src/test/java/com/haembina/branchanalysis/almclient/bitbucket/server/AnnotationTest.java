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
package com.haembina.branchanalysis.almclient.bitbucket.server;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AnnotationTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void shouldSendIssueMessageAsBitbucketServerMessage() {
        Annotation annotation = new Annotation("issue-key", 12, "https://sonar/issue", "Remove this", "src/A.java", "HIGH", "BUG");

        JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(annotation));

        assertThat(json.get("message").asString()).isEqualTo("Remove this");
        assertThat(json.get("externalId").asString()).isEqualTo("issue-key");
        assertThat(json.get("type").asString()).isEqualTo("BUG");
    }
}
