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

package com.bytechef.component.telegram.trigger;

import static com.bytechef.component.definition.ComponentDsl.agentRequest;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.bool;
import static com.bytechef.component.definition.ComponentDsl.fileEntry;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.object;
import static com.bytechef.component.definition.ComponentDsl.outputSchema;
import static com.bytechef.component.definition.ComponentDsl.trigger;
import static com.bytechef.component.telegram.constant.TelegramConstants.ATTACHMENTS;
import static com.bytechef.component.telegram.constant.TelegramConstants.BOT_TOKEN;
import static com.bytechef.component.telegram.constant.TelegramConstants.CAPTION;
import static com.bytechef.component.telegram.constant.TelegramConstants.CHAT;
import static com.bytechef.component.telegram.constant.TelegramConstants.DOWNLOAD_ATTACHMENTS;
import static com.bytechef.component.telegram.constant.TelegramConstants.ID;
import static com.bytechef.component.telegram.constant.TelegramConstants.MESSAGE;
import static com.bytechef.component.telegram.constant.TelegramConstants.MESSAGE_OUTPUT_PROPERTIES;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT;
import static com.bytechef.component.telegram.constant.TelegramConstants.TEXT_MESSAGES_ONLY;

import com.bytechef.component.definition.ComponentDsl.ModifiableTriggerDefinition;
import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookDeliveryId;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.telegram.util.TelegramFileUtils;
import com.bytechef.component.telegram.util.TelegramFileUtils.TelegramFile;
import com.bytechef.messaging.commons.AttachmentUtils;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Monika Kušter
 */
public class TelegramNewMessageTrigger {

    private static final Logger log = LoggerFactory.getLogger(TelegramNewMessageTrigger.class);

    private static final String CALLBACK_QUERY = "callback_query";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String SECRET_TOKEN_HEADER = "X-Telegram-Bot-Api-Secret-Token";
    private static final String SECRET_TOKEN_LABEL = "bytechef-telegram-webhook";

    public static final ModifiableTriggerDefinition TRIGGER_DEFINITION = trigger("newMessage")
        .title("New Message")
        .description(
            "Trigger on new incoming message of any kind: text, photo, sticker, and so on. Incoming message has to " +
                "be in a group that your bot is member of.")
        .type(TriggerType.DYNAMIC_WEBHOOK)
        .properties(
            bool(TEXT_MESSAGES_ONLY)
                .label("Text Messages Only")
                .description(
                    "Ignore messages that carry neither text nor a caption, such as stickers. A message that has " +
                        "only a caption fires with the caption as its text. When attachments are downloaded, a " +
                        "message that has only a file fires, too.")
                .defaultValue(false)
                .advancedOption(true),
            bool(DOWNLOAD_ATTACHMENTS)
                .label("Download Attachments")
                .description(
                    "Download the files of a message and add them to the output as attachments. Files larger than 20 MB are skipped.")
                .defaultValue(false)
                .advancedOption(true))
        .output(
            outputSchema(
                object()
                    .properties(
                        integer("update_id"),
                        object(MESSAGE)
                            .properties(MESSAGE_OUTPUT_PROPERTIES),
                        array(ATTACHMENTS)
                            .description("Files of the message, when attachments are downloaded.")
                            .items(fileEntry()))))
        .agentRequest(
            agentRequest()
                .conversationId(MESSAGE + "." + CHAT + "." + ID)
                .message(MESSAGE + "." + TEXT)
                .attachments(ATTACHMENTS)
                .personId(MESSAGE + ".from." + ID))
        .webhookDeliveryId(WebhookDeliveryId.bodyProperty("update_id"))
        .webhookEnable(TelegramNewMessageTrigger::webhookEnable)
        .webhookDisable(TelegramNewMessageTrigger::webhookDisable)
        .webhookRequest(TelegramNewMessageTrigger::webhookRequest)
        .webhookValidateWithConnection(TelegramNewMessageTrigger::webhookValidate)
        .help("", "https://docs.bytechef.io/reference/components/telegram_v1#new-message");

    private TelegramNewMessageTrigger() {
    }

    protected static WebhookEnableOutput webhookEnable(
        Parameters inputParameters, Parameters connectionParameters, String webhookUrl,
        String workflowExecutionId, TriggerContext context) {

        context.http(http -> http.post("/setWebhook"))
            .body(
                Http.Body.of(
                    "url", webhookUrl, "allowed_updates", List.of(MESSAGE, CALLBACK_QUERY), "secret_token",
                    getSecretToken(connectionParameters.getRequiredString(BOT_TOKEN))))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute();

        return new WebhookEnableOutput(null, null);
    }

    protected static void webhookDisable(
        Parameters inputParameters, Parameters connectionParameters, Parameters outputParameters,
        String workflowExecutionId, TriggerContext context) {

        context.http(http -> http.delete("/deleteWebhook"))
            .execute();
    }

    protected static Object webhookRequest(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, Parameters output, TriggerContext context) {

        if (body.getContent() instanceof Map<?, ?> update && update.containsKey(CALLBACK_QUERY)) {
            return List.of();
        }

        boolean downloadAttachments = inputParameters.getBoolean(DOWNLOAD_ATTACHMENTS, false);
        boolean textMessagesOnly = inputParameters.getBoolean(TEXT_MESSAGES_ONLY, false);

        if (!downloadAttachments && !textMessagesOnly) {
            return body.getContent();
        }

        Map<String, Object> content = body.getContent(new TypeReference<>() {});

        if (!(content.get(MESSAGE) instanceof Map<?, ?> message)) {
            return textMessagesOnly ? List.of() : List.of(content);
        }

        List<TelegramFile> telegramFiles = downloadAttachments ? TelegramFileUtils.getFiles(message) : List.of();

        String text = getText(message, telegramFiles);

        if (text == null && textMessagesOnly) {
            return List.of();
        }

        Map<String, Object> request = new HashMap<>(content);

        if (text != null && !text.equals(message.get(TEXT))) {
            Map<String, Object> textMessage = new HashMap<>();

            message.forEach((key, value) -> textMessage.put(String.valueOf(key), value));

            textMessage.put(TEXT, text);

            request.put(MESSAGE, textMessage);
        }

        if (downloadAttachments) {
            request.put(ATTACHMENTS, getAttachments(telegramFiles, connectionParameters, context));
        }

        return List.of(request);
    }

    protected static WebhookValidateResponse webhookValidate(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        WebhookBody body, WebhookMethod method, TriggerContext context) {

        Optional<String> secretToken = headers.firstValue(SECRET_TOKEN_HEADER);

        if (secretToken.isEmpty()) {
            log.warn(
                "Rejected a Telegram webhook call without a secret token. Disable and enable the workflow once so " +
                    "Telegram learns the secret token");

            return WebhookValidateResponse.unauthorized();
        }

        String expectedSecretToken = getSecretToken(connectionParameters.getRequiredString(BOT_TOKEN));
        String actualSecretToken = secretToken.get();

        if (!MessageDigest.isEqual(
            expectedSecretToken.getBytes(StandardCharsets.UTF_8),
            actualSecretToken.getBytes(StandardCharsets.UTF_8))) {

            log.warn("Rejected a Telegram webhook call because its secret token does not match");

            return WebhookValidateResponse.unauthorized();
        }

        return WebhookValidateResponse.ok();
    }

    static String getSecretToken(String botToken) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(botToken.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(mac.doFinal(SECRET_TOKEN_LABEL.getBytes(StandardCharsets.UTF_8)));
        } catch (InvalidKeyException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Failed to derive the Telegram webhook secret token", exception);
        }
    }

    private static List<FileEntry> getAttachments(
        List<TelegramFile> telegramFiles, Parameters connectionParameters, TriggerContext context) {

        List<FileEntry> attachments = new ArrayList<>();

        for (TelegramFile telegramFile : telegramFiles) {
            Optional<FileEntry> attachment = TelegramFileUtils.download(telegramFile, connectionParameters, context);

            attachment.ifPresent(attachments::add);
        }

        return attachments;
    }

    private static @Nullable String getText(Map<?, ?> message, List<TelegramFile> telegramFiles) {
        if (message.get(TEXT) instanceof String text && !text.isBlank()) {
            return text;
        }

        if (message.get(CAPTION) instanceof String caption && !caption.isBlank()) {
            return caption;
        }

        if (telegramFiles.isEmpty()) {
            return null;
        }

        TelegramFile telegramFile = telegramFiles.getFirst();

        return AttachmentUtils.getPlaceholder(telegramFile.type(), telegramFile.name());
    }
}
