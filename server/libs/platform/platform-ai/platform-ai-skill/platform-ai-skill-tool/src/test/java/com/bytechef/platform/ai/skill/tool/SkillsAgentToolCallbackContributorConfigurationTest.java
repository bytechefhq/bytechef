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

import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import java.util.EnumSet;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
class SkillsAgentToolCallbackContributorConfigurationTest {

    @Test
    void testTheAskHubGetsTheReadTools() {
        assertThat(contribute(AgentToolScope.AI_HUB_ASK, new ReadSkillsTools(mock(SkillsTools.class))))
            .extracting(ContributedToolCallback::name)
            .containsExactlyInAnyOrder(
                "getAiSkill", "getAiSkillFileContent", "getAiSkillFilePaths", "getAiSkillVersions", "getAiSkills");
    }

    @Test
    void testOtherScopesGetNothing() {
        ReadSkillsTools readSkillsTools = new ReadSkillsTools(mock(SkillsTools.class));

        for (AgentToolScope scope : EnumSet.complementOf(EnumSet.of(AgentToolScope.AI_HUB_ASK))) {
            assertThat(contribute(scope, readSkillsTools)).isEmpty();
        }
    }

    @Test
    void testContributesNothingWithoutTheSkillTools() {
        assertThat(contribute(AgentToolScope.AI_HUB_ASK, null)).isEmpty();
    }

    private static List<ContributedToolCallback> contribute(
        AgentToolScope scope, @Nullable ReadSkillsTools readSkillsTools) {

        AgentToolCallbackContributor contributor = new SkillsAgentToolCallbackContributorConfiguration()
            .skillsAgentToolCallbackContributor(provider(readSkillsTools));

        return contributor.getToolCallbacks(scope);
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(@Nullable T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);

        when(provider.getIfAvailable()).thenReturn(value);

        return provider;
    }
}
