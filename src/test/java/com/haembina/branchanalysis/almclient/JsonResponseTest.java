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
package com.haembina.branchanalysis.almclient;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonResponseTest {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void returnsWhatTheParserRead() throws IOException {
        assertThat(JsonResponse.read("Forge", () -> jsonMapper.readTree("{\"id\":5}")).path("id").asInt()).isEqualTo(5);
    }

    @Test
    void reportsAMalformedResponseAsAnIoExceptionNamingTheApi() {
        assertThatThrownBy(() -> JsonResponse.read("Forge", () -> jsonMapper.readTree("{")))
                .isExactlyInstanceOf(IOException.class)
                .hasMessageStartingWith("Could not read the Forge response: Unexpected end-of-input")
                .hasCauseInstanceOf(JacksonException.class);
    }
}
