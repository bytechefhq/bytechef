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
