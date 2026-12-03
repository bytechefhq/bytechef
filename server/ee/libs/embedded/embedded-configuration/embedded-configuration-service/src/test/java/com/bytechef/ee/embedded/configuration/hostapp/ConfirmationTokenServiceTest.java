/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.hostapp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.exception.ChatWorkflowErrorType;
import com.bytechef.ee.embedded.configuration.hostapp.ConfirmationTokenService.Action;
import com.bytechef.ee.embedded.configuration.hostapp.ConfirmationTokenService.Subject;
import com.bytechef.exception.ConfigurationException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConfirmationTokenServiceTest {

    private static final String CHAT_ID = "chat-1";
    private static final long CONNECTED_USER_ID = 7L;
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final String REVISION = "workflow-1:workflow-1:1";
    private static final String SIGNING_SECRET = "whsec_secret";
    private static final String WORKFLOW_UUID = "uuid-1";
    private static final Duration TTL = Duration.ofMinutes(30);

    private MutableClock clock;
    private ConfirmationTokenService confirmationTokenService;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.ChatWorkflow chatWorkflow = embedded.getChatWorkflow();

        chatWorkflow.setConfirmationTtl(TTL);

        clock = new MutableClock(NOW);

        confirmationTokenService = new ConfirmationTokenServiceImpl(applicationProperties, clock);
    }

    @Test
    void testVerifyAcceptsIssuedToken() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        assertThatCode(() -> confirmationTokenService.verify(token, subject, Action.ENABLE, SIGNING_SECRET))
            .doesNotThrowAnyException();
    }

    @Test
    void testVerifyRefusesTokenFromEarlierRevision() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE, SIGNING_SECRET);

        Subject updatedSubject = new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, CHAT_ID, "workflow-1:workflow-2:1");

        assertConfirmationInvalid(token, updatedSubject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesOtherWorkflow() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE, SIGNING_SECRET);

        Subject otherSubject = new Subject("uuid-2", CONNECTED_USER_ID, CHAT_ID, REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesOtherAction() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        assertConfirmationInvalid(token, subject, Action.DELETE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesExpiredToken() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        Instant expiresAt = NOW.plus(TTL);

        clock.setInstant(expiresAt.plusSeconds(1));

        assertConfirmationInvalid(token, subject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesTamperedSignature() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        int separatorIndex = token.indexOf('.');

        String signature = token.substring(separatorIndex + 1);

        char replacement = signature.charAt(0) == 'A' ? 'B' : 'A';

        String tamperedToken = token.substring(0, separatorIndex + 1) + replacement + signature.substring(1);

        assertThat(tamperedToken).isNotEqualTo(token);

        assertConfirmationInvalid(tamperedToken, subject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesTokenForOtherUser() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE, SIGNING_SECRET);

        Subject otherSubject = new Subject(WORKFLOW_UUID, 8L, CHAT_ID, REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesTokenForOtherChat() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE, SIGNING_SECRET);

        Subject otherSubject = new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, "chat-2", REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testVerifyRefusesTokenSignedForOtherSecret() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        assertConfirmationInvalid(token, subject, Action.ENABLE, "whsec_other");
    }

    @Test
    void testVerifyRefusesMissingToken() {
        assertConfirmationInvalid(null, createSubject(), Action.ENABLE, SIGNING_SECRET);
    }

    @Test
    void testIssueRefusesBlankSecret() {
        assertThatThrownBy(() -> confirmationTokenService.issue(createSubject(), Action.ENABLE, " "))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.HOST_APP_NOT_CONFIGURED.getErrorKey()));
    }

    @Test
    void testVerifyRefusesTokenSignedWithRawSecret() throws GeneralSecurityException {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE, SIGNING_SECRET);

        String encodedPayload = token.substring(0, token.indexOf('.'));

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(SIGNING_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        byte[] rawSecretSignature = mac.doFinal(encodedPayload.getBytes(StandardCharsets.UTF_8));

        String rawSecretToken = encodedPayload + "." + EncodingUtils.urlEncodeBase64ToString(rawSecretSignature);

        assertConfirmationInvalid(rawSecretToken, subject, Action.ENABLE, SIGNING_SECRET);
    }

    private void assertConfirmationInvalid(String token, Subject subject, Action action, String signingSecret) {
        assertThatThrownBy(() -> confirmationTokenService.verify(token, subject, action, signingSecret))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ChatWorkflowErrorType.CONFIRMATION_INVALID.getErrorKey()));
    }

    private static Subject createSubject() {
        return new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, CHAT_ID, REVISION);
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Instant instant() {
            return instant;
        }

        @Override
        public Clock withZone(ZoneId zoneId) {
            return this;
        }

        private void setInstant(Instant instant) {
            this.instant = instant;
        }
    }
}
