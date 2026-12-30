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

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaAnnotation;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaModifier;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class SecretRestoringToolNamesTest {

    private static final String AGENT_TYPE = "com.bytechef.ai.agent.tool.AgentType";
    private static final String PROVIDER_CLASS_NAME =
        "com.bytechef.ee.platform.ai.guardrails.engine.WorkspaceGuardrailsProviderImpl";
    private static final String TOOL_ANNOTATION = "org.springframework.ai.tool.annotation.Tool";
    private static final String TOOL_CALLBACK = "org.springframework.ai.tool.ToolCallback";
    private static final String TOOL_NAME_FIELD = "TOOL_NAME";

    @Test
    void testEveryToolThatGetsSecretsBackExists() throws ReflectiveOperationException {
        assertThat(getDefinedToolNames())
            .as("A renamed tool must be renamed in the list of tools that get hidden secrets back.")
            .containsAll(getSecretRestoringToolNames());
    }

    @Test
    void testEveryHelperThatGetsLabelsExists() throws ReflectiveOperationException {
        assertThat(getAgentTypeKeys())
            .as("A renamed helper must be renamed in the list of helpers that get the labels of hidden secrets.")
            .containsAll(getToolNames("LABEL_RECEIVING_TOOL_NAMES"));
    }

    @Test
    void testOnlyTheFourBuildingHelpersGetLabels() throws ReflectiveOperationException {
        assertThat(getToolNames("LABEL_RECEIVING_TOOL_NAMES")).containsExactlyInAnyOrder(
            "buildCodeWorkflow", "buildCustomComponent", "buildWorkflow", "importWorkflow");
    }

    @Test
    void testAToolGetsEitherTheSecretOrTheLabel() throws ReflectiveOperationException {
        assertThat(getToolNames("LABEL_RECEIVING_TOOL_NAMES"))
            .doesNotContainAnyElementsOf(getSecretRestoringToolNames());
    }

    @Test
    void testNoListedNameCanBeTheNameOfAComponentTool() throws ReflectiveOperationException {
        assertThat(getToolNames("LABEL_RECEIVING_TOOL_NAMES")).noneMatch(toolName -> toolName.contains("_"));
        assertThat(getSecretRestoringToolNames()).noneMatch(toolName -> toolName.contains("_"));
    }

    @Test
    void testAMethodThatIsNoToolIsNotTakenForOne() throws ReflectiveOperationException {
        assertThat(getDefinedToolNames()).contains("updateWorkflow", "updateAiAgent")
            .doesNotContain("call", "getToolDefinition", TOOL_NAME_FIELD);
    }

    private static Set<String> getDefinedToolNames() throws ReflectiveOperationException {
        Set<String> toolNames = new TreeSet<>();

        for (JavaClass javaClass : ServerClasses.getJavaClasses()) {
            for (JavaMethod javaMethod : javaClass.getMethods()) {
                if (javaMethod.isAnnotatedWith(TOOL_ANNOTATION)) {
                    toolNames.add(getToolName(javaMethod));
                }
            }

            if (javaClass.isAssignableTo(TOOL_CALLBACK)) {
                Optional<JavaField> toolNameFieldOptional = javaClass.tryGetField(TOOL_NAME_FIELD);

                if (toolNameFieldOptional.isPresent()) {
                    toolNames.add(getToolName(toolNameFieldOptional.get()));
                }
            }
        }

        return toolNames;
    }

    private static String getToolName(JavaField toolNameField) throws ReflectiveOperationException {
        assertThat(toolNameField.getModifiers()).contains(JavaModifier.STATIC);

        Field field = toolNameField.reflect();

        field.setAccessible(true);

        return (String) field.get(null);
    }

    private static String getToolName(JavaMethod javaMethod) {
        JavaAnnotation<JavaMethod> toolAnnotation = javaMethod.getAnnotationOfType(TOOL_ANNOTATION);

        return toolAnnotation.tryGetExplicitlyDeclaredProperty("name")
            .map(String::valueOf)
            .filter(name -> !name.isBlank())
            .orElse(javaMethod.getName());
    }

    private static Set<String> getAgentTypeKeys() throws ReflectiveOperationException {
        Set<String> agentTypeKeys = new TreeSet<>();

        for (JavaClass javaClass : ServerClasses.getJavaClasses()) {
            if (!javaClass.isEnum() || !javaClass.isAssignableTo(AGENT_TYPE)) {
                continue;
            }

            Class<?> agentTypeClass = javaClass.reflect();

            Method keyMethod = agentTypeClass.getMethod("key");

            for (Object agentType : agentTypeClass.getEnumConstants()) {
                agentTypeKeys.add((String) keyMethod.invoke(agentType));
            }
        }

        return agentTypeKeys;
    }

    private static Set<String> getSecretRestoringToolNames() throws ReflectiveOperationException {
        return getToolNames("DEFINITION_WRITING_TOOL_NAMES");
    }

    @SuppressWarnings("unchecked")
    private static Set<String> getToolNames(String fieldName) throws ReflectiveOperationException {
        Class<?> providerClass = Class.forName(PROVIDER_CLASS_NAME);

        Field field = providerClass.getDeclaredField(fieldName);

        field.setAccessible(true);

        return (Set<String>) field.get(null);
    }
}
