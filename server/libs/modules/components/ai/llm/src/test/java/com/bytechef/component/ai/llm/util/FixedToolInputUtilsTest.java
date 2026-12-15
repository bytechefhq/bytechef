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

package com.bytechef.component.ai.llm.util;

import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.string;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.Property.ControlType;
import com.bytechef.platform.ai.tool.FromAiResult;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.configuration.domain.ClusterElement;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class FixedToolInputUtilsTest {

    private final ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

    @Test
    void testOnlyInputsWithASetValueAreListedInDefinitionOrder() {
        setProperties(string("channel"), string("text"), integer("limit"), bool("asUser"), string("thread"));

        String fixedInputs = getFixedInputs(
            Map.of(
                "asUser", true, "channel", "C012345", "limit", 5, "text", "=fromAi('text', 'STRING')", "thread", " ",
                "toolName", "postMessage"));

        assertThat(fixedInputs).isEqualTo("channel: C012345\nlimit: 5\nasUser: true");
    }

    @Test
    void testInputsTheModelFillsAreNotListed() {
        setProperties(string("text"));

        FromAiResult fromAiResult = new FromAiResult("text", "STRING", null, null, null, true);

        assertThat(getFixedInputs(Map.of("text", fromAiResult))).isNull();
    }

    @Test
    void testPasswordsCodeAndNestedValuesAreNotListed() {
        setProperties(
            string("token").controlType(ControlType.PASSWORD), string("script").controlType(ControlType.CODE_EDITOR),
            object("headers"));

        Map<String, ?> parameters = Map.of(
            "headers", Map.of("Authorization", "secret-header"), "script", "return 1", "token", "secret-token");

        assertThat(getFixedInputs(parameters)).isNull();
    }

    @Test
    void testALongValueIsShortened() {
        setProperties(string("text"));

        String fixedInputs = getFixedInputs(Map.of("text", "a".repeat(500)));

        assertThat(fixedInputs)
            .hasSizeLessThanOrEqualTo("text: ".length() + 200)
            .endsWith("...");
    }

    @Test
    void testTheSettingsOfAToolsProviderAreNotListed() {
        setProperties(string("server"));

        when(clusterElementDefinition.isToolsProvider()).thenReturn(true);

        assertThat(getFixedInputs(Map.of("server", "docs"))).isNull();
    }

    private String getFixedInputs(Map<String, ?> parameters) {
        ClusterElement clusterElement = new ClusterElement(
            null, null, Map.of(), null, "slack/v1/sendMessage", parameters, "slack_1");

        return FixedToolInputUtils.describeFixedInputs(clusterElement, clusterElementDefinition);
    }

    private void setProperties(com.bytechef.component.definition.Property... componentProperties) {
        List<Property> properties = List.of(componentProperties)
            .stream()
            .map(componentProperty -> (Property) Property.toProperty(componentProperty))
            .toList();

        doReturn(properties).when(clusterElementDefinition)
            .getProperties();
    }
}
