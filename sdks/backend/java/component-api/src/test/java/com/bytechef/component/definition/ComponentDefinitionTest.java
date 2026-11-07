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

package com.bytechef.component.definition;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.json.JSONException;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import tools.jackson.databind.ObjectMapper;

/**
 * @author Ivica Cardic
 */
public class ComponentDefinitionTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void testActionDefinition() throws JSONException {
        ActionDefinition action = ComponentDsl.action("name")
            .title("title")
            .description("description")
            .perform((ActionDefinition.PerformFunction) (inputParameters, connectionParameters, context) -> null);

        jsonAssertEquals(
            """
                {"agentReplyDefinition":null,"riskLevel":null,"batch":false,"beforeResume":null,"beforeSuspend":null,"beforeTimeoutResume":null,"deprecated":false,"description":"description","help":null,"metadata":{},"name":"name","outputDefinition":null,"properties":[],"title":"title","processErrorResponse":null,"workflowNodeDescription":null,"resumePerform":null,"perform":{}}
                """,
            action);
    }

    @Test
    public void testArrayProperty() throws JSONException {
        Property property = ComponentDsl.array("name")
            .defaultValue(1, 2)
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true)
            .items(ComponentDsl.integer());

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label", "maxItems":null,"minItems":null,"metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"ARRAY","defaultValue":[1,2],"exampleValue":null,"items":[{"advancedOption":false,"description":null,"displayCondition":null,"expressionEnabled":true,"hidden":false,"label":null,"metadata":{},"placeholder":null,"required":false,"name":null,"type":"INTEGER","defaultValue":null,"exampleValue":null,"maxValue":null,"minValue":null,"options":[],"controlType":"INTEGER","optionsDataSource":null}],"multipleValues":true,"options":[],"controlType":"ARRAY_BUILDER","optionsDataSource":null}
                """,
            property);
    }

    @Test
    public void testBooleanProperty() throws JSONException {
        Property property = ComponentDsl.bool("name")
            .defaultValue(true)
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"BOOLEAN","defaultValue":true,"exampleValue":null,"options":[{"description":null,"label":"True","value":true},{"description":null,"label":"False","value":false}],"controlType":"SELECT"}
                """,
            property);
    }

    @Test
    public void testComponentDefinition() throws JSONException {
        ComponentDefinition componentDefinition = ComponentDsl.component("name")
            .title("title")
            .description("description")
            .icon("icon")
            .version(1);

        jsonAssertEquals(
            """
                {"agentChannels":[],"componentCategories":[],"customAction":false,"customActionHelp":null,"description":"description","icon":"icon","tags":[],"metadata":{},"name":"name","resources":null,"version":1,"title":"title","connection":null,"actions":[],"triggers":[],"unifiedApi":null,"clusterElements":[],"inputs":[]}
                """,
            componentDefinition);
    }

    @Test
    public void testDateProperty() throws JSONException {
        Property property = ComponentDsl.date("name")
            .defaultValue(LocalDate.MIN)
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"DATE","defaultValue":"-999999999-01-01","exampleValue":null,"options":[],"controlType":"DATE","optionsDataSource":null}
                """,
            property);
    }

    @Test
    public void testDateTimeProperty() throws JSONException {
        Property property = ComponentDsl.dateTime("name")
            .defaultValue(LocalDateTime.MIN)
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"DATE_TIME","defaultValue":"-999999999-01-01T00:00:00","exampleValue":null,"options":[],"controlType":"DATE_TIME","optionsDataSource":null}
                """,
            property);
    }

    @Test
    public void testIntegerProperty() throws JSONException {
        Property property = ComponentDsl.integer("name")
            .defaultValue(2)
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"INTEGER","defaultValue":2,"exampleValue":null,"maxValue":null,"minValue":null,"options":[],"controlType":"INTEGER","optionsDataSource":null}
                """,
            property);
    }

    @Test
    public void testNumberProperty() throws JSONException {
        Property property = ComponentDsl.number("name")
            .defaultValue(2)
            .description("description")
            .label("label")
            .options(ComponentDsl.option("option1", 1.0), ComponentDsl.option("option2", 2.0))
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","maxNumberPrecision":null,"minNumberPrecision":null,"metadata":{},"placeholder":"placeholder","required":true,"name":"name","type":"NUMBER","defaultValue":2.0,"exampleValue":null,"maxValue":null,"minValue":null,"numberPrecision":null,"options":[{"description":null,"label":"option1","value":1.0},{"description":null,"label":"option2","value":2.0}],"controlType":"SELECT","optionsDataSource":null}
                """,
            property);
    }

    @Test
    public void testObjectProperty() throws JSONException {
        Property property = ComponentDsl.object("name")
            .defaultValue(Map.of("key", Map.of("key1", "value1")))
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"metadata":{},"required":true,"name":"name","type":"OBJECT","defaultValue":{"key":{"key1":"value1"}},"exampleValue":null,"label":"label","placeholder":"placeholder","additionalProperties":[],"multipleValues":true,"options":[],"properties":[],"optionsDataSource":null,"controlType":"OBJECT_BUILDER"}
                """,
            property);
    }

    @Test
    public void testStringProperty() throws JSONException {
        Property property = ComponentDsl.string("name")
            .defaultValue("defaultValue")
            .description("description")
            .label("label")
            .placeholder("placeholder")
            .required(true);

        jsonAssertEquals(
            """
                {"advancedOption":false,"description":"description","displayCondition":null,"expressionEnabled":true,"hidden":false,"label":"label","languageId":null,"metadata":{},"maxLength":null,"minLength":null,"placeholder":"placeholder","regex":null,"required":true,"name":"name","type":"STRING","defaultValue":"defaultValue","exampleValue":null,"controlType":"TEXT","options":[],"optionsDataSource":null, "optionsLoadedDynamically":false}
                """,
            property);
    }

    @Test
    public void testPropertyOption() throws JSONException {
        Option<?> option = ComponentDsl.option("label", 1);

        jsonAssertEquals(
            """
                {"description":null,"label":"label","value":1}
                """,
            option);

        option = ComponentDsl.option("label", "value");

        jsonAssertEquals(
            """
                {"description":null,"label":"label","value":"value"}
                """,
            option);

        option = ComponentDsl.option("label", 1, "description");

        jsonAssertEquals(
            """
                {"description":"description","label":"label","value":1}
                """,
            option);

        option = ComponentDsl.option("label", "value", "description");

        jsonAssertEquals(
            """
                {"description":"description","label":"label","value":"value"}
                """,
            option);
    }

    private void jsonAssertEquals(String expectedString, Object jsonObject)
        throws JSONException {

        String json = objectMapper.writeValueAsString(jsonObject);

        JSONAssert.assertEquals(expectedString, json, true);
    }
}
