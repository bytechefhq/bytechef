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

package com.bytechef.server;

import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.copilot.agent.CopilotSpringAIAgent;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
record CopilotToolCoverage(
    Map<String, Set<String>> copilotToolNames, Set<String> aiHubAskToolNames, Set<String> aiHubBuildToolNames,
    Set<String> managementMcpToolNames) {

    static final Set<String> COPILOTS_WITHOUT_TOOLS = Set.of(
        "jsonSchemaBuilderAskSpringAIAgent", "sampleOutputAskSpringAIAgent");

    static final Set<String> ONLY_IN_COPILOTS_ASK = Set.of(
        "getClusterElementsInstructions", "getScriptCodeInstructions", "getWorkflowBuildInstructions");

    static final Set<String> ONLY_IN_COPILOTS_BUILD = Set.of(
        "configureMcpServer", "updateSampleOutput");

    static final Set<String> ONLY_IN_BYTECHEF_UI = Set.of(
        "askUserQuestion", "createConnection", "selectClusterElementPropertyOption", "selectConnection",
        "selectPropertyOption", "selectTriggerPropertyOption", "updateSampleOutput");

    static final Map<String, String> AI_HUB_ASK_REPLACEMENTS = Map.ofEntries(
        Map.entry("getCodeWorkflowSource", "explainCodeWorkflow"),
        Map.entry("getCustomComponentSource", "explainCustomComponent"),
        Map.entry("listCodeWorkflows", "explainCodeWorkflow"),
        Map.entry("listCustomComponents", "explainCustomComponent"),
        Map.entry("validateWorkflow", "checkWorkflow"));

    static final Map<String, String> AI_HUB_BUILD_REPLACEMENTS = Map.ofEntries(
        Map.entry("createAdditionalFilesInSkill", "authorSkill"),
        Map.entry("createAiSkill", "authorSkill"),
        Map.entry("createCodeWorkflow", "buildCodeWorkflow"),
        Map.entry("createCustomComponent", "buildCustomComponent"),
        Map.entry("getAiSkill", "authorSkill"),
        Map.entry("getAiSkillFileContent", "authorSkill"),
        Map.entry("getAiSkillFilePaths", "authorSkill"),
        Map.entry("getAiSkillVersions", "authorSkill"),
        Map.entry("getAiSkills", "authorSkill"),
        Map.entry("getClusterElementsInstructions", "buildWorkflow"),
        Map.entry("getCodeWorkflowSource", "buildCodeWorkflow"),
        Map.entry("getCustomComponentSource", "buildCustomComponent"),
        Map.entry("getScriptCodeInstructions", "buildWorkflow"),
        Map.entry("getWorkflowBuildInstructions", "buildWorkflow"),
        Map.entry("listCodeWorkflows", "buildCodeWorkflow"),
        Map.entry("publishCustomComponent", "buildCustomComponent"),
        Map.entry("removeFileInSkill", "authorSkill"),
        Map.entry("restoreAiSkillVersion", "authorSkill"),
        Map.entry("updateAiSkill", "authorSkill"),
        Map.entry("updateAiSkillContent", "authorSkill"),
        Map.entry("updateCodeWorkflowSource", "buildCodeWorkflow"),
        Map.entry("updateCustomComponentSource", "buildCustomComponent"),
        Map.entry("updateJsonSchema", "buildWorkflow"),
        Map.entry("updateScriptComponentCode", "buildWorkflow"),
        Map.entry("updateWorkflow", "buildWorkflow"),
        Map.entry("validateWorkflow", "checkWorkflow"));

    static final Map<String, String> MANAGEMENT_MCP_REPLACEMENTS = Map.ofEntries(
        Map.entry("createAdditionalFilesInSkill", "authorSkill"),
        Map.entry("createAiSkill", "authorSkill"),
        Map.entry("listConnectionsForComponent", "listConnections"),
        Map.entry("lookupActionPropertyOptions", "lookupPropertyOptions"),
        Map.entry("lookupTriggerPropertyOptions", "lookupPropertyOptions"),
        Map.entry("removeFileInSkill", "authorSkill"),
        Map.entry("restoreAiSkillVersion", "authorSkill"),
        Map.entry("updateAiSkill", "authorSkill"),
        Map.entry("updateAiSkillContent", "authorSkill"),
        Map.entry("updateJsonSchema", "updateWorkflow"),
        Map.entry("updateScriptComponentCode", "updateWorkflow"),
        Map.entry("validateTask", "checkWorkflow"),
        Map.entry("validateWorkflow", "checkWorkflow"));

    static CopilotToolCoverage of(ApplicationContext applicationContext) {
        Map<String, Set<String>> copilotToolNames = new TreeMap<>();

        Map<String, CopilotSpringAIAgent> copilots = applicationContext.getBeansOfType(CopilotSpringAIAgent.class);

        for (Map.Entry<String, CopilotSpringAIAgent> entry : copilots.entrySet()) {
            String beanName = entry.getKey();

            if (!beanName.startsWith("aiHub")) {
                copilotToolNames.put(beanName, getToolNames(entry.getValue()));
            }
        }

        Set<String> managementMcpToolNames = new TreeSet<>();

        Map<String, McpServerToolCallbackContributor> contributors = applicationContext.getBeansOfType(
            McpServerToolCallbackContributor.class);

        for (McpServerToolCallbackContributor contributor : contributors.values()) {
            managementMcpToolNames.addAll(toToolNames(contributor.getToolCallbacks()));
        }

        return new CopilotToolCoverage(
            copilotToolNames, getAiHubToolNames(applicationContext, "aiHubAskToolCallbacks"),
            getAiHubToolNames(applicationContext, "aiHubBuildToolCallbacks"), managementMcpToolNames);
    }

    Set<String> copilotsWithoutTools() {
        Set<String> copilotNames = new TreeSet<>();

        for (Map.Entry<String, Set<String>> entry : copilotToolNames.entrySet()) {
            Set<String> toolNames = entry.getValue();

            if (toolNames.isEmpty()) {
                copilotNames.add(entry.getKey());
            }
        }

        return copilotNames;
    }

    Map<String, Set<String>> missingFromAiHubAsk() {
        return getMissing(beanName -> isAutomation(beanName) && isAsk(beanName), aiHubAskToolNames);
    }

    Map<String, Set<String>> missingFromAiHubBuild() {
        return getMissing(beanName -> isAutomation(beanName) && !isAsk(beanName), aiHubBuildToolNames);
    }

    Map<String, Set<String>> missingFromManagementMcp() {
        return getMissing(beanName -> true, managementMcpToolNames);
    }

    private Map<String, Set<String>> getMissing(Predicate<String> beanNamePredicate, Set<String> availableToolNames) {
        Map<String, Set<String>> copilotNamesByMissingToolName = new TreeMap<>();

        for (Map.Entry<String, Set<String>> entry : copilotToolNames.entrySet()) {
            String beanName = entry.getKey();

            if (!beanNamePredicate.test(beanName)) {
                continue;
            }

            for (String toolName : entry.getValue()) {
                if (!availableToolNames.contains(toolName)) {
                    Set<String> copilotNames = copilotNamesByMissingToolName.computeIfAbsent(
                        toolName, key -> new TreeSet<>());

                    copilotNames.add(beanName);
                }
            }
        }

        return copilotNamesByMissingToolName;
    }

    private static Set<String> getAiHubToolNames(ApplicationContext applicationContext, String beanName) {
        Object aiHubModeToolCallbacks = applicationContext.getBean(beanName);

        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.addAll(getToolCallbacks(aiHubModeToolCallbacks, "pinned"));
        toolCallbacks.addAll(getToolCallbacks(aiHubModeToolCallbacks, "unpinned"));

        return toToolNames(toolCallbacks);
    }

    private static List<ToolCallback> getToolCallbacks(Object aiHubModeToolCallbacks, String methodName) {
        List<ToolCallback> toolCallbacks = ReflectionTestUtils.invokeMethod(aiHubModeToolCallbacks, methodName);

        return Objects.requireNonNull(toolCallbacks);
    }

    @SuppressWarnings("unchecked")
    private static Set<String> getToolNames(CopilotSpringAIAgent copilotSpringAIAgent) {
        List<ToolCallback> toolCallbacks = new ArrayList<>(
            (List<ToolCallback>) Objects.requireNonNull(
                ReflectionTestUtils.getField(copilotSpringAIAgent, SpringAIAgent.class, "toolCallbacks")));

        List<Object> tools = (List<Object>) Objects.requireNonNull(
            ReflectionTestUtils.getField(copilotSpringAIAgent, SpringAIAgent.class, "tools"));

        if (!tools.isEmpty()) {
            toolCallbacks.addAll(List.of(ToolCallbacks.from(tools.toArray())));
        }

        return toToolNames(toolCallbacks);
    }

    private static boolean isAsk(String beanName) {
        return beanName.contains("Ask");
    }

    private static boolean isAutomation(String beanName) {
        return !beanName.toLowerCase(Locale.ROOT)
            .contains("embedded");
    }

    private static Set<String> toToolNames(Collection<ToolCallback> toolCallbacks) {
        Set<String> toolNames = new TreeSet<>();

        for (ToolCallback toolCallback : toolCallbacks) {
            ToolDefinition toolDefinition = toolCallback.getToolDefinition();

            toolNames.add(toolDefinition.name());
        }

        return toolNames;
    }
}
