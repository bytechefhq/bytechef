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

package com.bytechef.automation.ai.agent.test;

import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.ApprovalDelivery;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.Binding;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ChannelResolver;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
public final class TestAgentChannels {

    public static final String WORKFLOW_CALL_INPUT_SCHEMA =
        "{\"type\":\"object\",\"properties\":{\"conversationId\":{\"type\":\"string\"},"
            + "\"message\":{\"type\":\"string\"},"
            + "\"attachments\":{\"type\":\"array\",\"items\":{\"type\":\"object\"}}},"
            + "\"required\":[\"conversationId\",\"message\"]}";

    public static final String WORKFLOW_CALL_OUTPUT_SCHEMA =
        "{\"type\":\"object\",\"properties\":{\"message\":{\"type\":\"string\"}},\"required\":[\"message\"]}";

    public static final String DISCORD = "discord";
    public static final String SLACK = "slack";
    public static final String TELEGRAM = "telegram";
    public static final String WHATSAPP = "whatsapp";
    public static final String ROCKETCHAT = "rocketchat";
    public static final String TWILIO = "twilio";
    public static final String INFOBIP = "infobip";

    private static final Map<String, ResolvedAgentChannel> RESOLVED_AGENT_CHANNELS = buildResolvedAgentChannels();

    private TestAgentChannels() {
    }

    public static ChannelResolver resolver() {
        return RESOLVED_AGENT_CHANNELS::get;
    }

    public static ResolvedAgentChannel get(String channelName) {
        ResolvedAgentChannel resolvedAgentChannel = RESOLVED_AGENT_CHANNELS.get(channelName);

        if (resolvedAgentChannel == null) {
            throw new IllegalArgumentException("No test channel " + channelName);
        }

        return resolvedAgentChannel;
    }

    private static Map<String, ResolvedAgentChannel> buildResolvedAgentChannels() {
        Map<String, ResolvedAgentChannel> resolvedAgentChannels = new LinkedHashMap<>();

        resolvedAgentChannels.put(
            AiAgentChannelType.CHAT,
            new ResolvedAgentChannel(
                AiAgentChannelType.CHAT, "Chat", null, "path:assets/chat.svg", "chat/v1/newChatRequest",
                "chat/v1/responseToRequest", false, Map.of(), Map.of("mode", 1), Set.of("mode"), Set.of(),
                new Binding(
                    "conversationId", "message", "attachments", "message", null, "attachments", Map.of(), Map.of(),
                    null, null, null, null),
                new ApprovalDelivery("chat", "chat", false, Set.of()), null));

        resolvedAgentChannels.put(
            AiAgentChannelType.WORKFLOW_CALL,
            new ResolvedAgentChannel(
                AiAgentChannelType.WORKFLOW_CALL, "Workflow Call", null, "path:assets/workflow.svg",
                "workflow/v1/newWorkflowCall", "workflow/v1/responseToWorkflowCall", false,
                Map.of("inputSchema", WORKFLOW_CALL_INPUT_SCHEMA), Map.of(), Set.of("inputSchema"), Set.of("response"),
                new Binding(
                    "conversationId", "message", "attachments", "response.message", null, null, Map.of(),
                    Map.of("outputSchema", WORKFLOW_CALL_OUTPUT_SCHEMA), null, null, null, null),
                null, null));

        resolvedAgentChannels.put(
            AiAgentChannelType.SCHEDULE,
            new ResolvedAgentChannel(
                AiAgentChannelType.SCHEDULE, "Schedule", null, "path:assets/schedule.svg", "schedule/v1/cron", null,
                false, Map.of(), Map.of("timezone", "UTC"), Set.of("expression", "timezone"), Set.of(),
                new Binding(null, null, null, null, null, null, Map.of(), Map.of(), null, null, null, null), null,
                null));

        resolvedAgentChannels.put(
            DISCORD,
            new ResolvedAgentChannel(
                DISCORD, "Discord", null, "path:assets/discord.svg", "discord/v1/newAgentMessage",
                "discord/v1/sendAgentReply", true, Map.of(), Map.of("allowDirectMessages", true),
                Set.of("guildId", "allowDirectMessages"), Set.of("channelId", "text"),
                new Binding("conversationId", "message", "attachments", "text", "channelId", null, Map.of(), Map.of(),
                    null, null, null, "personId"),
                new ApprovalDelivery(
                    DISCORD, DISCORD, true,
                    Set.of("guildId", "channelId", "questionPersonId", "answeredThroughTrigger")),
                null));

        resolvedAgentChannels.put(
            SLACK,
            new ResolvedAgentChannel(
                SLACK, "Slack", null, "path:assets/slack.svg", "slack/v1/newMessage",
                "slack/v1/sendChannelMessage", true, Map.of(), Map.of(), Set.of(), Set.of("channel", "text"),
                new Binding("conversationId", "message", "attachments", "text", "channel", null, Map.of(), Map.of(),
                    null, "threadId", null, "userId"),
                new ApprovalDelivery(
                    SLACK, SLACK, true, Set.of("channel", "respondentSearch", "questionThreadId", "questionPersonId")),
                null));

        resolvedAgentChannels.put(
            TELEGRAM,
            new ResolvedAgentChannel(
                TELEGRAM, "Telegram", null, "path:assets/telegram.svg", "telegram/v1/newMessage",
                "telegram/v1/sendMessage", true, Map.of(), Map.of(), Set.of(), Set.of("chat_id", "text"),
                new Binding(
                    "message.chat.id", "message.text", null, "text", "chat_id", null, Map.of(), Map.of(), null, null,
                    null, "message.from.id"),
                new ApprovalDelivery(
                    TELEGRAM, TELEGRAM, true, Set.of("chat_id", "questionPersonId", "answeredThroughTrigger")),
                null));

        resolvedAgentChannels.put(
            WHATSAPP,
            new ResolvedAgentChannel(
                WHATSAPP, "WhatsApp", null, "path:assets/whatsapp.svg", "whatsApp/v1/messageReceived",
                "whatsApp/v1/sendMessage", true, Map.of(), Map.of(), Set.of("senderNumber"), Set.of("body", "to"),
                new Binding(
                    "entry.changes.value.messages.from", "entry.changes.value.messages.text.body", null, "body", "to",
                    null, Map.of(), Map.of(), null, null, null, null),
                new ApprovalDelivery("whatsApp", "whatsApp", true, Set.of("to")), null));

        resolvedAgentChannels.put(
            ROCKETCHAT,
            new ResolvedAgentChannel(
                ROCKETCHAT, "Rocket.Chat", null, "path:assets/rocketchat.svg", "rocketchat/v1/newMessage",
                "rocketchat/v1/sendChannelMessage", true, Map.of(), Map.of(), Set.of(), Set.of("roomId", "text"),
                new Binding("channel_id", "text", null, "text", "roomId", null, Map.of(), Map.of(), null, null, null,
                    null),
                new ApprovalDelivery(ROCKETCHAT, ROCKETCHAT, true, Set.of("roomId")), null));

        resolvedAgentChannels.put(
            TWILIO,
            new ResolvedAgentChannel(
                TWILIO, "Twilio", null, "path:assets/twilio.svg", "twilio/v1/newWhatsappMessage",
                "twilio/v1/sendWhatsAppMessage", true, Map.of(), Map.of(), Set.of("number"),
                Set.of("To", "From", "useTemplate", "ContentSid", "Body"),
                new Binding(
                    "From", "Body", null, "Body", "To", null, Map.of("number", "From"),
                    Map.of("useTemplate", false), null, null, null, null),
                new ApprovalDelivery(TWILIO, "whatsApp", true, Set.of("To", "From")), null));

        resolvedAgentChannels.put(
            INFOBIP,
            new ResolvedAgentChannel(
                INFOBIP, "Infobip", null, "path:assets/infobip.svg", "infobip/v1/newWhatsappMessage",
                "infobip/v1/sendWhatsappTextMessage", true, Map.of(), Map.of(), Set.of("number", "keyword"),
                Set.of("from", "to", "text"),
                new Binding("results.from", "results.message.text", null, "text", "to", null, Map.of("number", "from"),
                    Map.of(), null, null, null, null),
                new ApprovalDelivery(INFOBIP, "whatsApp", true, Set.of("to", "from")), null));

        return resolvedAgentChannels;
    }
}
