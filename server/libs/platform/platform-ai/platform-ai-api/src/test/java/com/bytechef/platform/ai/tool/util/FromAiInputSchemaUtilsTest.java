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

package com.bytechef.platform.ai.tool.util;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.ai.tool.FromAiResult;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.util.JacksonUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
class FromAiInputSchemaUtilsTest {

    @Test
    void testAnArrayNamesTheTypeOfItsItems() {
        assertThat(getPropertyJson(new FromAiResult("to", "ARRAY", null, null, null, true)))
            .isEqualTo("{\"type\":\"array\",\"items\":{\"type\":\"string\"}}");
        assertThat(getPropertyJson(new FromAiResult("to", "ARRAY", null, null, null, true, "OBJECT")))
            .isEqualTo("{\"type\":\"array\",\"items\":{\"type\":\"object\"}}");
    }

    @Test
    void testTheOptionsOfAnArrayLimitItsItems() {
        assertThat(getPropertyJson(new FromAiResult("ids", "ARRAY", null, null, List.of("1", "2"), true, "INTEGER")))
            .isEqualTo("{\"type\":\"array\",\"items\":{\"type\":\"integer\",\"enum\":[1,2]}}");
    }

    @Test
    void testTheOptionsOfASingleValueLimitTheValue() {
        assertThat(getPropertyJson(new FromAiResult("unit", "STRING", null, null, List.of("C", "F"), true)))
            .isEqualTo("{\"type\":\"string\",\"enum\":[\"C\",\"F\"]}");
    }

    private static String getPropertyJson(FromAiResult fromAiResult) {
        JsonMapper jsonMapper = JacksonUtils.getDefaultJsonMapper();

        JsonNode schemaJsonNode = jsonMapper.readTree(
            FromAiInputSchemaUtils.generateInputSchema(List.of(fromAiResult)));

        JsonNode propertiesJsonNode = schemaJsonNode.get("properties");
        JsonNode propertyJsonNode = propertiesJsonNode.get(fromAiResult.name());

        return propertyJsonNode.toString();
    }
}
