/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.commons.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class ErrorResponseUtilsTest {

    @BeforeAll
    static void beforeAll() {
        JsonUtils.setObjectMapper(
            JsonMapper.builder()
                .build());
    }

    @Test
    void testDescribeReportsStatusErrorAndDescription() {
        assertThat(
            ErrorResponseUtils.describe(
                400, "{\"error\":\"invalid_grant\",\"error_description\":\"Code expired\",\"debug\":\"secret\"}"))
                    .isEqualTo("HTTP 400: invalid_grant (Code expired)");
    }

    @Test
    void testDescribeReportsOnlyTheFieldsThatArePresent() {
        assertThat(ErrorResponseUtils.describe(401, "{\"error\":\"invalid_client\"}"))
            .isEqualTo("HTTP 401: invalid_client");
        assertThat(ErrorResponseUtils.describe(400, "{\"error_description\":\"Bad redirect\"}"))
            .isEqualTo("HTTP 400: Bad redirect");
    }

    @Test
    void testDescribeNeverEchoesANonJsonOrUnrelatedBody() {
        assertThat(ErrorResponseUtils.describe(500, "<html>internal token=abc</html>"))
            .isEqualTo("HTTP 500");
        assertThat(ErrorResponseUtils.describe(500, "{\"debug\":\"token=abc\"}"))
            .isEqualTo("HTTP 500");
        assertThat(ErrorResponseUtils.describe(502, "[\"error\"]"))
            .isEqualTo("HTTP 502");
        assertThat(ErrorResponseUtils.describe(503, null))
            .isEqualTo("HTTP 503");
    }

    @Test
    void testDescribeReadsTheMessageOfANestedErrorObject() {
        assertThat(
            ErrorResponseUtils.describe(
                400, "{\"error\":{\"code\":40001,\"message\":\"Invalid code\",\"trace\":\"t-1\"}}"))
                    .isEqualTo("HTTP 400: Invalid code");
    }

    @Test
    void testDescribeReadsATopLevelMessage() {
        assertThat(ErrorResponseUtils.describe(401, "{\"message\":\"Unauthorized client\"}"))
            .isEqualTo("HTTP 401: Unauthorized client");
        assertThat(
            ErrorResponseUtils.describe(400, "{\"error\":\"invalid_grant\",\"message\":\"Code expired\"}"))
                .isEqualTo("HTTP 400: invalid_grant (Code expired)");
    }

    @Test
    void testDescribePrefersTheStandardDescriptionOverAMessage() {
        assertThat(
            ErrorResponseUtils.describe(
                400, "{\"error_description\":\"Code expired\",\"message\":\"other\"}"))
                    .isEqualTo("HTTP 400: Code expired");
    }

    @Test
    void testDescribeCapsALongMessage() {
        String description = ErrorResponseUtils.describe(400, "{\"message\":\"" + "x".repeat(5000) + "\"}");

        assertThat(description).hasSize("HTTP 400: ".length() + ErrorResponseUtils.MAX_FIELD_LENGTH);
    }

    @Test
    void testSanitizeForLogEscapesLineBreaksAndControlCharacters() {
        assertThat(
            ErrorResponseUtils.sanitizeForLog(
                "bad\r\nINFO forged entry\tx\u0000y\u001b[31mz\u2028w\u200e"))
                    .isEqualTo("bad\\r\\nINFO forged entry\\tx\\u0000y\\u001b[31mz\\u2028w\\u200e")
                    .doesNotContain("\n", "\r");
        assertThat(ErrorResponseUtils.sanitizeForLog("{\"error\":\"invalid_grant\"}"))
            .isEqualTo("{\"error\":\"invalid_grant\"}");
        assertThat(ErrorResponseUtils.sanitizeForLog(null)).isNull();
    }

    @Test
    void testDescribeCapsLongFields() {
        String description = ErrorResponseUtils.describe(
            400, "{\"error_description\":\"" + "x".repeat(5000) + "\"}");

        assertThat(description).hasSize("HTTP 400: ".length() + ErrorResponseUtils.MAX_FIELD_LENGTH);
    }
}
