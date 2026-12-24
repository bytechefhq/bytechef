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

package com.bytechef.automation.ai.agent.channel;

import static com.bytechef.component.definition.ComponentDsl.action;
import static com.bytechef.component.definition.ComponentDsl.agentChannel;
import static com.bytechef.component.definition.ComponentDsl.agentChannelRequest;
import static com.bytechef.component.definition.ComponentDsl.agentReply;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.component;
import static com.bytechef.component.definition.ComponentDsl.connection;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.ApprovalDelivery;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.Binding;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.TypingDelivery;
import com.bytechef.automation.ai.agent.config.TestComponentDefinitions;
import com.bytechef.component.definition.ComponentDsl;
import com.bytechef.component.definition.ComponentDsl.ModifiableActionDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.ai.agent.TypingIndicatorFunction;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class AgentChannelResolverTest {

    private final ComponentDefinitionService componentDefinitionService =
        TestComponentDefinitions.componentDefinitionService();
    private final AgentChannelResolver agentChannelResolver = new AgentChannelResolver(componentDefinitionService);

    @Test
    void testResolveProjectsTheComponentDeclarationOntoTheChannel() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("slack")
            .orElseThrow();

        assertThat(resolvedAgentChannel.name()).isEqualTo("slack");
        assertThat(resolvedAgentChannel.title()).isEqualTo("Slack");
        assertThat(resolvedAgentChannel.triggerType()).isEqualTo("slack/v1/newMessage");
        assertThat(resolvedAgentChannel.replyActionType()).isEqualTo("slack/v1/sendChannelMessage");
        assertThat(resolvedAgentChannel.componentName()).isEqualTo("slack");
        assertThat(resolvedAgentChannel.approvalDelivery())
            .isEqualTo(new ApprovalDelivery("slack", "slack", true,
                Set.of("channel", "threadTs", "questionThreadId", "questionPersonId")));

        Binding binding = resolvedAgentChannel.binding();

        assertThat(binding.conversationIdPath()).isEqualTo("conversationId");
        assertThat(binding.messagePath()).isEqualTo("message");
        assertThat(binding.attachmentsPath()).isEqualTo("attachments");
        assertThat(binding.replyMessageProperty()).isEqualTo("text");
        assertThat(binding.replyConversationIdProperty()).isEqualTo("channel");
    }

    @Test
    void testResolveToleratesAnApprovalChannelWithoutAnElement() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("telegram")
            .orElseThrow();

        assertThat(resolvedAgentChannel.approvalDelivery()).isEqualTo(
            new ApprovalDelivery("telegram", "telegram", true, Set.of()));
    }

    @Test
    void testResolveReadsTriggerPropertyDefaultsAndNames() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("chat")
            .orElseThrow();

        assertThat(resolvedAgentChannel.triggerPropertyDefaults()).containsExactly(entry("mode", 1L));
        assertThat(resolvedAgentChannel.triggerPropertyNames()).containsExactly("mode");
        assertThat(resolvedAgentChannel.connectionRequired()).isFalse();
    }

    @Test
    void testResolveCarriesDeclaredTriggerAndReplyParameters() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("workflowCall")
            .orElseThrow();

        assertThat(resolvedAgentChannel.triggerParameters()).containsOnlyKeys("inputSchema");

        Binding binding = resolvedAgentChannel.binding();

        assertThat(binding.replyMessageProperty()).isEqualTo("response.message");
        assertThat(binding.replyFixedParameters()).containsOnlyKeys("outputSchema");
    }

    @Test
    void testResolveReadsRequiredReplyPropertyNames() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("twilio")
            .orElseThrow();

        assertThat(resolvedAgentChannel.requiredReplyPropertyNames()).containsExactly("From", "To", "Body");
        assertThat(resolvedAgentChannel.triggerPropertyNames()).containsExactly("number");

        Binding binding = resolvedAgentChannel.binding();

        assertThat(binding.replyChannelParameters()).containsExactly(entry("number", "From"));
    }

    @Test
    void testResolveReportsAChannelWithTriggerPropertiesAsConfigurable() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("chat")
            .orElseThrow();

        assertThat(resolvedAgentChannel.connectionRequired()).isFalse();
        assertThat(resolvedAgentChannel.propertiesConfigurable()).isTrue();
    }

    @Test
    void testResolveReportsAChannelWhosePropertiesArePinnedAsNotConfigurable() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("workflowCall")
            .orElseThrow();

        assertThat(resolvedAgentChannel.triggerPropertyNames()).containsExactly("inputSchema");
        assertThat(resolvedAgentChannel.triggerParameters()).containsOnlyKeys("inputSchema");
        assertThat(resolvedAgentChannel.propertiesConfigurable()).isFalse();
    }

    @Test
    void testResolveReportsAPropertylessChannelAsNotConfigurable() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve("telegram")
            .orElseThrow();

        assertThat(resolvedAgentChannel.triggerPropertyNames()).isEmpty();
        assertThat(resolvedAgentChannel.propertiesConfigurable()).isFalse();
        assertThat(resolvedAgentChannel.connectionRequired()).isTrue();
    }

    @Test
    void testResolveHasNoRequiredReplyPropertyNamesWithoutAReplyAction() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve(AiAgentChannelType.SCHEDULE)
            .orElseThrow();

        assertThat(resolvedAgentChannel.requiredReplyPropertyNames()).isEmpty();
    }

    @Test
    void testResolveIsEmptyForAnUndeclaredChannel() {
        Optional<ResolvedAgentChannel> resolvedAgentChannel = agentChannelResolver.resolve("nope");

        assertThat(resolvedAgentChannel).isEmpty();
    }

    @Test
    void testResolveSynthesizesTheScheduleEntry() {
        ResolvedAgentChannel resolvedAgentChannel = agentChannelResolver.resolve(AiAgentChannelType.SCHEDULE)
            .orElseThrow();

        assertThat(resolvedAgentChannel.triggerType()).isEqualTo("schedule/v1/cron");
        assertThat(resolvedAgentChannel.replyActionType()).isNull();
        assertThat(resolvedAgentChannel.connectionRequired()).isFalse();
        assertThat(resolvedAgentChannel.approvalDelivery()).isNull();
        assertThat(resolvedAgentChannel.triggerPropertyNames()).containsExactly("expression", "timezone");
        assertThat(resolvedAgentChannel.triggerPropertyDefaults()).isEqualTo(Map.of("timezone", "UTC"));

        Binding binding = resolvedAgentChannel.binding();

        assertThat(binding.conversationIdPath()).isNull();
        assertThat(binding.messagePath()).isNull();
        assertThat(binding.attachmentsPath()).isNull();
        assertThat(binding.replyMessageProperty()).isNull();
    }

    @Test
    void testResolveAllIncludesTheSynthesizedScheduleEntry() {
        List<ResolvedAgentChannel> resolvedAgentChannels = agentChannelResolver.resolveAll();

        assertThat(resolvedAgentChannels).extracting(ResolvedAgentChannel::name)
            .containsExactly("chat", "workflowCall", "slack", "telegram", "twilio", AiAgentChannelType.SCHEDULE);

        ResolvedAgentChannel scheduleChannel = resolvedAgentChannels.get(resolvedAgentChannels.size() - 1);

        assertThat(scheduleChannel.name()).isEqualTo(AiAgentChannelType.SCHEDULE);
        assertThat(scheduleChannel.replyActionType()).isNull();
        assertThat(scheduleChannel.connectionRequired()).isFalse();
        assertThat(scheduleChannel.title()).isEqualTo("Schedule");
    }

    @Test
    void testResolveProjectsTheTypingIndicatorAndTheThread() {
        ModifiableTriggerDefinition triggerDefinition = trigger("newMessage")
            .type(TriggerType.STATIC_WEBHOOK)
            .output(outputSchema(agentChannelRequest(string("messageId"), string("personId"), string("threadId"))))
            .agentRequest(
                agentRequest().messageId("messageId")
                    .personId("personId")
                    .threadId("threadId"));
        ModifiableActionDefinition actionDefinition = action("sendMessage")
            .properties(string("channel"), string("text"), string("thread"))
            .agentReply(
                agentReply().conversationId("channel")
                    .message("text")
                    .threadId("thread"));

        ComponentDefinition componentDefinition = new ComponentDefinition(
            component("acme")
                .connection(connection())
                .triggers(triggerDefinition)
                .actions(actionDefinition)
                .clusterElements(
                    ComponentDsl.<TypingIndicatorFunction>clusterElement("typing")
                        .type(TypingIndicatorFunction.TYPING_INDICATORS)
                        .properties(string("conversationId"), string("threadId"))
                        .object(() -> (inputParameters, connectionParameters, context) -> null))
                .agentChannels(
                    agentChannel("acme", triggerDefinition, actionDefinition).title("Acme")
                        .typingIndicator("typing")));

        ComponentDefinitionService acmeComponentDefinitionService = mock(ComponentDefinitionService.class);

        when(acmeComponentDefinitionService.fetchAgentChannelDefinition("acme")).thenReturn(
            Optional.of(
                componentDefinition.getAgentChannels()
                    .getFirst()));
        when(acmeComponentDefinitionService.getComponentDefinition(anyString(), any())).thenReturn(componentDefinition);

        ResolvedAgentChannel resolvedAgentChannel = new AgentChannelResolver(acmeComponentDefinitionService)
            .resolve("acme")
            .orElseThrow();

        assertThat(resolvedAgentChannel.typingDelivery()).isEqualTo(
            new TypingDelivery("acme", 1, "typing", true, Set.of("conversationId", "threadId")));

        Binding binding = resolvedAgentChannel.binding();

        assertThat(binding.messageIdPath()).isEqualTo("messageId");
        assertThat(binding.personIdPath()).isEqualTo("personId");
        assertThat(binding.threadIdPath()).isEqualTo("threadId");
        assertThat(binding.replyThreadIdProperty()).isEqualTo("thread");
    }
}
