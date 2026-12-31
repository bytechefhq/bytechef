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

package com.bytechef.automation.ai.agent.util;

import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AGENT_OUTPUT_EXPRESSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AGENT_UUID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_CHAT_TYPE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_NODE_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_STREAM_CHAT_TYPE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AI_AGENT_UTILS_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_EXPIRES_IN_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_EXPIRES_IN_UNIT_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_GATE_NODE_SUFFIX;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TASK_CHANNEL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TASK_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_GATE_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_GATE_NAME_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_GATE_NAME_VALUE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.APPROVAL_TOOL_NODE_SUFFIX;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.ASK_USER_QUESTION_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.AUTO_MEMORY_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.BRANCH_IN_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.BRANCH_OUT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.BRANCH_TYPE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CALL_AI_AGENT_CONVERSATION_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CALL_AI_AGENT_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_COMPACTION_STRATEGY_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_COMPACTION_STRATEGY_TURN_WINDOW;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_COMPONENT_VERSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_CONVERSATION_ID_EXPRESSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_MAX_TURNS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CHAT_MEMORY_MAX_TURNS_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_APPROVAL_CHANNELS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_CHAT_MEMORY;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_MODEL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_RAG;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_TOOLS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_TYPING_INDICATORS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CLUSTER_KEY_VECTOR_STORE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.CONVERSATION_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_ATTACHMENTS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_CHANNEL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_CONVERSATION_ID;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_MESSAGE_ID;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_TEXT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.FIELD_THREAD_ID;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_APPROVAL_GATE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_CHAT_MEMORY;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_KNOWLEDGE_BASE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_MODEL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_SKILL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KIND_TOOL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KNOWLEDGE_BASE_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.KNOWLEDGE_BASE_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MESSAGE_FROM_AI_EXPRESSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MESSAGE_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_MODEL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_PARAMETERS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_PROVIDER;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_REASONING_EFFORT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_THINKING;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.MODEL_PARAM_WEB_SEARCH;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_ANSWER_RAG_COMPONENT;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_CHANNEL_CLUSTER_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_CHANNEL_COMPONENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_CHANNEL_COMPONENT_VERSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_CHANNEL_PARAMETERS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_CONVERSATION_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_NODE_SUFFIX;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.QUESTION_TRIGGER_NAME_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.RAG_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.RAG_PARAM_SIMILARITY_THRESHOLD;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.RAG_PARAM_TOP_K;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SCHEDULE_PROMPT_PARAMETER;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SCHEDULE_QUESTION_CHANNEL_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILLS_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILLS_TOOL_ELEMENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_ID_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_MANAGEMENT_ACTION_NAMES;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_VERSIONS_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SKILL_VERSION_PARAMETER;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.SYSTEM_PROMPT_PARAMETER;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_DESCRIPTION_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_NAME_PARAM;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_ACTION_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_COMPONENT_NAME;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_COMPONENT_VERSION;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_MODEL_FILLED_INPUTS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_PARAMETERS;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TOOL_PARAM_REQUIRES_APPROVAL;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.TYPING_INDICATOR_NODE_SUFFIX;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.VAR_SET_TYPE;
import static com.bytechef.automation.ai.agent.constant.AiAgentConstants.WORKFLOW_COMPONENT;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.ANSWERED_THROUGH_TRIGGER;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.FALLBACK;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_PERSON_ID;
import static com.bytechef.component.definition.approval.ApprovalChannelFunction.QUESTION_THREAD_ID;

import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.ApprovalDelivery;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.Binding;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.TypingDelivery;
import com.bytechef.automation.ai.agent.constant.AiAgentConstants;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.util.AiAgentSettingsUtils.ReasoningEffort;
import com.bytechef.automation.ai.agent.util.AiAgentSettingsUtils.WebSearchProvider;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.McpToolPermissions;
import com.bytechef.platform.component.domain.Property;
import com.bytechef.platform.configuration.constant.WorkflowExtConstants;
import com.bytechef.platform.constant.JobInputConstants;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class AiAgentWorkflowUtils {

    private static final String CHAT_COMPONENT = "chat";
    private static final Map<WebSearchProvider, WebSearchToolRef> WEB_SEARCH_TOOL_REFS = Map.of(
        WebSearchProvider.BRAVE, new WebSearchToolRef("brave", 1, "webSearch"),
        WebSearchProvider.FIRECRAWL, new WebSearchToolRef("firecrawl", 1, "search"));

    private AiAgentWorkflowUtils() {
    }

    public static String generate(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, @Nullable Long creatorUserId,
        ChannelResolver channelResolver, ToolResolver toolResolver) {

        Objects.requireNonNull(agent, "agent");
        Objects.requireNonNull(channels, "channels");
        Objects.requireNonNull(elements, "elements");
        Objects.requireNonNull(subAgentResolver, "subAgentResolver");
        Objects.requireNonNull(channelResolver, "channelResolver");
        Objects.requireNonNull(toolResolver, "toolResolver");

        List<ChannelNode> channelNodes = buildChannelNodes(channels, channelResolver);

        Map<String, Object> definition = new LinkedHashMap<>();

        definition.put("label", agent.getTitle());
        definition.put("description", "Auto-generated by Agents. Edits via the Agent Studio UI.");
        definition.put("inputs", List.of());
        definition.put("triggers", buildTriggers(channelNodes));
        definition.put(
            "tasks",
            List.of(
                buildBranchIn(agent, channelNodes),
                buildAiAgentNode(
                    agent, channels, elements, subAgentResolver, channelResolver, toolResolver),
                buildBranchOut(channelNodes)));

        return JsonUtils.write(definition);
    }

    @FunctionalInterface
    public interface ChannelResolver {

        @Nullable
        ResolvedAgentChannel resolve(String channelType);
    }

    @FunctionalInterface
    public interface SubAgentResolver {

        SubAgentRef resolve(Long referenceId);
    }

    @FunctionalInterface
    public interface ToolResolver {

        ResolvedTool resolve(String componentName, int componentVersion, String clusterElementName);
    }

    public record ResolvedTool(List<? extends Property> properties, boolean connection) {

        public static final ResolvedTool UNRESOLVED = new ResolvedTool(List.of(), true);

        public ResolvedTool {
            properties = List.copyOf(properties);
        }
    }

    public record SubAgentRef(String name, @Nullable String description, UUID agentUuid) {
    }

    public enum ConnectionRefOwnerKind {
        CHANNEL, ELEMENT, AGENT_SETTINGS
    }

    public record ConnectionRef(
        long ownerId, ConnectionRefOwnerKind ownerKind, String workflowNodeName, String workflowConnectionKey,
        boolean trigger) {
    }

    public static List<ConnectionRef> buildConnectionRefs(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        ChannelResolver channelResolver) {

        Objects.requireNonNull(agent, "agent");
        Objects.requireNonNull(channels, "channels");
        Objects.requireNonNull(elements, "elements");
        Objects.requireNonNull(channelResolver, "channelResolver");

        List<ConnectionRef> connectionRefs = new ArrayList<>();

        for (ChannelNode channelNode : buildChannelNodes(channels, channelResolver)) {
            ResolvedAgentChannel definition = channelNode.definition();

            if (!definition.connectionRequired()) {
                continue;
            }

            AiAgentChannel channel = channelNode.channel();

            connectionRefs.add(
                new ConnectionRef(
                    channel.getId(), ConnectionRefOwnerKind.CHANNEL, channelNode.nodeName(),
                    definition.componentName(), true));

            String replyActionType = definition.replyActionType();

            if (replyActionType != null) {
                connectionRefs.add(
                    new ConnectionRef(
                        channel.getId(), ConnectionRefOwnerKind.CHANNEL, replyTaskName(channelNode.nodeName()),
                        componentNameOf(replyActionType), false));
            }
        }

        List<AiAgentElement> modelElements = elementsOfKind(elements, KIND_MODEL);

        if (!modelElements.isEmpty()) {
            connectionRefs.add(toElementConnectionRef(modelElements.getFirst()));
        }

        boolean restricted = buildRespondents(agent.getSettings()) != null;

        List<ApprovalDeliveryChannel> approvalDeliveryChannels = buildApprovalDeliveryChannels(
            channels, restricted, channelResolver);

        boolean approvalGateEnabled = singleElementOfKind(elements, KIND_APPROVAL_GATE) != null;

        for (ToolSequenceEntry entry : buildToolSequence(elementsOfKind(elements, KIND_TOOL), approvalGateEnabled)) {
            List<AiAgentElement> gatedGroup = entry.gatedGroup();

            if (gatedGroup != null) {
                for (AiAgentElement gatedTool : gatedGroup) {
                    connectionRefs.add(toElementConnectionRef(gatedTool));
                }

                addApprovalChannelConnectionRefs(approvalDeliveryChannels, APPROVAL_GATE_NODE_SUFFIX, connectionRefs);
            } else {
                connectionRefs.add(toElementConnectionRef(Objects.requireNonNull(entry.ungatedTool())));
            }
        }

        Map<String, ?> settings = agent.getSettings();

        if (AiAgentSettingsUtils.isConnectionBackedWebSearchEnabled(settings)) {
            WebSearchToolRef webSearchToolRef =
                WEB_SEARCH_TOOL_REFS.get(AiAgentSettingsUtils.getWebSearchProvider(settings));

            connectionRefs.add(
                new ConnectionRef(
                    agent.getId(), ConnectionRefOwnerKind.AGENT_SETTINGS, AI_AGENT_NODE_NAME,
                    webSearchToolRef.nodeName(), false));
        }

        if (singleElementOfKind(elements, AiAgentElement.KIND_APPROVAL_TOOL) != null) {
            addApprovalChannelConnectionRefs(approvalDeliveryChannels, APPROVAL_TOOL_NODE_SUFFIX, connectionRefs);
        }

        if (AiAgentSettingsUtils.isAskUserQuestionEnabled(settings)) {
            addApprovalChannelConnectionRefs(
                buildQuestionDeliveryChannels(channels, channelResolver), QUESTION_NODE_SUFFIX, connectionRefs);
        }

        for (ChannelNode channelNode : buildChannelNodes(channels, channelResolver)) {
            ResolvedAgentChannel definition = channelNode.definition();

            TypingDelivery typingDelivery = definition.typingDelivery();

            if (typingDelivery != null && typingDelivery.connectionRequired()) {
                AiAgentChannel channel = channelNode.channel();

                connectionRefs.add(
                    new ConnectionRef(
                        channel.getId(), ConnectionRefOwnerKind.CHANNEL, AI_AGENT_NODE_NAME,
                        typingIndicatorNodeName(channelNode.nodeName()), false));
            }
        }

        return connectionRefs;
    }

    private static ConnectionRef toElementConnectionRef(AiAgentElement element) {
        return new ConnectionRef(
            element.getId(), ConnectionRefOwnerKind.ELEMENT, AI_AGENT_NODE_NAME, getNodeName(element), false);
    }

    private static void addApprovalChannelConnectionRefs(
        List<ApprovalDeliveryChannel> deliveryChannels, String nodeSuffix, List<ConnectionRef> connectionRefs) {

        for (ApprovalDeliveryChannel deliveryChannel : deliveryChannels) {
            if (deliveryChannel.connectionRequired()) {
                connectionRefs.add(
                    new ConnectionRef(
                        deliveryChannel.channelId(), ConnectionRefOwnerKind.CHANNEL, AI_AGENT_NODE_NAME,
                        deliveryChannel.nodeName(nodeSuffix), false));
            }
        }
    }

    private static List<ApprovalDeliveryChannel> buildApprovalDeliveryChannels(
        List<AiAgentChannel> channels, boolean restricted, ChannelResolver channelResolver) {

        Map<Long, ChannelNode> channelNodes = new HashMap<>();

        for (ChannelNode channelNode : buildChannelNodes(channels, channelResolver)) {
            channelNodes.put(channelNode.channel()
                .getId(), channelNode);
        }

        List<ApprovalDeliveryChannel> deliveryChannels = new ArrayList<>();

        for (AiAgentChannel channel : channels) {
            ChannelNode channelNode = channelNodes.get(channel.getId());
            ResolvedAgentChannel resolvedAgentChannel = channelNode.definition();

            ApprovalDelivery approvalDelivery = resolvedAgentChannel.approvalDelivery();

            if (approvalDelivery == null) {
                continue;
            }

            deliveryChannels.add(
                new ApprovalDeliveryChannel(
                    channel.getId(), channelNode.nodeName(), approvalDelivery.componentName(), 1,
                    approvalDelivery.elementName(),
                    approvalDelivery.connectionRequired(),
                    buildApprovalDestinationParameters(channelNode, approvalDelivery)));
        }

        if (!channels.isEmpty()) {
            AiAgentChannel firstChannel = channels.getFirst();
            boolean scheduled = channels.stream()
                .anyMatch(channel -> AiAgentChannelType.SCHEDULE.equals(channel.getChannelType()));

            deliveryChannels.add(
                new ApprovalDeliveryChannel(
                    firstChannel.getId(), APPROVAL_TASK_COMPONENT + "_1", APPROVAL_TASK_COMPONENT, 1,
                    APPROVAL_TASK_CHANNEL_ELEMENT_NAME, false,
                    scheduled || restricted ? Map.of() : Map.of(FALLBACK, true)));
        }

        return deliveryChannels;
    }

    private static List<ApprovalDeliveryChannel> buildQuestionDeliveryChannels(
        List<AiAgentChannel> channels, ChannelResolver channelResolver) {

        List<ApprovalDeliveryChannel> deliveryChannels = new ArrayList<>();

        for (ChannelNode channelNode : buildChannelNodes(channels, channelResolver)) {
            AiAgentChannel channel = channelNode.channel();

            ApprovalDeliveryChannel deliveryChannel = AiAgentChannelType.SCHEDULE.equals(channel.getChannelType())
                ? buildScheduleQuestionChannel(channelNode) : buildConversationQuestionChannel(channelNode);

            if (deliveryChannel != null) {
                deliveryChannels.add(deliveryChannel);
            }
        }

        return deliveryChannels;
    }

    private static @Nullable ApprovalDeliveryChannel buildScheduleQuestionChannel(ChannelNode channelNode) {
        AiAgentChannel channel = channelNode.channel();

        Map<String, ?> channelParameters = channel.getParameters();

        if (!(channelParameters.get(SCHEDULE_QUESTION_CHANNEL_PARAM) instanceof Map<?, ?>)) {
            return null;
        }

        Map<String, ?> questionChannel = MapUtils.getMap(
            channelParameters, SCHEDULE_QUESTION_CHANNEL_PARAM, Map.<String, Object>of());

        Map<String, Object> parameters = new LinkedHashMap<>(
            MapUtils.getMap(questionChannel, QUESTION_CHANNEL_PARAMETERS, Map.<String, Object>of()));

        parameters.put(QUESTION_TRIGGER_NAME_PARAM, channelNode.nodeName());

        return new ApprovalDeliveryChannel(
            channel.getId(), channelNode.nodeName(),
            MapUtils.getRequiredString(questionChannel, QUESTION_CHANNEL_COMPONENT_NAME),
            MapUtils.getInteger(questionChannel, QUESTION_CHANNEL_COMPONENT_VERSION, 1),
            MapUtils.getRequiredString(questionChannel, QUESTION_CHANNEL_CLUSTER_ELEMENT_NAME),
            channel.getConnectionId() != null, parameters);
    }

    private static @Nullable ApprovalDeliveryChannel buildConversationQuestionChannel(ChannelNode channelNode) {
        ResolvedAgentChannel definition = channelNode.definition();

        ApprovalDelivery approvalDelivery = definition.approvalDelivery();
        Binding binding = definition.binding();

        String personIdPath = binding.personIdPath();

        if (approvalDelivery == null || personIdPath == null) {
            return null;
        }

        Set<String> propertyNames = approvalDelivery.propertyNames();

        if (!propertyNames.contains(QUESTION_PERSON_ID)) {
            return null;
        }

        Map<String, Object> parameters = buildApprovalDestinationParameters(channelNode, approvalDelivery);

        parameters.put(QUESTION_TRIGGER_NAME_PARAM, channelNode.nodeName());

        String threadIdPath = binding.threadIdPath();

        if (threadIdPath != null && propertyNames.contains(QUESTION_THREAD_ID)) {
            parameters.put(QUESTION_THREAD_ID, nodeExpression(channelNode.nodeName(), threadIdPath));
        }

        String conversationIdPath = binding.conversationIdPath();

        if (conversationIdPath != null) {
            parameters.put(
                QUESTION_CONVERSATION_ID_PARAM, nodeExpression(channelNode.nodeName(), conversationIdPath));
        }

        parameters.put(QUESTION_PERSON_ID, nodeExpression(channelNode.nodeName(), personIdPath));

        AiAgentChannel channel = channelNode.channel();

        return new ApprovalDeliveryChannel(
            channel.getId(), channelNode.nodeName(), approvalDelivery.componentName(), 1,
            approvalDelivery.elementName(), approvalDelivery.connectionRequired(), parameters);
    }

    private static Map<String, Object> buildApprovalDestinationParameters(
        ChannelNode channelNode, ApprovalDelivery approvalDelivery) {

        Binding binding = channelNode.definition()
            .binding();

        Map<String, Object> parameters = new LinkedHashMap<>();

        String conversationIdPath = binding.conversationIdPath();
        String replyConversationIdProperty = binding.replyConversationIdProperty();

        if (conversationIdPath != null && replyConversationIdProperty != null) {
            parameters.put(replyConversationIdProperty, nodeExpression(channelNode.nodeName(), conversationIdPath));
        }

        String threadIdPath = binding.threadIdPath();
        String replyThreadIdProperty = binding.replyThreadIdProperty();
        Set<String> propertyNames = approvalDelivery.propertyNames();

        if (threadIdPath != null && replyThreadIdProperty != null && propertyNames.contains(replyThreadIdProperty)) {
            parameters.put(replyThreadIdProperty, nodeExpression(channelNode.nodeName(), threadIdPath));
        }

        if (propertyNames.contains(ANSWERED_THROUGH_TRIGGER)) {
            parameters.put(ANSWERED_THROUGH_TRIGGER, true);
        }

        Map<String, ?> channelParameters = channelNode.channel()
            .getParameters();
        Map<String, String> replyChannelParameters = binding.replyChannelParameters();

        for (Map.Entry<String, String> entry : replyChannelParameters.entrySet()) {

            Object value = channelParameters.get(entry.getKey());

            if (value != null) {
                parameters.put(entry.getValue(), value);
            }
        }

        return parameters;
    }

    private static String componentNameOf(String nodeType) {
        return nodeType.split("/")[0];
    }

    private static List<ChannelNode> buildChannelNodes(
        List<AiAgentChannel> channels, ChannelResolver channelResolver) {

        List<AiAgentChannel> chatChannels = channelsOfType(channels, AiAgentChannelType.CHAT);
        List<AiAgentChannel> workflowCallChannels = channelsOfType(channels, AiAgentChannelType.WORKFLOW_CALL);
        List<AiAgentChannel> remainingChannels = channels.stream()
            .filter(
                channel -> !AiAgentChannelType.CHAT.equals(channel.getChannelType())
                    && !AiAgentChannelType.WORKFLOW_CALL.equals(channel.getChannelType()))
            .sorted(Comparator.comparingInt(AiAgentChannel::getPosition))
            .toList();

        List<AiAgentChannel> orderedChannels = new ArrayList<>(chatChannels);

        orderedChannels.addAll(workflowCallChannels);
        orderedChannels.addAll(remainingChannels);

        List<ChannelNode> channelNodes = new ArrayList<>();

        for (AiAgentChannel channel : orderedChannels) {
            String nodeName = Objects.requireNonNull(channel.getNodeName(), "nodeName");

            channelNodes.add(
                new ChannelNode(channel, nodeName, resolveChannel(channelResolver, channel.getChannelType())));
        }

        return channelNodes;
    }

    private static ResolvedAgentChannel resolveChannel(
        ChannelResolver channelResolver, String channelType) {

        ResolvedAgentChannel resolvedAgentChannel = channelResolver.resolve(channelType);

        if (resolvedAgentChannel == null) {
            throw new IllegalArgumentException("Unknown agent channel type: " + channelType);
        }

        return resolvedAgentChannel;
    }

    private static List<AiAgentChannel> channelsOfType(List<AiAgentChannel> channels, String channelType) {
        return channels.stream()
            .filter(channel -> channelType.equals(channel.getChannelType()))
            .sorted(Comparator.comparingInt(AiAgentChannel::getPosition))
            .toList();
    }

    private static List<Map<String, Object>> buildTriggers(List<ChannelNode> channelNodes) {
        List<Map<String, Object>> triggers = new ArrayList<>();

        for (ChannelNode channelNode : channelNodes) {
            triggers.add(buildTrigger(channelNode));
        }

        return triggers;
    }

    private static Map<String, Object> buildTrigger(ChannelNode channelNode) {
        AiAgentChannel channel = channelNode.channel();
        ResolvedAgentChannel definition = channelNode.definition();

        Map<String, Object> trigger = new LinkedHashMap<>();

        trigger.put("name", channelNode.nodeName());
        trigger.put("type", definition.triggerType());
        trigger.put("parameters", buildTriggerParameters(channel, definition));

        if (definition.connectionRequired()) {
            trigger.put(WorkflowExtConstants.CONNECTIONS, buildConnections(definition.triggerType()));
        }

        return trigger;
    }

    private static Map<String, Object> buildTriggerParameters(
        AiAgentChannel channel, ResolvedAgentChannel definition) {

        Map<String, Object> parameters = new LinkedHashMap<>(definition.triggerPropertyDefaults());

        Set<String> triggerPropertyNames = definition.triggerPropertyNames();

        Map<String, ?> channelParameters = channel.getParameters();

        for (Map.Entry<String, ?> entry : channelParameters.entrySet()) {
            String name = entry.getKey();
            Object value = entry.getValue();

            boolean keepDefault = parameters.containsKey(name) && isUnset(value);

            if (triggerPropertyNames.contains(name) && !keepDefault) {
                parameters.put(name, value);
            }
        }

        parameters.putAll(definition.triggerParameters());

        return parameters;
    }

    private static boolean isUnset(@Nullable Object value) {
        return value == null || value instanceof String string && string.isBlank();
    }

    private static Map<String, Object> buildBranchIn(AiAgent agent, List<ChannelNode> channelNodes) {
        Map<String, Object> parameters = new LinkedHashMap<>();

        parameters.put("expression", "${" + JobInputConstants.TRIGGER_NAME_INPUT + "}");

        List<Map<String, Object>> cases = new ArrayList<>();

        for (ChannelNode channelNode : channelNodes) {
            Map<String, Object> envelopeSetTask = buildEnvelopeSetTask(agent, channelNode);

            Map<String, Object> oneCase = new LinkedHashMap<>();

            oneCase.put("key", channelNode.nodeName());
            oneCase.put("tasks", List.of(envelopeSetTask));

            cases.add(oneCase);
        }

        parameters.put("cases", cases);

        Map<String, Object> branchIn = new LinkedHashMap<>();

        branchIn.put("name", BRANCH_IN_NAME);
        branchIn.put("type", BRANCH_TYPE);
        branchIn.put("parameters", parameters);

        return branchIn;
    }

    private static Map<String, Object> buildEnvelopeSetTask(AiAgent agent, ChannelNode channelNode) {
        Map<String, Object> envelopeSetTask = new LinkedHashMap<>();

        envelopeSetTask.put("name", "envelope_" + channelNode.nodeName());
        envelopeSetTask.put("type", VAR_SET_TYPE);
        envelopeSetTask.put("parameters", Map.of("value", buildEnvelope(agent, channelNode)));

        return envelopeSetTask;
    }

    private static Map<String, Object> buildEnvelope(AiAgent agent, ChannelNode channelNode) {
        AiAgentChannel channel = channelNode.channel();
        String nodeName = channelNode.nodeName();

        Binding binding = channelNode.definition()
            .binding();

        Map<String, Object> envelope = new LinkedHashMap<>();

        if (AiAgentChannelType.SCHEDULE.equals(channel.getChannelType())) {
            String prompt = MapUtils.getRequiredString(channel.getParameters(), SCHEDULE_PROMPT_PARAMETER);

            envelope.put(FIELD_TEXT, Evaluator.toLiteral(prompt));
            envelope.put(FIELD_CONVERSATION_ID, scheduleConversationId(agent, nodeName));
        } else {
            String messagePath = Objects.requireNonNull(binding.messagePath(), "messagePath");
            String conversationIdPath = Objects.requireNonNull(binding.conversationIdPath(), "conversationIdPath");

            envelope.put(FIELD_TEXT, nodeExpression(nodeName, messagePath));
            envelope.put(FIELD_CONVERSATION_ID, nodeExpression(nodeName, conversationIdPath));
        }

        String attachmentsPath = binding.attachmentsPath();

        envelope.put(
            FIELD_ATTACHMENTS, attachmentsPath == null ? List.of() : nodeExpression(nodeName, attachmentsPath));
        envelope.put(FIELD_CHANNEL, channel.getChannelType());

        return envelope;
    }

    private static String nodeExpression(String nodeName, String path) {
        return "${" + nodeName + "." + path + "}";
    }

    private static String scheduleConversationId(AiAgent agent, String nodeName) {
        String seed = agent.getUuid() + "_" + nodeName;

        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8))
            .toString();
    }

    private static Map<String, Object> buildAiAgentNode(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, ChannelResolver channelResolver,
        ToolResolver toolResolver) {

        Map<String, Object> parameters = new LinkedHashMap<>();

        parameters.put("format", "SIMPLE");
        parameters.put("userPrompt", "${" + BRANCH_IN_NAME + "." + FIELD_TEXT + "}");

        String instructions = agent.getInstructions();

        if (instructions != null && !instructions.isBlank()) {
            parameters.put(SYSTEM_PROMPT_PARAMETER, Evaluator.toLiteral(instructions));
        }

        parameters.put(FIELD_ATTACHMENTS, "${" + BRANCH_IN_NAME + "." + FIELD_ATTACHMENTS + "}");

        Integer maxToolCalls = AiAgentSettingsUtils.getMaxToolCalls(agent.getSettings());

        if (maxToolCalls != null) {
            parameters.put(AiAgentConstants.MAX_TOOL_CALLS, maxToolCalls);
        }

        Map<String, Object> aiAgentNode = new LinkedHashMap<>();

        boolean streamResponse = AiAgentSettingsUtils.isStreamResponseEnabled(agent.getSettings());

        aiAgentNode.put("name", AI_AGENT_NODE_NAME);
        aiAgentNode.put("type", streamResponse ? AI_AGENT_STREAM_CHAT_TYPE : AI_AGENT_CHAT_TYPE);
        aiAgentNode.put("parameters", parameters);
        aiAgentNode.put(
            "clusterElements",
            buildClusterElements(
                agent, channels, elements, subAgentResolver, channelResolver, toolResolver));

        return aiAgentNode;
    }

    private static Map<String, Object> buildClusterElements(
        AiAgent agent, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, ChannelResolver channelResolver,
        ToolResolver toolResolver) {

        NodeNames nodeNames = new NodeNames(elements);
        Map<String, Object> clusterElements = new LinkedHashMap<>();

        List<AiAgentElement> modelElements = elementsOfKind(elements, KIND_MODEL);

        if (!modelElements.isEmpty()) {
            clusterElements.put(
                CLUSTER_KEY_MODEL,
                buildModelElement(
                    modelElements.get(0), AiAgentSettingsUtils.isNativeWebSearchEnabled(agent.getSettings()),
                    AiAgentSettingsUtils.isThinkingEnabled(agent.getSettings()),
                    AiAgentSettingsUtils.getReasoningEffort(agent.getSettings())));
        }

        List<Map<String, Object>> tools = buildTools(
            agent.getSettings(), channels, elements, subAgentResolver, nodeNames, channelResolver,
            toolResolver);

        if (!tools.isEmpty()) {
            clusterElements.put(CLUSTER_KEY_TOOLS, tools);
        }

        List<AiAgentElement> knowledgeBaseElements = elementsOfKind(elements, KIND_KNOWLEDGE_BASE);

        if (!knowledgeBaseElements.isEmpty()) {
            clusterElements.put(
                CLUSTER_KEY_RAG,
                knowledgeBaseElements.stream()
                    .map(knowledgeBaseElement -> buildRagElement(knowledgeBaseElement, nodeNames))
                    .toList());
        }

        List<AiAgentElement> chatMemoryElements = elementsOfKind(elements, KIND_CHAT_MEMORY);

        if (!chatMemoryElements.isEmpty()) {
            clusterElements.put(CLUSTER_KEY_CHAT_MEMORY, buildChatMemoryElement(agent, nodeNames));
        }

        List<Map<String, Object>> typingIndicators = buildTypingIndicators(
            buildChannelNodes(channels, channelResolver));

        if (!typingIndicators.isEmpty()) {
            clusterElements.put(CLUSTER_KEY_TYPING_INDICATORS, typingIndicators);
        }

        return clusterElements;
    }

    private static List<Map<String, Object>> buildTypingIndicators(List<ChannelNode> channelNodes) {
        List<Map<String, Object>> typingIndicators = new ArrayList<>();

        for (ChannelNode channelNode : channelNodes) {
            ResolvedAgentChannel definition = channelNode.definition();

            TypingDelivery typingDelivery = definition.typingDelivery();

            if (typingDelivery != null) {
                typingIndicators.add(buildTypingIndicatorElement(channelNode, typingDelivery));
            }
        }

        return typingIndicators;
    }

    private static Map<String, Object> buildTypingIndicatorElement(
        ChannelNode channelNode, TypingDelivery typingDelivery) {

        String nodeName = typingIndicatorNodeName(channelNode.nodeName());
        String type = "%s/v%d/%s".formatted(
            typingDelivery.componentName(), typingDelivery.componentVersion(), typingDelivery.elementName());

        Map<String, Object> typingIndicatorElement = new LinkedHashMap<>();

        typingIndicatorElement.put("name", nodeName);
        typingIndicatorElement.put("type", type);
        typingIndicatorElement.put("parameters", buildTypingIndicatorParameters(channelNode, typingDelivery));

        if (typingDelivery.connectionRequired()) {
            typingIndicatorElement.put(
                WorkflowExtConstants.CONNECTIONS, buildClusterElementConnections(type, nodeName));
        }

        return typingIndicatorElement;
    }

    private static Map<String, Object> buildTypingIndicatorParameters(
        ChannelNode channelNode, TypingDelivery typingDelivery) {

        ResolvedAgentChannel definition = channelNode.definition();

        Binding binding = definition.binding();

        Map<String, @Nullable String> paths = new LinkedHashMap<>();

        paths.put(FIELD_CONVERSATION_ID, binding.conversationIdPath());
        paths.put(FIELD_MESSAGE_ID, binding.messageIdPath());
        paths.put(FIELD_THREAD_ID, binding.threadIdPath());

        Map<String, Object> parameters = new LinkedHashMap<>();
        Set<String> propertyNames = typingDelivery.propertyNames();

        for (Map.Entry<String, @Nullable String> entry : paths.entrySet()) {
            String path = entry.getValue();

            if (path != null && propertyNames.contains(entry.getKey())) {
                parameters.put(entry.getKey(), nodeExpression(channelNode.nodeName(), path));
            }
        }

        AiAgentChannel channel = channelNode.channel();

        Map<String, ?> channelParameters = channel.getParameters();
        Map<String, String> replyChannelParameters = binding.replyChannelParameters();

        for (Map.Entry<String, String> entry : replyChannelParameters.entrySet()) {
            Object value = channelParameters.get(entry.getKey());

            if (value != null && propertyNames.contains(entry.getValue())) {
                parameters.put(entry.getValue(), value);
            }
        }

        return parameters;
    }

    private static String typingIndicatorNodeName(String channelNodeName) {
        return channelNodeName + "_" + TYPING_INDICATOR_NODE_SUFFIX;
    }

    private static List<AiAgentElement> elementsOfKind(List<AiAgentElement> elements, String kind) {
        return elements.stream()
            .filter(element -> kind.equals(element.getKind()))
            .sorted(Comparator.comparingInt(AiAgentElement::getPosition))
            .toList();
    }

    private static Map<String, Object> buildModelElement(
        AiAgentElement element, boolean nativeWebSearch, boolean thinking, ReasoningEffort reasoningEffort) {

        Map<String, ?> parameters = element.getParameters();

        String provider = MapUtils.getRequiredString(parameters, MODEL_PARAM_PROVIDER);
        String model = MapUtils.getRequiredString(parameters, MODEL_PARAM_MODEL);
        String type = "%s/v1/%s".formatted(provider, MODEL_ELEMENT_NAME);

        Map<String, Object> modelParameters = new LinkedHashMap<>(
            MapUtils.getMap(parameters, MODEL_PARAM_PARAMETERS, Map.of()));

        if (nativeWebSearch) {
            modelParameters.put(MODEL_PARAM_WEB_SEARCH, true);
        }

        if (thinking) {
            modelParameters.put(MODEL_PARAM_THINKING, true);
            modelParameters.put(MODEL_PARAM_REASONING_EFFORT, reasoningEffort.toParameterValue());
        }

        modelParameters.put(MODEL_PARAM_MODEL, model);

        String nodeName = getNodeName(element);

        Map<String, Object> modelElement = new LinkedHashMap<>();

        modelElement.put("name", nodeName);
        modelElement.put("type", type);
        modelElement.put("parameters", modelParameters);
        modelElement.put(WorkflowExtConstants.CONNECTIONS, buildClusterElementConnections(type, nodeName));

        return modelElement;
    }

    private static List<Map<String, Object>> buildTools(
        Map<String, ?> settings, List<AiAgentChannel> channels, List<AiAgentElement> elements,
        SubAgentResolver subAgentResolver, NodeNames nodeNames,
        ChannelResolver channelResolver, ToolResolver toolResolver) {

        List<Map<String, Object>> tools = new ArrayList<>();

        Object respondents = buildRespondents(settings);
        List<ApprovalDeliveryChannel> approvalDeliveryChannels = buildApprovalDeliveryChannels(
            channels, respondents != null, channelResolver);
        AiAgentElement approvalGateElement = singleElementOfKind(elements, KIND_APPROVAL_GATE);

        for (ToolSequenceEntry entry : buildToolSequence(
            elementsOfKind(elements, KIND_TOOL), approvalGateElement != null)) {
            List<AiAgentElement> gatedGroup = entry.gatedGroup();

            if (gatedGroup != null) {
                tools.add(
                    buildApprovalGateElement(
                        gatedGroup, approvalDeliveryChannels, approvalGateElement, respondents, nodeNames,
                        toolResolver));
            } else {
                tools.add(buildToolElement(Objects.requireNonNull(entry.ungatedTool()), toolResolver));
            }
        }

        List<AiAgentElement> skillElements = elementsOfKind(elements, KIND_SKILL);

        if (!skillElements.isEmpty()) {
            tools.add(buildSkillsElement(skillElements, nodeNames));
        }

        for (AiAgentElement element : elementsOfKind(elements, AiAgentElement.KIND_SUB_AGENT)) {
            tools.add(buildSubAgentElement(element, nodeNames, subAgentResolver));
        }

        if (AiAgentSettingsUtils.isAskUserQuestionEnabled(settings)) {
            tools.add(
                buildAskUserQuestionToolElement(buildQuestionDeliveryChannels(channels, channelResolver), nodeNames));
        }

        if (AiAgentSettingsUtils.isAutoMemoryEnabled(settings)) {
            tools.add(buildBuiltInToolElement(AUTO_MEMORY_TOOL_ELEMENT_NAME, nodeNames));
        }

        if (AiAgentSettingsUtils.isSkillManagementEnabled(settings)) {
            for (String actionName : SKILL_MANAGEMENT_ACTION_NAMES) {
                tools.add(buildBuiltInToolElement(actionName, nodeNames));
            }
        }

        if (AiAgentSettingsUtils.isConnectionBackedWebSearchEnabled(settings)) {
            tools.add(
                buildWebSearchToolElement(
                    WEB_SEARCH_TOOL_REFS.get(AiAgentSettingsUtils.getWebSearchProvider(settings)),
                    toolResolver));
        }

        if (singleElementOfKind(elements, AiAgentElement.KIND_APPROVAL_TOOL) != null) {
            tools.add(buildApprovalToolElement(approvalDeliveryChannels, respondents, nodeNames));
        }

        return tools;
    }

    private static Map<String, Object> buildBuiltInToolElement(String elementName, NodeNames nodeNames) {
        String type = "%s/v1/%s".formatted(AI_AGENT_UTILS_COMPONENT, elementName);

        Map<String, Object> element = new LinkedHashMap<>();

        element.put("name", nodeNames.next(AI_AGENT_UTILS_COMPONENT));
        element.put("type", type);
        element.put("parameters", Map.of());

        return element;
    }

    private static Map<String, Object> buildAskUserQuestionToolElement(
        List<ApprovalDeliveryChannel> questionDeliveryChannels, NodeNames nodeNames) {

        Map<String, Object> askUserQuestionTool = buildBuiltInToolElement(
            ASK_USER_QUESTION_TOOL_ELEMENT_NAME, nodeNames);

        List<Map<String, Object>> channelEntries = buildApprovalChannelEntries(
            questionDeliveryChannels, QUESTION_NODE_SUFFIX);

        if (!channelEntries.isEmpty()) {
            askUserQuestionTool.put("clusterElements", Map.of(CLUSTER_KEY_APPROVAL_CHANNELS, channelEntries));
        }

        return askUserQuestionTool;
    }

    private static Map<String, Object> buildWebSearchToolElement(
        WebSearchToolRef webSearchToolRef, ToolResolver toolResolver) {

        String type = webSearchToolRef.type();
        String nodeName = webSearchToolRef.nodeName();

        Map<String, Object> element = new LinkedHashMap<>();

        ResolvedTool resolvedTool = toolResolver.resolve(
            webSearchToolRef.componentName(), webSearchToolRef.componentVersion(), webSearchToolRef.elementName());

        element.put("name", nodeName);
        element.put("type", type);
        element.put(
            "parameters", AiAgentToolInputUtils.fillUnsetInputs(Map.of(), resolvedTool.properties(), null));

        if (resolvedTool.connection()) {
            element.put(WorkflowExtConstants.CONNECTIONS, buildClusterElementConnections(type, nodeName));
        }

        return element;
    }

    private static @Nullable Object buildRespondents(Map<String, ?> settings) {
        List<Respondent> respondents;

        try {
            respondents = AiAgentSettingsUtils.getRespondents(settings)
                .orElse(null);
        } catch (ConfigurationException configurationException) {
            return List.of();
        }

        if (respondents == null) {
            return null;
        }

        List<Respondent> literalRespondents = new ArrayList<>();

        for (Respondent respondent : respondents) {
            String name = respondent.name();

            literalRespondents.add(
                new Respondent(
                    respondent.place(), respondent.id(), name == null ? null : Evaluator.toLiteral(name)));
        }

        Map<String, Object> parameters = Respondents.toContinueParameters(literalRespondents, List.of());

        return parameters.get(Respondents.RESPONDENTS);
    }

    private static Map<String, Object> buildApprovalToolElement(
        List<ApprovalDeliveryChannel> approvalDeliveryChannels, @Nullable Object respondents, NodeNames nodeNames) {

        String type = "%s/v1/%s".formatted(APPROVAL_COMPONENT, APPROVAL_TOOL_ELEMENT_NAME);

        Map<String, Object> approvalTool = new LinkedHashMap<>();

        approvalTool.put("name", nodeNames.next(APPROVAL_COMPONENT));
        approvalTool.put("type", type);
        approvalTool.put(
            "parameters", respondents == null ? Map.of() : Map.of(Respondents.RESPONDENTS, respondents));

        List<Map<String, Object>> channelEntries = buildApprovalChannelEntries(
            approvalDeliveryChannels, APPROVAL_TOOL_NODE_SUFFIX);

        if (!channelEntries.isEmpty()) {
            approvalTool.put("clusterElements", Map.of(CLUSTER_KEY_APPROVAL_CHANNELS, channelEntries));
        }

        return approvalTool;
    }

    private static String getNodeName(AiAgentElement element) {
        return Objects.requireNonNull(element.getNodeName(), "nodeName");
    }

    private static Map<String, Object> buildToolElement(
        AiAgentElement element, ToolResolver toolResolver) {

        Map<String, ?> parameters = element.getParameters();

        String componentName = MapUtils.getRequiredString(parameters, TOOL_PARAM_COMPONENT_NAME);
        int componentVersion = MapUtils.getRequiredInteger(parameters, TOOL_PARAM_COMPONENT_VERSION);
        String actionName = MapUtils.getRequiredString(parameters, TOOL_PARAM_ACTION_NAME);
        String type = "%s/v%d/%s".formatted(componentName, componentVersion, actionName);

        ResolvedTool resolvedTool = toolResolver.resolve(componentName, componentVersion, actionName);

        Map<String, Object> toolParameters = AiAgentToolInputUtils.fillUnsetInputs(
            getToolParameters(element), resolvedTool.properties(),
            MapUtils.getList(parameters, TOOL_PARAM_MODEL_FILLED_INPUTS, String.class));

        String nodeName = getNodeName(element);

        Map<String, Object> toolElement = new LinkedHashMap<>();

        toolElement.put("name", nodeName);
        toolElement.put("type", type);
        toolElement.put("parameters", toolParameters);

        if (resolvedTool.connection()) {
            toolElement.put(WorkflowExtConstants.CONNECTIONS, buildClusterElementConnections(type, nodeName));
        }

        return toolElement;
    }

    private static boolean isRequiresApproval(AiAgentElement toolElement) {
        Object requiresApproval = toolElement.getParameters()
            .get(TOOL_PARAM_REQUIRES_APPROVAL);

        return Boolean.TRUE.equals(requiresApproval);
    }

    private static boolean isMcpPermissionsElement(AiAgentElement toolElement) {
        Map<String, ?> parameters = toolElement.getParameters();

        return McpToolPermissions.isMcpClientElement(
            MapUtils.getString(parameters, TOOL_PARAM_COMPONENT_NAME),
            MapUtils.getString(parameters, TOOL_PARAM_ACTION_NAME)) &&
            McpToolPermissions.isPermissionsMode(MapUtils.getMap(parameters, TOOL_PARAM_PARAMETERS, Map.of()));
    }

    private static boolean isAskFirstMcpElement(AiAgentElement toolElement) {
        if (!isMcpPermissionsElement(toolElement)) {
            return false;
        }

        McpToolPermissions mcpToolPermissions = McpToolPermissions.of(getToolParameters(toolElement));

        return mcpToolPermissions.canAsk();
    }

    private static Map<String, ?> getToolParameters(AiAgentElement toolElement) {
        Map<String, ?> toolParameters = MapUtils.getMap(
            toolElement.getParameters(), TOOL_PARAM_PARAMETERS, Map.of());

        if (isMcpPermissionsElement(toolElement) && isRequiresApproval(toolElement)) {
            return McpToolPermissions.askInsteadOfAllow(toolParameters);
        }

        return toolParameters;
    }

    private static boolean isGated(AiAgentElement toolElement, boolean approvalGateEnabled) {
        if (isMcpPermissionsElement(toolElement)) {
            return isAskFirstMcpElement(toolElement);
        }

        return approvalGateEnabled && isRequiresApproval(toolElement);
    }

    private static List<ToolSequenceEntry> buildToolSequence(
        List<AiAgentElement> toolElements, boolean approvalGateEnabled) {

        List<ToolSequenceEntry> sequence = new ArrayList<>();
        List<AiAgentElement> gatedGroup = null;

        for (AiAgentElement toolElement : toolElements) {
            if (isGated(toolElement, approvalGateEnabled)) {
                if (gatedGroup == null) {
                    gatedGroup = new ArrayList<>();

                    sequence.add(new ToolSequenceEntry(null, gatedGroup));
                }

                gatedGroup.add(toolElement);
            } else {
                sequence.add(new ToolSequenceEntry(toolElement, null));
            }
        }

        return sequence;
    }

    private static @Nullable AiAgentElement singleElementOfKind(List<AiAgentElement> elements, String kind) {
        List<AiAgentElement> matches = elementsOfKind(elements, kind);

        return matches.isEmpty() ? null : matches.get(0);
    }

    private static Map<String, Object> buildApprovalGateElement(
        List<AiAgentElement> gatedTools, List<ApprovalDeliveryChannel> approvalDeliveryChannels,
        @Nullable AiAgentElement approvalGateElement, @Nullable Object respondents, NodeNames nodeNames,
        ToolResolver toolResolver) {

        String gateNodeName = nodeNames.next(AI_AGENT_UTILS_COMPONENT);

        Map<String, Object> gateParameters = new LinkedHashMap<>();

        gateParameters.put(APPROVAL_TOOL_GATE_NAME_PARAM, APPROVAL_TOOL_GATE_NAME_VALUE);

        if (approvalGateElement != null) {
            Map<String, ?> approvalGateParameters = approvalGateElement.getParameters();

            Object expiresIn = approvalGateParameters.get(APPROVAL_EXPIRES_IN_PARAM);

            if (expiresIn != null) {
                gateParameters.put(APPROVAL_EXPIRES_IN_PARAM, expiresIn);
            }

            Object expiresInUnit = approvalGateParameters.get(APPROVAL_EXPIRES_IN_UNIT_PARAM);

            if (expiresInUnit != null) {
                gateParameters.put(APPROVAL_EXPIRES_IN_UNIT_PARAM, expiresInUnit);
            }
        }

        if (respondents != null) {
            gateParameters.put(Respondents.RESPONDENTS, respondents);
        }

        List<Map<String, Object>> gatedToolEntries = new ArrayList<>();

        for (AiAgentElement gatedTool : gatedTools) {
            gatedToolEntries.add(buildToolElement(gatedTool, toolResolver));
        }

        Map<String, Object> gateClusterElements = new LinkedHashMap<>();

        gateClusterElements.put(CLUSTER_KEY_TOOLS, gatedToolEntries);

        List<Map<String, Object>> channelEntries = buildApprovalChannelEntries(
            approvalDeliveryChannels, APPROVAL_GATE_NODE_SUFFIX);

        if (channelEntries.isEmpty() && gatedTools.stream()
            .anyMatch(AiAgentWorkflowUtils::isAskFirstMcpElement)) {

            channelEntries = buildDefaultApprovalChannelEntries();
        }

        if (!channelEntries.isEmpty()) {
            gateClusterElements.put(CLUSTER_KEY_APPROVAL_CHANNELS, channelEntries);
        }

        Map<String, Object> approvalGateTool = new LinkedHashMap<>();

        approvalGateTool.put("name", gateNodeName);
        approvalGateTool.put("type", "%s/v1/%s".formatted(AI_AGENT_UTILS_COMPONENT, APPROVAL_TOOL_GATE_ELEMENT_NAME));
        approvalGateTool.put("parameters", gateParameters);
        approvalGateTool.put("clusterElements", gateClusterElements);

        return approvalGateTool;
    }

    private static List<Map<String, Object>> buildApprovalChannelEntries(
        List<ApprovalDeliveryChannel> deliveryChannels, String nodeSuffix) {

        List<Map<String, Object>> channelEntries = new ArrayList<>();

        for (ApprovalDeliveryChannel deliveryChannel : deliveryChannels) {
            channelEntries.add(buildApprovalChannelElement(deliveryChannel, nodeSuffix));
        }

        return channelEntries;
    }

    private static List<Map<String, Object>> buildDefaultApprovalChannelEntries() {
        return List.of(
            buildApprovalChannelElement(CHAT_COMPONENT, CHAT_COMPONENT, Map.of()),
            buildApprovalChannelElement(
                APPROVAL_TASK_COMPONENT, APPROVAL_TASK_CHANNEL_ELEMENT_NAME, Map.of(FALLBACK, true)));
    }

    private static Map<String, Object> buildApprovalChannelElement(
        String componentName, String elementName, Map<String, Object> parameters) {

        Map<String, Object> channelElement = new LinkedHashMap<>();

        channelElement.put("name", "%s_1_%s".formatted(componentName, APPROVAL_GATE_NODE_SUFFIX));
        channelElement.put("type", "%s/v1/%s".formatted(componentName, elementName));
        channelElement.put("parameters", parameters);

        return channelElement;
    }

    private static Map<String, Object> buildApprovalChannelElement(
        ApprovalDeliveryChannel deliveryChannel, String nodeSuffix) {

        String componentName = deliveryChannel.componentName();
        String type = "%s/v%d/%s".formatted(
            componentName, deliveryChannel.componentVersion(), deliveryChannel.elementName());

        Map<String, ?> channelParameters = deliveryChannel.parameters();

        String nodeName = deliveryChannel.nodeName(nodeSuffix);

        Map<String, Object> channelElement = new LinkedHashMap<>();

        channelElement.put("name", nodeName);
        channelElement.put("type", type);
        channelElement.put("parameters", channelParameters);

        if (deliveryChannel.connectionRequired()) {
            channelElement.put(WorkflowExtConstants.CONNECTIONS, buildClusterElementConnections(type, nodeName));
        }

        return channelElement;
    }

    private static Map<String, Object> buildSkillsElement(
        List<AiAgentElement> skillElements, NodeNames nodeNames) {

        List<Long> skills = new ArrayList<>();
        List<Map<String, Object>> skillVersions = new ArrayList<>();

        for (AiAgentElement element : skillElements) {
            Long skillId = Objects.requireNonNull(element.getReferenceId(), "SKILL element referenceId");

            skills.add(skillId);

            Integer version = MapUtils.getInteger(element.getParameters(), SKILL_VERSION_PARAMETER);

            if (version != null) {
                skillVersions.add(Map.of(SKILL_ID_PARAM, skillId, SKILL_VERSION_PARAMETER, version));
            }
        }

        Map<String, Object> parameters = new LinkedHashMap<>();

        parameters.put(SKILLS_PARAM, skills);

        if (!skillVersions.isEmpty()) {
            parameters.put(SKILL_VERSIONS_PARAM, skillVersions);
        }

        String type = "%s/v1/%s".formatted(AI_AGENT_UTILS_COMPONENT, SKILLS_TOOL_ELEMENT_NAME);

        Map<String, Object> skillsElement = new LinkedHashMap<>();

        skillsElement.put("name", nodeNames.next(AI_AGENT_UTILS_COMPONENT));
        skillsElement.put("type", type);
        skillsElement.put("parameters", parameters);

        return skillsElement;
    }

    private static Map<String, Object> buildSubAgentElement(
        AiAgentElement element, NodeNames nodeNames, SubAgentResolver subAgentResolver) {

        Long referenceId = Objects.requireNonNull(element.getReferenceId(), "SUB_AGENT element referenceId");
        SubAgentRef subAgentRef = subAgentResolver.resolve(referenceId);
        String description = subAgentRef.description();

        Map<String, Object> parameters = new LinkedHashMap<>();

        String toolName = slugify(subAgentRef.name());

        parameters.put(TOOL_NAME_PARAM, toolName);
        parameters.put(TOOL_DESCRIPTION_PARAM, description == null ? null : Evaluator.toLiteral(description));
        parameters.put(
            AGENT_UUID_PARAM, subAgentRef.agentUuid()
                .toString());
        parameters.put(MESSAGE_PARAM, MESSAGE_FROM_AI_EXPRESSION);

        parameters.put(
            CALL_AI_AGENT_CONVERSATION_ID_PARAM,
            "${" + BRANCH_IN_NAME + "." + FIELD_CONVERSATION_ID + "}:" + toolName);

        String type = "%s/v1/%s".formatted(WORKFLOW_COMPONENT, CALL_AI_AGENT_ELEMENT_NAME);

        Map<String, Object> subAgentElement = new LinkedHashMap<>();

        subAgentElement.put("name", nodeNames.next(WORKFLOW_COMPONENT));
        subAgentElement.put("type", type);
        subAgentElement.put("parameters", parameters);

        return subAgentElement;
    }

    private static String slugify(String name) {
        return name.replaceAll("[^A-Za-z0-9_]", "_")
            .replaceAll("_+", "_")
            .replaceAll("^_|_$", "");
    }

    private static Map<String, Object> buildRagElement(AiAgentElement element, NodeNames nodeNames) {
        Map<String, ?> parameters = element.getParameters();
        Map<String, Object> ragParameters = new LinkedHashMap<>();

        Integer topK = MapUtils.getInteger(parameters, RAG_PARAM_TOP_K);

        if (topK != null) {
            ragParameters.put(RAG_PARAM_TOP_K, topK);
        }

        Double similarityThreshold = MapUtils.getDouble(parameters, RAG_PARAM_SIMILARITY_THRESHOLD);

        if (similarityThreshold != null) {
            ragParameters.put(RAG_PARAM_SIMILARITY_THRESHOLD, similarityThreshold);
        }

        String type = "%s/v1/%s".formatted(QUESTION_ANSWER_RAG_COMPONENT, RAG_ELEMENT_NAME);

        Map<String, Object> ragElement = new LinkedHashMap<>();

        ragElement.put("name", nodeNames.next(QUESTION_ANSWER_RAG_COMPONENT));
        ragElement.put("type", type);
        ragElement.put("parameters", ragParameters);
        ragElement.put(
            "clusterElements", Map.of(CLUSTER_KEY_VECTOR_STORE, buildVectorStoreElement(element, nodeNames)));

        return ragElement;
    }

    private static Map<String, Object> buildVectorStoreElement(
        AiAgentElement knowledgeBaseElement, NodeNames nodeNames) {

        Long knowledgeBaseId = Objects.requireNonNull(
            knowledgeBaseElement.getReferenceId(), "KNOWLEDGE_BASE element referenceId");

        String type = "%s/v1/%s".formatted(KNOWLEDGE_BASE_COMPONENT, CLUSTER_KEY_VECTOR_STORE);

        Map<String, Object> vectorStoreElement = new LinkedHashMap<>();

        vectorStoreElement.put("name", nodeNames.next(KNOWLEDGE_BASE_COMPONENT));
        vectorStoreElement.put("type", type);
        vectorStoreElement.put("parameters", Map.of(KNOWLEDGE_BASE_ID_PARAM, knowledgeBaseId));

        return vectorStoreElement;
    }

    private static Map<String, Object> buildChatMemoryElement(AiAgent agent, NodeNames nodeNames) {
        String type = "%s/v%d/%s".formatted(
            CHAT_MEMORY_COMPONENT, CHAT_MEMORY_COMPONENT_VERSION, CHAT_MEMORY_COMPONENT);

        Map<String, Object> chatMemoryParameters = new LinkedHashMap<>();

        chatMemoryParameters.put(CONVERSATION_ID_PARAM, CHAT_MEMORY_CONVERSATION_ID_EXPRESSION);
        chatMemoryParameters.put(ChatMemoryFunction.CONVERSATION_SCOPE, String.valueOf(agent.getUuid()));
        chatMemoryParameters.put(CHAT_MEMORY_COMPACTION_STRATEGY_PARAM, CHAT_MEMORY_COMPACTION_STRATEGY_TURN_WINDOW);
        chatMemoryParameters.put(CHAT_MEMORY_MAX_TURNS_PARAM, CHAT_MEMORY_MAX_TURNS);

        Map<String, Object> chatMemoryElement = new LinkedHashMap<>();

        chatMemoryElement.put("name", nodeNames.next(CHAT_MEMORY_COMPONENT));
        chatMemoryElement.put("type", type);
        chatMemoryElement.put("parameters", chatMemoryParameters);

        return chatMemoryElement;
    }

    private static Map<String, Object> buildBranchOut(List<ChannelNode> channelNodes) {
        Map<String, Object> parameters = new LinkedHashMap<>();

        parameters.put("expression", "${" + JobInputConstants.TRIGGER_NAME_INPUT + "}");
        parameters.put("cases", buildBranchOutCases(channelNodes));

        Map<String, Object> branchOut = new LinkedHashMap<>();

        branchOut.put("name", BRANCH_OUT_NAME);
        branchOut.put("type", BRANCH_TYPE);
        branchOut.put("parameters", parameters);

        return branchOut;
    }

    private static List<Map<String, Object>> buildBranchOutCases(List<ChannelNode> channelNodes) {
        List<Map<String, Object>> cases = new ArrayList<>();

        for (ChannelNode channelNode : channelNodes) {
            cases.add(buildBranchOutCase(channelNode));
        }

        return cases;
    }

    private static Map<String, Object> buildBranchOutCase(ChannelNode channelNode) {
        ResolvedAgentChannel definition = channelNode.definition();

        Map<String, Object> oneCase = new LinkedHashMap<>();

        oneCase.put("key", channelNode.nodeName());

        oneCase.put(
            "tasks", definition.replyActionType() == null ? List.of() : List.of(buildReplyTask(channelNode)));

        return oneCase;
    }

    private static Map<String, Object> buildReplyTask(ChannelNode channelNode) {
        ResolvedAgentChannel definition = channelNode.definition();

        Binding binding = definition.binding();

        Map<String, Object> parameters = new LinkedHashMap<>();

        putReplyParameter(
            parameters, Objects.requireNonNull(binding.replyMessageProperty(), "replyMessageProperty"),
            AGENT_OUTPUT_EXPRESSION);

        String replyConversationIdProperty = binding.replyConversationIdProperty();

        if (replyConversationIdProperty != null) {
            putReplyParameter(
                parameters, replyConversationIdProperty,
                "${" + BRANCH_IN_NAME + "." + FIELD_CONVERSATION_ID + "}");
        }

        String threadIdPath = binding.threadIdPath();
        String replyThreadIdProperty = binding.replyThreadIdProperty();

        if (threadIdPath != null && replyThreadIdProperty != null) {
            putReplyParameter(parameters, replyThreadIdProperty, nodeExpression(channelNode.nodeName(), threadIdPath));
        }

        AiAgentChannel channel = channelNode.channel();
        Map<String, ?> channelParameters = channel.getParameters();
        Map<String, String> replyChannelParameters = binding.replyChannelParameters();

        for (Map.Entry<String, String> entry : replyChannelParameters.entrySet()) {
            Object value = channelParameters.get(entry.getKey());

            if (value != null) {
                putReplyParameter(parameters, entry.getValue(), value);
            }
        }

        Map<String, Object> replyFixedParameters = binding.replyFixedParameters();

        for (Map.Entry<String, Object> entry : replyFixedParameters.entrySet()) {

            putReplyParameter(parameters, entry.getKey(), entry.getValue());
        }

        String replyActionType = Objects.requireNonNull(definition.replyActionType(), "replyActionType");

        Map<String, Object> replyTask = new LinkedHashMap<>();

        replyTask.put("name", replyTaskName(channelNode.nodeName()));
        replyTask.put("type", replyActionType);
        replyTask.put("parameters", parameters);

        if (definition.connectionRequired()) {
            replyTask.put(WorkflowExtConstants.CONNECTIONS, buildConnections(replyActionType));
        }

        return replyTask;
    }

    @SuppressWarnings("unchecked")
    private static void putReplyParameter(Map<String, Object> parameters, String propertyName, Object value) {
        int index = propertyName.indexOf('.');

        if (index < 0) {
            parameters.put(propertyName, value);

            return;
        }

        Map<String, Object> nestedParameters = (Map<String, Object>) parameters.computeIfAbsent(
            propertyName.substring(0, index), key -> new LinkedHashMap<String, Object>());

        putReplyParameter(nestedParameters, propertyName.substring(index + 1), value);
    }

    private static Map<String, Object> buildConnections(String nodeType) {
        return buildConnections(nodeType, componentNameOf(nodeType));
    }

    private static Map<String, Object> buildClusterElementConnections(String nodeType, String elementNodeName) {
        return buildConnections(nodeType, elementNodeName);
    }

    private static Map<String, Object> buildConnections(String nodeType, String connectionKey) {
        String[] segments = nodeType.split("/");
        String componentName = componentNameOf(nodeType);
        int componentVersion = Integer.parseInt(segments[1].substring(1));

        Map<String, Object> connection = new LinkedHashMap<>();

        connection.put(WorkflowExtConstants.COMPONENT_NAME, componentName);
        connection.put(WorkflowExtConstants.COMPONENT_VERSION, componentVersion);

        return Map.of(connectionKey, connection);
    }

    private static String replyTaskName(String channelNodeName) {
        return "reply_" + channelNodeName;
    }

    private record ApprovalDeliveryChannel(
        long channelId, String channelNodeName, String componentName, int componentVersion, String elementName,
        boolean connectionRequired, Map<String, Object> parameters) {

        private String nodeName(String nodeSuffix) {
            return channelNodeName + "_" + nodeSuffix;
        }
    }

    private record WebSearchToolRef(String componentName, int componentVersion, String elementName) {

        private String nodeName() {
            return componentName + "_" + elementName;
        }

        private String type() {
            return "%s/v%d/%s".formatted(componentName, componentVersion, elementName);
        }
    }

    private record ToolSequenceEntry(@Nullable AiAgentElement ungatedTool, @Nullable List<AiAgentElement> gatedGroup) {
    }

    private record ChannelNode(AiAgentChannel channel, String nodeName, ResolvedAgentChannel definition) {
    }

    private static final class NodeNames {

        private final Set<String> nodeNames = new HashSet<>();

        private NodeNames(List<AiAgentElement> elements) {
            for (AiAgentElement element : elements) {
                String nodeName = element.getNodeName();

                if (nodeName != null) {
                    nodeNames.add(nodeName);
                }
            }
        }

        private String next(String componentName) {
            int number = 1;

            while (!nodeNames.add(componentName + "_" + number)) {
                number++;
            }

            return componentName + "_" + number;
        }
    }
}
