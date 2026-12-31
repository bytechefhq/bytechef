/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.webhook.public_.web.rest;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.bytechef.ee.embedded.connected.user.security.TestConnectedUserAuthentication;
import com.bytechef.ee.embedded.webhook.facade.AppEventTriggerFacade;
import com.bytechef.ee.embedded.webhook.public_.web.rest.model.EnvironmentModel;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppEventTriggerApiControllerTest {

    private static final String EVENT_NAME = "order.placed";
    private static final String EXTERNAL_USER_ID = "alice";
    private static final String IDEMPOTENCY_KEY = "order-17-placed";
    private static final Map<String, Integer> PAYLOAD = Map.of("orderId", 17);

    private final AppEventTriggerFacade appEventTriggerFacade = mock(AppEventTriggerFacade.class);
    private final AppEventTriggerApiController appEventTriggerApiController = new AppEventTriggerApiController(
        appEventTriggerFacade);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testAppEventIsFiredForTheCallingConnectedUser() {
        authenticate(TestConnectedUserAuthentication.of(EXTERNAL_USER_ID));

        appEventTriggerApiController.fireFrontendAppEvent(
            EVENT_NAME, IDEMPOTENCY_KEY, EnvironmentModel.PRODUCTION, PAYLOAD);

        verify(appEventTriggerFacade).fireAppEvent(
            EXTERNAL_USER_ID, Environment.PRODUCTION, EVENT_NAME, IDEMPOTENCY_KEY, PAYLOAD);
    }

    @Test
    void testAPlatformSessionWhoseLoginIsAnExternalIdIsRefused() {
        authenticate(new UsernamePasswordAuthenticationToken(EXTERNAL_USER_ID, "", List.of()));

        assertThatThrownBy(
            () -> appEventTriggerApiController.fireFrontendAppEvent(
                EVENT_NAME, IDEMPOTENCY_KEY, EnvironmentModel.PRODUCTION, PAYLOAD))
                    .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> appEventTriggerApiController.fireAppEvent(
                EXTERNAL_USER_ID, EVENT_NAME, IDEMPOTENCY_KEY, EnvironmentModel.PRODUCTION, PAYLOAD))
                    .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(appEventTriggerFacade);
    }

    private static void authenticate(Authentication authentication) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);
    }
}
