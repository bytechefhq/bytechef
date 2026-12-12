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

package com.bytechef.component.twilio.trigger;

import static com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.string;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.twilio.constant.TwilioConstants.ATTACHMENTS;
import static com.bytechef.component.twilio.constant.TwilioConstants.BODY;
import static com.bytechef.component.twilio.constant.TwilioConstants.DOWNLOAD_ATTACHMENTS;
import static com.bytechef.component.twilio.constant.TwilioConstants.FALLBACK_CONTENT_SID;
import static com.bytechef.component.twilio.constant.TwilioConstants.FROM;
import static com.bytechef.component.twilio.constant.TwilioConstants.MESSAGE_SID;
import static com.bytechef.component.twilio.constant.TwilioConstants.NUMBER;
import static com.bytechef.component.twilio.constant.TwilioConstants.TO;

import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.messaging.commons.AttachmentUtils;
import com.bytechef.messaging.commons.AttachmentUtils.Attachment;
import com.bytechef.messaging.commons.ReplyWindowUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * @author Monika Kušter
 */
public class TwilioNewWhatsappMessageTrigger {

    private static final int MAX_MEDIA = 10;
    private static final String MEDIA_HOST = "api.twilio.com";

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newWhatsappMessage")
        .title("New WhatsApp Message")
        .description("Triggers when a new WhatsApp message is received.")
        .type(TriggerType.STATIC_WEBHOOK)
        .properties(
            string(NUMBER)
                .label("Number")
                .description("The WhatsApp-enabled Twilio number this channel listens on.")
                .exampleValue("whatsapp:+15554449999")
                .required(false),
            bool(DOWNLOAD_ATTACHMENTS)
                .label("Download Attachments")
                .description(
                    "Download the files of a message and add them to the output as attachments. Messages without text and files are ignored then.")
                .defaultValue(false)
                .advancedOption(true),
            string(FALLBACK_CONTENT_SID)
                .label("Reply Template")
                .description(
                    "Used by an AI agent channel: the SID of the approved content template to reply with when the " +
                        "sender's last message is older than 24 hours. If the template has a variable, the variable " +
                        "is filled with the reply.")
                .required(false)
                .advancedOption(true))
        .output()
        .help("", "https://docs.bytechef.io/reference/components/twilio_v1#new-whatsapp-message")
        .agentRequest(
            agentRequest()
                .conversationId(FROM)
                .message(BODY)
                .messageId(MESSAGE_SID)
                .attachments(ATTACHMENTS))
        .webhookRequest(TwilioNewWhatsappMessageTrigger::webhookRequest);

    private TwilioNewWhatsappMessageTrigger() {
    }

    protected static Object webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters webhookEnableOutput, TriggerContext context) {

        Object rawContent = body.getContent();

        registerInboundMessage(rawContent, context);

        if (!inputParameters.getBoolean(DOWNLOAD_ATTACHMENTS, false)) {
            return rawContent;
        }

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        String text = getString(content, BODY);
        List<Attachment> mediaAttachments = getMediaAttachments(content);

        if (text.isBlank()) {
            if (mediaAttachments.isEmpty()) {
                return List.of();
            }

            Attachment mediaAttachment = mediaAttachments.getFirst();

            text = AttachmentUtils.getPlaceholder(getMediaType(mediaAttachment.mimeType()), null);
        }

        List<FileEntry> attachments = new ArrayList<>();

        for (Attachment mediaAttachment : mediaAttachments) {
            Optional<FileEntry> attachment = AttachmentUtils.download(
                mediaAttachment, MEDIA_HOST::equals, true, context);

            attachment.ifPresent(attachments::add);
        }

        Map<String, Object> request = new HashMap<>(content);

        request.put(ATTACHMENTS, attachments);
        request.put(BODY, text);

        return List.of(request);
    }

    private static void registerInboundMessage(@Nullable Object content, TriggerContext context) {
        if (!(content instanceof Map<?, ?> map)) {
            return;
        }

        String from = getString(map, FROM);

        if (from.isBlank()) {
            return;
        }

        ReplyWindowUtils.registerInboundMessage(
            ReplyWindowUtils.getConversationKey(getString(map, TO), from), context);
    }

    private static List<Attachment> getMediaAttachments(Map<String, Object> content) {
        List<Attachment> mediaAttachments = new ArrayList<>();

        for (int i = 0; i < MAX_MEDIA; i++) {
            String url = getString(content, "MediaUrl" + i);

            if (url.isBlank()) {
                break;
            }

            String mimeType = getString(content, "MediaContentType" + i);

            mediaAttachments.add(
                new Attachment(
                    url, AttachmentUtils.getFilename(null, getMediaType(mimeType), mimeType), mimeType));
        }

        return mediaAttachments;
    }

    private static String getMediaType(@Nullable String mimeType) {
        String type = StringUtils.substringBefore(mimeType, "/");

        return StringUtils.equalsAny(type, "audio", "image", "video") ? type : "document";
    }

    private static String getString(Map<?, ?> content, String name) {
        Object value = content.get(name);

        if (value instanceof List<?> list) {
            value = list.isEmpty() ? null : list.getFirst();
        }

        return value == null ? "" : value.toString();
    }
}
