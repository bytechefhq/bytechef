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

package com.bytechef.automation.ai.a2a.tool.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.agui.core.exception.AGUIException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.agent.tool.AgentTypeProvider;
import com.bytechef.ai.copilot.agent.SliceSpringAIAgent;
import com.bytechef.ai.copilot.util.SourceProvider;
import com.bytechef.automation.ai.a2a.tool.A2aServerAgentType;
import com.bytechef.automation.ai.a2a.tool.A2aServerAgentTypeProvider;
import com.bytechef.automation.ai.a2a.tool.A2aServerCopilotSource;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactories;
import com.bytechef.automation.ai.a2a.tool.A2aServerToolCallbacksFactory;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

/**
 * @author Ivica Cardic
 */
class A2aServerAgentConfigurationTest {

    private static final Resource PROMPT_RESOURCE = new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8));

    private final A2aServerAgentConfiguration a2aServerAgentConfiguration = new A2aServerAgentConfiguration();

    @Test
    void testTheServiceLoaderFindsTheSourceAndAgentTypes() {
        ServiceLoader<AgentTypeProvider> agentTypeProviders = ServiceLoader.load(AgentTypeProvider.class);
        ServiceLoader<SourceProvider> sourceProviders = ServiceLoader.load(SourceProvider.class);

        assertThat(agentTypeProviders)
            .filteredOn(A2aServerAgentTypeProvider.class::isInstance)
            .flatExtracting(AgentTypeProvider::agentTypes)
            .containsExactlyInAnyOrder(A2aServerAgentType.values());
        assertThat(sourceProviders)
            .filteredOn(A2aServerAgentTypeProvider.class::isInstance)
            .flatExtracting(SourceProvider::sources)
            .containsExactly(A2aServerCopilotSource.A2A_SERVER);
    }

    @Test
    void testA2aServerAskAgentIsRegisteredUnderTheA2aServerSourceId() throws AGUIException {
        SliceSpringAIAgent sliceSpringAIAgent = a2aServerAgentConfiguration.a2aServerAskSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class),
            A2aServerAgentConfigurationTest.<A2aServerToolCallbacksFactory>emptyProvider(), PROMPT_RESOURCE,
            mock(SecurityContextRehydrator.class),
            mock(OverrideChatClientResolver.class));

        assertThat(sliceSpringAIAgent.getAgentId()).isEqualTo("a2a_server_ask");
    }

    @Test
    void testA2aServerBuildAgentIsRegisteredUnderTheA2aServerSourceId() throws AGUIException {
        SliceSpringAIAgent sliceSpringAIAgent = a2aServerAgentConfiguration.a2aServerBuildSpringAIAgent(
            mock(ChatMemory.class), mock(ChatModel.class),
            A2aServerAgentConfigurationTest.<A2aServerToolCallbacksFactory>emptyProvider(), PROMPT_RESOURCE,
            mock(SecurityContextRehydrator.class),
            mock(OverrideChatClientResolver.class));

        assertThat(sliceSpringAIAgent.getAgentId()).isEqualTo("a2a_server_build");
    }

    @Test
    void testA2aServerAskAgentToolsAreReadOnly() {
        List<ToolCallback> toolCallbacks = a2aServerAgentConfiguration.a2aServerAskToolCallbacks(
            mock(SecurityContextRehydrator.class), A2aServerToolCallbacksFactories.create());

        assertThat(toolNames(toolCallbacks))
            .containsExactly("listA2aServers", "getA2aServer", "listA2aEligibleProjects", "listA2aEligibleWorkflows");
    }

    @Test
    void testA2aServerBuildAgentGetsOnlyTheA2aServerTools() {
        List<ToolCallback> toolCallbacks = a2aServerAgentConfiguration.a2aServerBuildToolCallbacks(
            mock(SecurityContextRehydrator.class), A2aServerToolCallbacksFactories.create());

        assertThat(toolNames(toolCallbacks))
            .containsExactly(
                "listA2aServers", "getA2aServer", "listA2aEligibleProjects", "listA2aEligibleWorkflows",
                "updateA2aServer", "createA2aProject", "updateA2aProject", "deleteA2aProject", "updateA2aSkill");
    }

    @Test
    void testA2aServerAgentsHaveNoToolsWithoutTheA2aServerToolCallbacksFactory() {
        SecurityContextRehydrator securityContextRehydrator = mock(SecurityContextRehydrator.class);

        assertThat(a2aServerAgentConfiguration.a2aServerAskToolCallbacks(securityContextRehydrator, null))
            .isEmpty();
        assertThat(a2aServerAgentConfiguration.a2aServerBuildToolCallbacks(securityContextRehydrator, null))
            .isEmpty();
    }

    @Test
    void testA2aServerAskPromptIsReadOnly() {
        assertThat(readResource("prompt_a2a_server_ask.txt"))
            .contains("parameters.a2aServerId", "getA2aServer", "READ-ONLY", "switch to Build mode")
            .doesNotContain("updateA2aServer", "createA2aProject", "deleteA2aProject", "updateA2aSkill");
    }

    @Test
    void testA2aServerBuildPromptTargetsTheOpenedServer() {
        assertThat(readResource("prompt_a2a_server_build.txt"))
            .contains(
                "parameters.a2aServerId", "getA2aServer", "updateA2aServer", "createA2aProject", "updateA2aProject",
                "deleteA2aProject", "updateA2aSkill", "never delete the A2A server");
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    private static String readResource(String name) {
        try (InputStream inputStream = new ClassPathResource(name).getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> emptyProvider() {
        return mock(ObjectProvider.class);
    }
}
