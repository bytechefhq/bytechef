/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.a2a.promotion.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.a2a.domain.A2aServer;
import com.bytechef.automation.ai.a2a.service.A2aServerService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class A2aServerPromotionAuthorizerTest {

    private final A2aServerService a2aServerService = mock(A2aServerService.class);

    private final A2aServerPromotionAuthorizer a2aServerPromotionAuthorizer =
        new A2aServerPromotionAuthorizer(a2aServerService);

    @Test
    void testWorkspaceIdOfA2aServerIsTheWorkspaceOfTheServer() {
        A2aServer a2aServer = new A2aServer();

        a2aServer.setWorkspaceId(5L);

        when(a2aServerService.getA2aServer(100L)).thenReturn(a2aServer);

        assertThat(a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(100L)).isEqualTo(5L);
    }

    @Test
    void testMissingA2aServerIsRejectedAsAccessDeniedRatherThanAsNotFound() {
        when(a2aServerService.getA2aServer(404L)).thenThrow(new IllegalArgumentException("not found"));

        assertThatThrownBy(() -> a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(404L))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testA2aServerWithoutAWorkspaceIsRejectedAsAccessDenied() {
        when(a2aServerService.getA2aServer(7L)).thenReturn(new A2aServer());

        assertThatThrownBy(() -> a2aServerPromotionAuthorizer.workspaceIdOfA2aServer(7L))
            .isInstanceOf(AccessDeniedException.class);
    }
}
