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

package com.bytechef.component.ai.agent.utils;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.test.jsonasssert.JsonFileAssert;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * @author Ivica Cardic
 */
public class AiAgentUtilsComponentHandlerTest {

    @Test
    public void testGetComponentDefinition() {
        JsonFileAssert.assertEquals(
            "definition/ai_agent-utils_v1.json",
            createComponentHandler(true, true, true, "test-key").getDefinition());
    }

    @Test
    public void testGetComponentDefinitionHasTheBuiltInElementsTheAiAgentCompilerUses() {
        assertThat(clusterElementNames(createComponentHandler(false, false, false, null)))
            .contains(
                AiAgentConstants.APPROVAL_TOOL_GATE_ELEMENT_NAME, AiAgentConstants.ASK_USER_QUESTION_TOOL_ELEMENT_NAME,
                AiAgentConstants.AUTO_MEMORY_TOOL_ELEMENT_NAME);
    }

    @Test
    public void testGetComponentDefinitionLeavesOutFileSystemToolsUnlessEnabled() {
        assertThat(clusterElementNames(createComponentHandler(false, false, false, null)))
            .doesNotContain("fileSystemTools", "grepTool", "globTool", "listDirectoryTool");
        assertThat(clusterElementNames(createComponentHandler(true, false, false, null)))
            .contains("fileSystemTools", "grepTool", "globTool", "listDirectoryTool");
    }

    @Test
    public void testGetComponentDefinitionLeavesOutShellToolsUnlessEnabled() {
        assertThat(clusterElementNames(createComponentHandler(true, false, false, null)))
            .doesNotContain("shellTools");
        assertThat(clusterElementNames(createComponentHandler(false, true, false, null))).contains("shellTools");
    }

    @Test
    public void testGetComponentDefinitionIncludesBraveWebSearchToolOnlyWhenEnabledWithApiKey() {
        assertThat(clusterElementNames(createComponentHandler(false, false, true, "test-key")))
            .contains("braveWebSearchTool");
        assertThat(clusterElementNames(createComponentHandler(false, false, false, "test-key")))
            .doesNotContain("braveWebSearchTool");
        assertThat(clusterElementNames(createComponentHandler(false, false, true, null)))
            .doesNotContain("braveWebSearchTool");
        assertThat(clusterElementNames(createComponentHandler(false, false, true, " ")))
            .doesNotContain("braveWebSearchTool");
    }

    private static List<String> clusterElementNames(AiAgentUtilsComponentHandler componentHandler) {
        ComponentDefinition componentDefinition = componentHandler.getDefinition();

        List<ClusterElementDefinition<?>> clusterElements = componentDefinition.getClusterElements();

        return clusterElements.stream()
            .map(ClusterElementDefinition::getName)
            .toList();
    }

    private static AiAgentUtilsComponentHandler createComponentHandler(
        boolean fileSystemEnabled, boolean shellEnabled, boolean braveEnabled, String braveApiKey) {

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Ai ai = applicationProperties.getAi();

        ApplicationProperties.Ai.Brave brave = ai.getBrave();

        brave.setApiKey(braveApiKey);
        brave.setEnabled(braveEnabled);

        ApplicationProperties.Ai.AgentUtils agentUtils = ai.getAgentUtils();

        agentUtils.getFileSystem()
            .setEnabled(fileSystemEnabled);
        agentUtils.getShell()
            .setEnabled(shellEnabled);
        agentUtils.getWorkspace()
            .setBasedir("build/ai-agent-workspaces");

        return new AiAgentUtilsComponentHandler(
            Mockito.mock(AiAgentToolFacade.class), Mockito.mock(AiSkillFacade.class), applicationProperties,
            List.of(), null, null, null, null, null, null, null, List.of(), List.of());
    }
}
