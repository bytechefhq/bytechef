/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ConfirmationTokenServiceImpl implements ConfirmationTokenService {

    private static final String CONFIRMATION_TTL_PROPERTY = "bytechef.embedded.chat-workflow.confirmation-ttl";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String KEY_DERIVATION_LABEL = "bytechef.chat-workflow.confirmation.v1";
    private static final String INVALID_MESSAGE = "The confirmation token is invalid or has expired";
    private static final String PAYLOAD_SEPARATOR = "|";
    private static final char TOKEN_SEPARATOR = '.';

    private final Clock clock;
    private final @Nullable Duration confirmationTtl;

    @Autowired
    public ConfirmationTokenServiceImpl(ApplicationProperties applicationProperties) {
        this(applicationProperties, Clock.systemUTC());
    }

    @SuppressFBWarnings("EI")
    ConfirmationTokenServiceImpl(ApplicationProperties applicationProperties, Clock clock) {
        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.ChatWorkflow chatWorkflow = embedded.getChatWorkflow();

        this.clock = clock;
        this.confirmationTtl = chatWorkflow.getConfirmationTtl();
    }

    @Override
    public String issue(Subject subject, Action action, String signingSecret) {
        Duration ttl = Objects.requireNonNull(confirmationTtl, CONFIRMATION_TTL_PROPERTY + " must be set");

        if (ttl.isNegative() || ttl.isZero()) {
            throw new IllegalStateException(CONFIRMATION_TTL_PROPERTY + " must be greater than 0, but is " + ttl);
        }

        if (isBlank(signingSecret)) {
            throw new ConfigurationException(
                "The agent has no signing secret, so it cannot ask for a confirmation",
                ChatWorkflowErrorType.HOST_APP_NOT_CONFIGURED);
        }

        Instant now = clock.instant();

        Instant expiresAt = now.plus(ttl);

        String payload = toPayload(subject, action) + PAYLOAD_SEPARATOR + expiresAt.getEpochSecond();

        String encodedPayload = EncodingUtils.urlEncodeBase64ToString(payload);

        return encodedPayload + TOKEN_SEPARATOR + EncodingUtils.urlEncodeBase64ToString(
            sign(encodedPayload, signingSecret));
    }

    @Override
    public void verify(@Nullable String token, Subject subject, Action action, String signingSecret) {
        if (!isValid(token, subject, action, signingSecret)) {
            throw new ConfigurationException(INVALID_MESSAGE, ChatWorkflowErrorType.CONFIRMATION_INVALID);
        }
    }

    private boolean isValid(@Nullable String token, Subject subject, Action action, @Nullable String signingSecret) {
        if (token == null || isBlank(signingSecret)) {
            return false;
        }

        int separatorIndex = token.lastIndexOf(TOKEN_SEPARATOR);

        if (separatorIndex <= 0 || separatorIndex == token.length() - 1) {
            return false;
        }

        String encodedPayload = token.substring(0, separatorIndex);

        byte[] expectedSignature = sign(encodedPayload, signingSecret);
        byte[] actualSignature;
        String payload;

        try {
            actualSignature = EncodingUtils.urlDecodeBase64FromString(token.substring(separatorIndex + 1));
            payload = new String(EncodingUtils.urlDecodeBase64FromString(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException illegalArgumentException) {
            return false;
        }

        if (!MessageDigest.isEqual(expectedSignature, actualSignature)) {
            return false;
        }

        int expirySeparatorIndex = payload.lastIndexOf(PAYLOAD_SEPARATOR);

        if (expirySeparatorIndex < 0) {
            return false;
        }

        long expiresAtEpochSecond;

        try {
            expiresAtEpochSecond = Long.parseLong(payload.substring(expirySeparatorIndex + 1));
        } catch (NumberFormatException numberFormatException) {
            return false;
        }

        Instant now = clock.instant();

        return Objects.equals(payload.substring(0, expirySeparatorIndex), toPayload(subject, action)) &&
            now.getEpochSecond() < expiresAtEpochSecond;
    }

    private static String encode(String value) {
        return EncodingUtils.urlEncodeBase64ToString(value);
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.isBlank();
    }

    private static String toPayload(Subject subject, Action action) {
        return encode(subject.workflowUuid()) + PAYLOAD_SEPARATOR + subject.connectedUserId() + PAYLOAD_SEPARATOR +
            encode(subject.chatId()) + PAYLOAD_SEPARATOR + action.name() + PAYLOAD_SEPARATOR +
            encode(subject.revision());
    }

    private static byte[] deriveKey(String signingSecret) {
        return hmac(
            signingSecret.getBytes(StandardCharsets.UTF_8), KEY_DERIVATION_LABEL.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] hmac(byte[] key, byte[] value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);

            mac.init(new SecretKeySpec(key, HMAC_ALGORITHM));

            return mac.doFinal(value);
        } catch (GeneralSecurityException generalSecurityException) {
            throw new IllegalStateException("Unable to sign the confirmation token", generalSecurityException);
        }
    }

    private static byte[] sign(String value, String signingSecret) {
        return hmac(deriveKey(signingSecret), value.getBytes(StandardCharsets.UTF_8));
    }
}
