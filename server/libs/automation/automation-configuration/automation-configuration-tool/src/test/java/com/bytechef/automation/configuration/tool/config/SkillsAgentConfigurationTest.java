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
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
class SkillsAgentConfigurationTest {

    private static final String SKILL_COMPOSER_INTENT = "createSkill";

    private static final List<Pattern> TOOL_NAME_PATTERNS = List.of(
        Pattern.compile("`(\\w+)\\("), Pattern.compile("`((?:create|get|update|remove)\\w+)`"));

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

    @Test
    void testTheBuildPromptCoversCreatingASkillFromTheComposerConversation() throws IOException {
        String composerSection = skillComposerSection();

        assertThat(composerSection)
            .contains("`parameters.intent` is `" + SKILL_COMPOSER_INTENT + "`")
            .contains("Ask focused clarifying questions")
            .contains("Call `createAiSkill` only after the user confirms")
            .contains("Call `createAiSkill` exactly once per conversation");
    }

    @Test
    void testTheComposerSectionNamesOnlyToolsTheBuildAgentHolds() throws IOException {
        Set<String> heldToolNames = new HashSet<>();

        for (Method method : SkillsTools.class.getMethods()) {
            if (method.getAnnotation(Tool.class) != null) {
                heldToolNames.add(method.getName());
            }
        }

        String composerSection = skillComposerSection();
        Set<String> mentionedToolNames = new HashSet<>();

        for (Pattern toolNamePattern : TOOL_NAME_PATTERNS) {
            Matcher matcher = toolNamePattern.matcher(composerSection);

            while (matcher.find()) {
                mentionedToolNames.add(matcher.group(1));
            }
        }

        mentionedToolNames.remove(SKILL_COMPOSER_INTENT);

        assertThat(mentionedToolNames).contains("createAiSkill", "createAdditionalFilesInSkill");
        assertThat(heldToolNames).containsAll(mentionedToolNames);
    }

    private static String skillComposerSection() throws IOException {
        Resource resource = new ClassPathResource("prompt_skills_build.txt");

        String buildPrompt = resource.getContentAsString(StandardCharsets.UTF_8);

        int sectionStart = buildPrompt.indexOf("## Skill Composer");

        assertThat(sectionStart).isNotNegative();

        int sectionEnd = buildPrompt.indexOf("\n---", sectionStart);

        return buildPrompt.substring(sectionStart, sectionEnd);
    }

    private static SkillsAgentConfiguration newSkillsAgentConfiguration() {
        Resource promptResource = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

        return new SkillsAgentConfiguration(
            promptResource, promptResource, mock(WorkflowValidatorTools.class), mock(WorkflowInstructionTools.class));
    }
}
