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

package com.bytechef.platform.ai.skill.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.catalog.AgentToolChatClientFactory;
import com.bytechef.ai.tool.catalog.AgentToolDefinition;
import com.bytechef.ai.tool.catalog.AgentToolVariant;
import com.bytechef.ai.tool.catalog.SubAgentChatModelResolver;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class SkillsAgentToolContributorConfigurationTest {

    private final AgentToolChatClientFactory skillsAskFactory = mock(AgentToolChatClientFactory.class);
    private final AgentToolChatClientFactory skillsBuildFactory = mock(AgentToolChatClientFactory.class);

    @Test
    void testContributesAuthorSkillToTheAiHubAndTheManagementMcpServer() {
        AgentToolDefinition definition = authorSkillDefinition();

        assertThat(definition.name()).isEqualTo("authorSkill");
        assertThat(definition.agentType()).isEqualTo(SkillAgentType.SKILLS);
        assertThat(definition.scopes()).isEqualTo(Set.of(AgentToolScope.AI_HUB, AgentToolScope.MANAGEMENT_MCP));
        assertThat(definition.askCapable()).isTrue();
    }

    @Test
    void testEachVariantUsesItsOwnSkillsFactory() {
        AgentToolDefinition definition = authorSkillDefinition();

        assertThat(definition.chatClientFactory(AgentToolVariant.ASK)).isSameAs(skillsAskFactory);
        assertThat(definition.chatClientFactory(AgentToolVariant.BUILD)).isSameAs(skillsBuildFactory);
    }

    @Test
    void testAuthorSkillSuppliesItsInstructions() {
        assertThat(authorSkillDefinition().instructions(Set.of("authorSkill")))
            .contains("author or change a skill with authorSkill");
    }

    private AgentToolDefinition authorSkillDefinition() {
        List<AgentToolDefinition> definitions = new SkillsAgentToolContributorConfiguration()
            .skillsAgentToolContributor(
                present(skillsAskFactory), present(skillsBuildFactory),
                present(mock(SubAgentChatModelResolver.class)))
            .getAgentToolDefinitions();

        assertThat(definitions).hasSize(1);

        return definitions.getFirst();
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> present(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }
}
