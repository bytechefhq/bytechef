/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ai.tool.ToolArgumentCheck;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ByteChefAppToolArgumentChecksTest {

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("getExamples")
    void testFindProblemAgreesWithTheCard(String tool, String name, String arguments, @Nullable String problem) {
        assertThat(findProblem(tool, arguments)).isEqualTo(problem);
    }

    @Test
    void testFindProblemNamesAnIdThatTheToolCannotRead() {
        String largeId = "9".repeat(19);

        assertThat(findProblem("publishProjectWithApps",
            "{\"projectId\":\"" + largeId + "\",\"contentKeys\":[],\"unreadKeys\":[]}"))
                .isEqualTo("projectId must be an id. Call the tool again.");
        assertThat(findProblem("createByteChefApp", "{\"plan\":{\"name\":\"A\",\"projectId\":7.0}}"))
            .isEqualTo("The plan is not valid at projectId. Call the tool again.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "{'newColumns':[{'name':'customer','type':'LINK','linkTo':{'tableKey':'customers'}}]}|",
        "{'newColumns':[{'name':'customer','type':'LINK','linkTo':{'dataTableId':'5'}}]}|",
        "{'newColumns':[{'name':'photo','type':'FILE'}]}|",
        "{'newColumns':[{'name':'photo','type':'PICTURE'}]}|"
            + "The plan is not valid at tables[0].newColumns[0].type: it must be one of STRING, NUMBER, INTEGER, DATE, "
            + "DATE_TIME, BOOLEAN, LINK, FILE",
        "{'links':{'customer':{'columns':['name'],'labelColumn':'name'}}}|",
        "{'links':{'customer':{'columns':['name']}}}|",
        "{'links':{'customer':{'dataTableId':'5','columns':['name']}}}|",
        "{'links':{'customer':{'dataTableId':'five','columns':['name']}}}|"
            + "The plan is not valid at tables[0].links.customer.dataTableId: it must be an id",
        "{'newColumns':[{'name':'customer','type':'LINK','linkTo':'customers'}]}|"
            + "The plan is not valid at tables[0].newColumns[0].linkTo: it must be a JSON object, not text",
        "{'newColumns':[{'name':'customer','type':'LINK','linkTo':{'dataTableId':'five'}}]}|"
            + "The plan is not valid at tables[0].newColumns[0].linkTo.dataTableId: it must be an id",
        "{'newColumns':[{'name':'customer','type':'LINK','linkTo':{'key':'customers'}}]}|"
            + "The plan has an unknown field at tables[0].newColumns[0].linkTo.key",
        "{'links':{'customer':['name']}}|The plan is not valid at tables[0].links.customer: it must be a JSON object",
        "{'links':{'customer':{'columns':'name'}}}|The plan is not valid at tables[0].links.customer.columns: it must be",
        "{'links':{'customer':{'columns':[],'labelColumn':1}}}|The plan is not valid at tables[0].links.customer.labelColumn: it must be text"
    })
    void testFindProblemChecksLinks(String table, @Nullable String expectedProblem) {
        String tableWithKey = table.replaceFirst("\\{", "{'key':'orders','operations':['READ'],");
        String arguments = "{'plan':{'name':'A','tables':[" + tableWithKey + "]}}";

        String problem = findProblem("createByteChefApp", arguments.replace('\'', '"'));

        if (expectedProblem == null) {
            assertThat(problem).isNull();
        } else {
            assertThat(problem).contains(expectedProblem);
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
        "[]|",
        "[{'key':'helper','workflowUuid':'1'},{'key':'sales','workflowUuid':'2','projectDeploymentId':'9'}]|",
        "[{'key':'helper'}]|The plan is not valid at agents[0].workflowUuid: it must be text",
        "[{'key':'helper','workflowUuid':'1','purpose':'Helps'}]|The plan has an unknown field at agents[0].purpose",
        "[{'key':'helper','workflowUuid':'1','projectDeploymentId':'nine'}]|"
            + "The plan is not valid at agents[0].projectDeploymentId: it must be an id",
        "{'helper':'1'}|The plan is not valid at agents: it must be a JSON array of objects"
    })
    void testFindProblemChecksAgents(String agents, @Nullable String expectedProblem) {
        String arguments = "{'plan':{'name':'A','agents':" + agents + "}}";

        String problem = findProblem("createByteChefApp", arguments.replace('\'', '"'));

        assertThat(problem).isEqualTo(expectedProblem == null ? null : expectedProblem + ". Call the tool again.");
    }

    private static @Nullable String findProblem(String tool, String arguments) {
        Map<String, ToolArgumentCheck> argumentChecks = ByteChefAppToolArgumentChecks.getArgumentChecks(
            publishArguments -> null);

        ToolArgumentCheck toolArgumentCheck = argumentChecks.get(tool);

        return toolArgumentCheck.findProblem(JsonUtils.read(arguments, new TypeReference<Map<String, Object>>() {}));
    }

    private static Stream<Object[]> getExamples() throws IOException {
        try (InputStream inputStream = ByteChefAppToolArgumentChecksTest.class.getResourceAsStream(
            "/toolApprovalArguments.json")) {

            List<Map<String, String>> examples = JsonUtils.read(inputStream, new TypeReference<>() {});

            return examples.stream()
                .map(example -> new Object[] {
                    example.get("tool"), example.get("name"), example.get("arguments"), example.get("problem")
                });
        }
    }
}
