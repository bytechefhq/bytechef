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

package com.bytechef.cli.core.http;

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public final class UpgradeRequired {

    public static final int STATUS = 426;

    private static final String DEFAULT_MESSAGE =
        "This ByteChef server needs a newer bytechef CLI. Update it with `brew upgrade bytechef`.";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private UpgradeRequired() {
    }

    public static CliException toCliException(String responseBody) {
        return new CliException(1, detail(responseBody));
    }

    private static String detail(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return DEFAULT_MESSAGE;
        }

        try {
            JsonNode responseNode = OBJECT_MAPPER.readTree(responseBody);

            JsonNode detailNode = responseNode.path("detail");

            String detail = detailNode.asText("");

            return detail.isBlank() ? DEFAULT_MESSAGE : detail;
        } catch (JsonProcessingException jsonProcessingException) {
            return DEFAULT_MESSAGE;
        }
    }
}
