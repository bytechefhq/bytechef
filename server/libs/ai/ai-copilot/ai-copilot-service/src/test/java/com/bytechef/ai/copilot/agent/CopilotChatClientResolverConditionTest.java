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

package com.bytechef.ai.copilot.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.ai.provider.catalog.CatalogChatClientResolver;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @author Ivica Cardic
 */
class CopilotChatClientResolverConditionTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withBean(ApplicationProperties.class, ApplicationProperties::new)
        .withBean(CatalogChatClientResolver.class, () -> mock(CatalogChatClientResolver.class))
        .withUserConfiguration(CopilotChatClientResolver.class);

    @Test
    void testResolverLoadsWhenCopilotIsEnabled() {
        contextRunner.withPropertyValues("bytechef.ai.copilot.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(OverrideChatClientResolver.class));
    }

    @Test
    void testResolverLoadsWhenOnlyAiHubIsEnabled() {
        contextRunner.withPropertyValues("bytechef.ai.hub.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(OverrideChatClientResolver.class));
    }

    @Test
    void testResolverBacksOffWhenCopilotAndAiHubAreDisabled() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(OverrideChatClientResolver.class));
        contextRunner.withPropertyValues("bytechef.ai.copilot.enabled=false", "bytechef.ai.hub.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(OverrideChatClientResolver.class));
    }
}
