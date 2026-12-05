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

package com.bytechef.automation.configuration.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.automation.configuration.tool.ReadProjectTools;
import com.bytechef.automation.configuration.tool.ReadProjectWorkflowTools;
import com.bytechef.platform.ai.skill.tool.ReadSkillsTools;
import com.bytechef.platform.ai.skill.tool.SkillsTools;
import com.bytechef.platform.ai.tool.WebSearchToolCallbackProvider;
import com.bytechef.platform.component.tool.ComponentTools;
import com.bytechef.platform.workflow.tool.WorkflowInstructionTools;
import com.bytechef.platform.workflow.tool.WorkflowValidatorTools;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
class SkillsAgentConfigurationTest {

    private final SkillsAgentConfiguration skillsAgentConfiguration = newSkillsAgentConfiguration();

    @Test
    void testTheAskFactoryReturnsTheBeanClientForANullModelAndRebuildsForAnOverrideModel() {
        ChatModel chatModel = mock(ChatModel.class);
        ReadProjectTools readProjectTools = mock(ReadProjectTools.class);
        ReadProjectWorkflowTools readProjectWorkflowTools = mock(ReadProjectWorkflowTools.class);
        ReadSkillsTools readSkillsTools = mock(ReadSkillsTools.class);

        ChatClient beanClient = skillsAgentConfiguration.skillsAskSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, readSkillsTools);

        AgentToolChatClientFactory factory = skillsAgentConfiguration.skillsAskSubAgentChatClientFactory(
            beanClient, chatModel, readProjectTools, readProjectWorkflowTools, readSkillsTools,
            mock(WebSearchToolCallbackProvider.class));

        assertThat(factory.get(null)).isSameAs(beanClient);
        assertThat(factory.get(mock(ChatModel.class))).isNotSameAs(beanClient);
    }

    @Test
    void testTheBuildFactoryReturnsTheBeanClientForANullModelAndRebuildsForAnOverrideModel() {
        ChatModel chatModel = mock(ChatModel.class);
        ReadProjectTools readProjectTools = mock(ReadProjectTools.class);
        ReadProjectWorkflowTools readProjectWorkflowTools = mock(ReadProjectWorkflowTools.class);
        SkillsTools skillsTools = mock(SkillsTools.class);
        ComponentTools componentTools = mock(ComponentTools.class);

        ChatClient beanClient = skillsAgentConfiguration.skillsBuildSubAgentChatClient(
            chatModel, readProjectTools, readProjectWorkflowTools, skillsTools, componentTools);

        AgentToolChatClientFactory factory = skillsAgentConfiguration.skillsBuildSubAgentChatClientFactory(
            beanClient, readProjectTools, readProjectWorkflowTools, skillsTools, componentTools);

        assertThat(factory.get(null)).isSameAs(beanClient);
        assertThat(factory.get(mock(ChatModel.class))).isNotSameAs(beanClient);
    }

    private static SkillsAgentConfiguration newSkillsAgentConfiguration() {
        Resource promptResource = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

        return new SkillsAgentConfiguration(
            promptResource, promptResource, mock(WorkflowValidatorTools.class), mock(WorkflowInstructionTools.class));
    }
}
