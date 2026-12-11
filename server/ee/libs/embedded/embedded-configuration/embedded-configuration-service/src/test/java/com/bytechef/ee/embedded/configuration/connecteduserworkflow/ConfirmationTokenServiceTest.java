/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.connecteduserworkflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConfirmationTokenService.Action;
import com.bytechef.ee.embedded.configuration.connecteduserworkflow.ConfirmationTokenService.Subject;
import com.bytechef.ee.embedded.configuration.exception.ConnectedUserWorkflowErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.tenant.TenantContext;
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

    private static final long CONNECTED_USER_ID = 7L;
    private static final String ENCRYPTION_KEY = "test-encryption-key";
    private static final String GROUP = "group-1";
    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final String REVISION = "workflow-1:workflow-1:1";
    private static final String WORKFLOW_UUID = "uuid-1";
    private static final Duration TTL = Duration.ofMinutes(30);

    private MutableClock clock;
    private ConfirmationTokenService confirmationTokenService;

    @BeforeEach
    void beforeEach() {
        ApplicationProperties applicationProperties = createApplicationProperties();

        clock = new MutableClock(NOW);

        confirmationTokenService = new ConfirmationTokenServiceImpl(applicationProperties, () -> ENCRYPTION_KEY, clock);
    }

    @Test
    void testVerifyAcceptsIssuedToken() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE);

        assertThatCode(() -> confirmationTokenService.verify(token, subject, Action.ENABLE))
            .doesNotThrowAnyException();
    }

    @Test
    void testVerifyRefusesTokenFromEarlierRevision() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE);

        Subject updatedSubject = new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, GROUP, "workflow-1:workflow-2:1");

        assertConfirmationInvalid(token, updatedSubject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesOtherWorkflow() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE);

        Subject otherSubject = new Subject("uuid-2", CONNECTED_USER_ID, GROUP, REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTokenOfAnotherTenant() {
        Subject subject = createSubject();

        String token;

        try {
            TenantContext.setCurrentTenantId("000001");

            token = confirmationTokenService.issue(subject, Action.ENABLE);

            TenantContext.setCurrentTenantId("000002");

            assertConfirmationInvalid(token, subject, Action.ENABLE);
        } finally {
            TenantContext.resetCurrentTenantId();
        }
    }

    @Test
    void testVerifyRefusesOtherAction() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE);

        assertConfirmationInvalid(token, subject, Action.DELETE);
    }

    @Test
    void testVerifyRefusesExpiredToken() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE);

        Instant expiresAt = NOW.plus(TTL);

        clock.setInstant(expiresAt.plusSeconds(1));

        assertConfirmationInvalid(token, subject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTamperedSignature() {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE);

        int separatorIndex = token.indexOf('.');

        String signature = token.substring(separatorIndex + 1);

        char replacement = signature.charAt(0) == 'A' ? 'B' : 'A';

        String tamperedToken = token.substring(0, separatorIndex + 1) + replacement + signature.substring(1);

        assertThat(tamperedToken).isNotEqualTo(token);

        assertConfirmationInvalid(tamperedToken, subject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTokenForOtherUser() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE);

        Subject otherSubject = new Subject(WORKFLOW_UUID, 8L, GROUP, REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTokenForOtherGroup() {
        String token = confirmationTokenService.issue(createSubject(), Action.ENABLE);

        Subject otherSubject = new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, "group-2", REVISION);

        assertConfirmationInvalid(token, otherSubject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesMissingToken() {
        assertConfirmationInvalid(null, createSubject(), Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTokenIssuedWithAnotherEncryptionKey() {
        Subject subject = createSubject();

        ApplicationProperties applicationProperties = createApplicationProperties();

        ConfirmationTokenService otherConfirmationTokenService = new ConfirmationTokenServiceImpl(
            applicationProperties, () -> "other-encryption-key", clock);

        String token = otherConfirmationTokenService.issue(subject, Action.ENABLE);

        assertConfirmationInvalid(token, subject, Action.ENABLE);
    }

    @Test
    void testVerifyRefusesTokenSignedWithRawEncryptionKey() throws GeneralSecurityException {
        Subject subject = createSubject();

        String token = confirmationTokenService.issue(subject, Action.ENABLE);

        String encodedPayload = token.substring(0, token.indexOf('.'));

        Mac mac = Mac.getInstance("HmacSHA256");

        mac.init(new SecretKeySpec(ENCRYPTION_KEY.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));

        byte[] rawKeySignature = mac.doFinal(encodedPayload.getBytes(StandardCharsets.UTF_8));

        String rawKeyToken = encodedPayload + "." + EncodingUtils.urlEncodeBase64ToString(rawKeySignature);

        assertConfirmationInvalid(rawKeyToken, subject, Action.ENABLE);
    }

    private void assertConfirmationInvalid(String token, Subject subject, Action action) {
        assertThatThrownBy(() -> confirmationTokenService.verify(token, subject, action))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(ConnectedUserWorkflowErrorType.CONFIRMATION_INVALID.getErrorKey()));
    }

    private static ApplicationProperties createApplicationProperties() {
        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.Embedded embedded = applicationProperties.getEmbedded();

        ApplicationProperties.Embedded.ConnectedUserWorkflow connectedUserWorkflow =
            embedded.getConnectedUserWorkflow();

        connectedUserWorkflow.setConfirmationTtl(TTL);

        return applicationProperties;
    }

    private static Subject createSubject() {
        return new Subject(WORKFLOW_UUID, CONNECTED_USER_ID, GROUP, REVISION);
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
