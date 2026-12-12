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

package com.bytechef.component.whatsapp.util;

import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.APP_SECRET;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.BUSINESS_ACCOUNT_ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.ID;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.MESSAGES;
import static com.bytechef.component.whatsapp.constant.WhatsAppConstants.PHONE_NUMBER_ID;

import com.bytechef.component.definition.Context.Http;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TriggerContext;
import com.bytechef.component.definition.TriggerDefinition.HttpHeaders;
import com.bytechef.component.definition.TriggerDefinition.HttpParameters;
import com.bytechef.component.definition.TriggerDefinition.WebhookBody;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookMethod;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.exception.ProviderException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class WhatsAppWebhookUtils {

    public static final String WEBHOOK_URL = "webhookUrl";

    private static final Logger log = LoggerFactory.getLogger(WhatsAppWebhookUtils.class);

    private static final Pattern CHALLENGE_PATTERN = Pattern.compile("[A-Za-z0-9_.-]{1,256}");
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final int MAX_WEBHOOK_URL_LENGTH = 200;
    private static final String SIGNATURE_HEADER = "X-Hub-Signature-256";
    private static final String SIGNATURE_PREFIX = "sha256=";
    private static final String TEST_WEBHOOK_URL_MARKER = "/test/environments/";
    private static final String WEBHOOK_CONFIGURATION = "webhook_configuration";

    private WhatsAppWebhookUtils() {
    }

    public static WebhookEnableOutput enableWebhook(
        Parameters connectionParameters, String webhookUrl, TriggerContext context) {

        if (webhookUrl.length() > MAX_WEBHOOK_URL_LENGTH) {
            throw new ProviderException(
                "WhatsApp accepts webhook URLs of up to %s characters, but this workflow's URL has %s: %s".formatted(
                    MAX_WEBHOOK_URL_LENGTH, webhookUrl.length(), webhookUrl));
        }

        String appSecret = connectionParameters.getString(APP_SECRET);

        if (StringUtils.isBlank(appSecret)) {
            throw new ProviderException(
                "Set the App secret on the WhatsApp connection. The trigger needs it to verify that incoming " +
                    "messages come from Meta.");
        }

        String phoneNumberId = connectionParameters.getRequiredString(PHONE_NUMBER_ID);

        subscribeApp(connectionParameters, context);

        String currentWebhookUrl = getCurrentWebhookUrl(phoneNumberId, context);

        if (currentWebhookUrl != null && !currentWebhookUrl.equals(webhookUrl) &&
            !isTestWebhookUrl(currentWebhookUrl)) {

            throw new ProviderException(
                ("This WhatsApp phone number already sends its messages to another address: %s. If a workflow or " +
                    "agent uses that address, disable it first. If nothing uses it anymore, clear it with the Graph " +
                    "API call POST /%s {\"webhook_configuration\": {\"override_callback_uri\": \"\"}}.").formatted(
                        currentWebhookUrl, phoneNumberId));
        }

        setWebhook(
            phoneNumberId,
            Map.of(
                "override_callback_uri", webhookUrl, "verify_token", getVerifyToken(phoneNumberId, appSecret)),
            context);

        return new WebhookEnableOutput(Map.of(PHONE_NUMBER_ID, phoneNumberId, WEBHOOK_URL, webhookUrl), null);
    }

    public static void disableWebhook(
        Parameters connectionParameters, @Nullable String enabledPhoneNumberId, @Nullable String webhookUrl,
        TriggerContext context) {

        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.warn("Skipping the WhatsApp webhook removal because the enabled webhook URL is unknown");

            return;
        }

        String phoneNumberId = StringUtils.defaultIfBlank(
            enabledPhoneNumberId, connectionParameters.getRequiredString(PHONE_NUMBER_ID));

        if (webhookUrl.equals(getCurrentWebhookUrl(phoneNumberId, context))) {
            setWebhook(phoneNumberId, Map.of("override_callback_uri", ""), context);
        }
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    public static WebhookValidateResponse validate(
        Parameters inputParameters, Parameters connectionParameters, HttpHeaders headers, HttpParameters parameters,
        @Nullable WebhookBody body, WebhookMethod method, TriggerContext context) {

        String appSecret = connectionParameters.getString(APP_SECRET);

        if (appSecret == null || appSecret.isBlank()) {
            log.warn("Rejected a WhatsApp webhook call because the connection has no App secret to verify it with");

            return WebhookValidateResponse.unauthorized();
        }

        if (method == WebhookMethod.GET) {
            return answerChallenge(
                parameters, getVerifyToken(connectionParameters.getRequiredString(PHONE_NUMBER_ID), appSecret));
        }

        Optional<String> signature = headers.firstValue(SIGNATURE_HEADER);

        if (signature.isEmpty()) {
            return WebhookValidateResponse.unauthorized();
        }

        String rawContent = body == null ? "" : Objects.requireNonNullElse(body.getRawContent(), "");

        String expectedSignature = SIGNATURE_PREFIX + calculateSignature(rawContent, appSecret);
        String actualSignature = signature.get();

        if (!MessageDigest.isEqual(
            expectedSignature.getBytes(StandardCharsets.UTF_8), actualSignature.getBytes(StandardCharsets.UTF_8))) {

            log.warn(
                "Rejected a WhatsApp webhook call because its signature does not match. Check that the connection's " +
                    "App secret belongs to the Meta app that sends the messages");

            return WebhookValidateResponse.unauthorized();
        }

        List<?> changeValues = getChangeValues(
            body == null ? null : body.getContent(), connectionParameters.getRequiredString(PHONE_NUMBER_ID));

        logFailedStatuses(changeValues);

        if (!containsMessages(changeValues)) {
            return WebhookValidateResponse.ignore();
        }

        return WebhookValidateResponse.ok();
    }

    public static List<?> getChangeValues(@Nullable Object content, String phoneNumberId) {
        List<Object> changeValues = new ArrayList<>();

        for (Object entry : getList(content, "entry")) {
            for (Object change : getList(entry, "changes")) {
                Object value = change instanceof Map<?, ?> changeMap ? changeMap.get("value") : null;

                if (value != null && isForPhoneNumber(value, phoneNumberId)) {
                    changeValues.add(value);
                }
            }
        }

        return changeValues;
    }

    public static List<?> getList(@Nullable Object object, String key) {
        if (object instanceof Map<?, ?> map && map.get(key) instanceof List<?> list) {
            return list;
        }

        return List.of();
    }

    private static boolean containsMessages(List<?> changeValues) {
        for (Object changeValue : changeValues) {
            List<?> messages = getList(changeValue, MESSAGES);

            if (!messages.isEmpty()) {
                return true;
            }
        }

        return false;
    }

    private static boolean isForPhoneNumber(Object value, String phoneNumberId) {
        if (value instanceof Map<?, ?> valueMap && valueMap.get("metadata") instanceof Map<?, ?> metadata) {
            Object messagePhoneNumberId = metadata.get("phone_number_id");

            return messagePhoneNumberId == null || phoneNumberId.equals(messagePhoneNumberId.toString());
        }

        return true;
    }

    private static void logFailedStatuses(List<?> changeValues) {
        for (Object changeValue : changeValues) {
            for (Object status : getList(changeValue, "statuses")) {
                if (status instanceof Map<?, ?> statusMap && "failed".equals(statusMap.get("status"))) {
                    log.warn(
                        "WhatsApp did not deliver the message {}: {}", statusMap.get(ID), statusMap.get("errors"));
                }
            }
        }
    }

    private static WebhookValidateResponse answerChallenge(HttpParameters parameters, String verifyToken) {
        Optional<String> mode = parameters.firstValue("hub.mode");
        Optional<String> challenge = parameters.firstValue("hub.challenge");

        if (challenge.isEmpty() || !mode.equals(Optional.of("subscribe"))) {
            return WebhookValidateResponse.badRequest();
        }

        String actualVerifyToken = parameters.firstValue("hub.verify_token")
            .orElse("");

        if (!MessageDigest.isEqual(
            verifyToken.getBytes(StandardCharsets.UTF_8), actualVerifyToken.getBytes(StandardCharsets.UTF_8))) {

            log.warn("Rejected a WhatsApp webhook verification because its verify token does not match");

            return WebhookValidateResponse.unauthorized();
        }

        Matcher matcher = CHALLENGE_PATTERN.matcher(challenge.get());

        if (!matcher.matches()) {
            return WebhookValidateResponse.badRequest();
        }

        return new WebhookValidateResponse(challenge.get(), Map.of("Content-Type", List.of("text/plain")), 200);
    }

    private static String calculateSignature(String content, String appSecret) {
        try {
            Mac mac = Mac.getInstance(HMAC_SHA256);

            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));

            byte[] hashBytes = mac.doFinal(content.getBytes(StandardCharsets.UTF_8));

            HexFormat hexFormat = HexFormat.of();

            return hexFormat.formatHex(hashBytes);
        } catch (NoSuchAlgorithmException | InvalidKeyException exception) {
            throw new ProviderException(exception);
        }
    }

    private static @Nullable String getCurrentWebhookUrl(String phoneNumberId, TriggerContext context) {
        Map<String, Object> phoneNumber = context
            .http(http -> http.get("/" + phoneNumberId))
            .queryParameter("fields", WEBHOOK_CONFIGURATION)
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (phoneNumber != null && phoneNumber.get(WEBHOOK_CONFIGURATION) instanceof Map<?, ?> webhookConfiguration &&
            webhookConfiguration.get("phone_number") instanceof String webhookUrl && !webhookUrl.isBlank()) {

            return webhookUrl;
        }

        return null;
    }

    private static String getVerifyToken(String phoneNumberId, String appSecret) {
        return calculateSignature("bytechef-webhook-verification:" + phoneNumberId, appSecret);
    }

    private static boolean isTestWebhookUrl(String webhookUrl) {
        return webhookUrl.contains(TEST_WEBHOOK_URL_MARKER);
    }

    private static void setWebhook(
        String phoneNumberId, Map<String, Object> webhookConfiguration, TriggerContext context) {

        Map<String, Object> response = context
            .http(http -> http.post("/" + phoneNumberId))
            .body(
                Http.Body.of(Map.of(WEBHOOK_CONFIGURATION, webhookConfiguration), Http.BodyContentType.JSON))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (response == null || !Boolean.TRUE.equals(response.get("success"))) {
            throw new ProviderException("WhatsApp did not accept the webhook configuration: " + response);
        }
    }

    private static void subscribeApp(Parameters connectionParameters, TriggerContext context) {
        String businessAccountId = connectionParameters.getString(BUSINESS_ACCOUNT_ID);

        if (StringUtils.isBlank(businessAccountId)) {
            return;
        }

        String path = "/" + businessAccountId + "/subscribed_apps";

        Map<String, Object> subscribedApps = context.http(http -> http.get(path))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (subscribedApps != null && subscribedApps.get("data") instanceof List<?> data && !data.isEmpty()) {
            return;
        }

        Map<String, Object> response = context.http(http -> http.post(path))
            .configuration(Http.responseType(Http.ResponseType.JSON))
            .execute()
            .getBody(new TypeReference<>() {});

        if (response == null || !Boolean.TRUE.equals(response.get("success"))) {
            throw new ProviderException(
                "Meta did not subscribe the app to the WhatsApp Business Account: " + response);
        }
    }
}
