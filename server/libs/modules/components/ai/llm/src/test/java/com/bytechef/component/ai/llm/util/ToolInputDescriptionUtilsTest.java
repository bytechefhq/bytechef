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

import static com.bytechef.component.definition.ComponentDsl.array;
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
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ToolInputDescriptionUtilsTest {

    private final ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

    @Test
    void testOnlyInputsWithASetValueAreListedInDefinitionOrder() {
        setProperties(string("channel"), string("text"), integer("limit"), bool("asUser"), string("thread"));

        String fixedInputs = getFixedInputs(
            Map.of(
                "asUser", true, "channel", "C012345", "limit", 5, "text", "=fromAi('text', 'STRING')", "thread", " "));

        assertThat(fixedInputs).isEqualTo("channel: C012345\nlimit: 5\nasUser: true");
    }

    @Test
    void testInputsTheModelFillsAreNotListed() {
        setProperties(string("text"));

        FromAiResult fromAiResult = new FromAiResult("text", "STRING", null, null, null, true);

        assertThat(getFixedInputs(Map.of("text", fromAiResult))).isNull();
    }

    @Test
    void testPasswordsCodeAndNestedValuesAreNamedWithoutTheirValue() {
        setProperties(
            string("pin").controlType(ControlType.PASSWORD), string("script").controlType(ControlType.CODE_EDITOR),
            object("headers"), array("rows"));

        Map<String, ?> parameters = Map.of(
            "headers", Map.of("Authorization", "secret-header"), "pin", "1234", "rows", List.of(Map.of("id", 1)),
            "script", "return 1");

        assertThat(getFixedInputs(parameters)).isEqualTo(
            "pin: (set, not shown)\nscript: (set, not shown)\nheaders: (set, not shown)\nrows: (set, not shown)");
    }

    @Test
    void testAnInputNamedLikeASecretIsNamedWithoutItsValueWhateverItsControlType() {
        setProperties(
            string("secret"), string("privateKey").controlType(ControlType.TEXT_AREA), string("passphrase"),
            string("password"), string("api_key"), string("accessToken"));

        Map<String, ?> parameters = Map.of(
            "accessToken", "value-1", "api_key", "value-2", "passphrase", "value-3", "password", "value-4",
            "privateKey", "value-5", "secret", "value-6");

        assertThat(getFixedInputs(parameters))
            .doesNotContain("value-")
            .contains("secret: (set, not shown)", "api_key: (set, not shown)");
    }

    @Test
    void testAListShowsItsFixedItems() {
        setProperties(array("to"), array("cc"));

        String fixedInputs = getFixedInputs(
            Map.of(
                "cc", List.of("=fromAi('cc', 'STRING')"),
                "to", List.of("a@example.com", "=fromAi('to', 'STRING')", "b@example.com")));

        assertThat(fixedInputs).isEqualTo("to: a@example.com, b@example.com");
    }

    @Test
    void testANestedValueTheModelFillsIsNotListed() {
        setProperties(object("event"), object("person"));

        Map<String, ?> parameters = Map.of(
            "event", Map.of("title", "=fromAi('title', 'STRING')"),
            "person", Map.of("name", new FromAiResult("name", "STRING", null, null, null, true)));

        assertThat(getFixedInputs(parameters)).isNull();
    }

    @Test
    void testTheCredentialsOfAUrlAreNotShown() {
        setProperties(string("uri"));

        String fixedInputs = getFixedInputs(
            Map.of("uri", "https://user:pass@api.example.com/v1/items?key=value-1&page=2"));

        assertThat(fixedInputs).isEqualTo("uri: https://api.example.com/v1/items?(not shown)");
    }

    @Test
    void testTheCredentialsOfADatabaseUrlAreNotShown() {
        setProperties(string("uri"));

        String fixedInputs = getFixedInputs(Map.of("uri", "mongodb+srv://user:pass@db.example.com/shop?token=value-1"));

        assertThat(fixedInputs).isEqualTo("uri: mongodb+srv://db.example.com/shop?(not shown)");
    }

    @Test
    void testInputsThatShareANameAreListedOnce() {
        setProperties(string("body").controlType(ControlType.TEXT_AREA),
            string("body").controlType(ControlType.RICH_TEXT));

        assertThat(getFixedInputs(Map.of("body", "Hello"))).isEqualTo("body: Hello");
    }

    @Test
    void testInputsThatShareANameAreHiddenWhenOneOfThemIsSensitive() {
        setProperties(string("value"), string("value").controlType(ControlType.PASSWORD));

        assertThat(getFixedInputs(Map.of("value", "value-1"))).isEqualTo("value: (set, not shown)");
    }

    @Test
    void testTheNameAndDescriptionOfTheToolAreNotListed() {
        setProperties(string("toolName"), string("toolDescription"), string("channel"));

        String fixedInputs = getFixedInputs(
            Map.of("channel", "C012345", "toolDescription", "Posts to support", "toolName", "postMessage"));

        assertThat(fixedInputs).isEqualTo("channel: C012345");
    }

    @Test
    void testAHiddenInputIsNotListed() {
        setProperties(string("internal").hidden(true));

        assertThat(getFixedInputs(Map.of("internal", "value-1"))).isNull();
    }

    @Test
    void testTheIdsOfACalledAgentAndWorkflowAreNotListed() {
        setProperties(string("agentUuid"), string("workflowUuid"), string("channel"));

        Map<String, ?> parameters = Map.of("agentUuid", "uuid-1", "channel", "C012345", "workflowUuid", "uuid-2");

        assertThat(getFixedInputs(parameters)).isEqualTo("channel: C012345");
        assertThat(getFixedInputNames(parameters)).containsExactly("channel");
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

    private static ClusterElement createClusterElement(Map<String, ?> parameters) {
        return new ClusterElement(null, null, Map.of(), null, "slack/v1/sendMessage", parameters, "slack_1");
    }

    private List<String> getFixedInputNames(Map<String, ?> parameters) {
        return ToolInputDescriptionUtils.getFixedInputNames(createClusterElement(parameters), clusterElementDefinition);
    }

    private String getFixedInputs(Map<String, ?> parameters) {
        return ToolInputDescriptionUtils.describeFixedInputs(createClusterElement(parameters),
            clusterElementDefinition);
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
