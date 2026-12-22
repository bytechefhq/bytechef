/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppConnectionUsabilityTest {

    @Mock
    private PermissionService permissionService;

    private AppConnectionUsability appConnectionUsability;

    @BeforeEach
    void beforeEach() {
        appConnectionUsability = new AppConnectionUsabilityImpl(permissionService);
    }

    @Test
    void testValidConnectionTheCallerMayEditIsUsable() {
        when(permissionService.hasResourceScope(5L, "Connection", "CONNECTION_EDIT")).thenReturn(true);

        assertThat(appConnectionUsability.isUsable(5L, CredentialStatus.VALID)).isTrue();
    }

    @Test
    void testInvalidCredentialsAreNotUsable() {
        assertThat(appConnectionUsability.isUsable(5L, CredentialStatus.INVALID)).isFalse();
        assertThat(appConnectionUsability.isUsable(5L, null)).isFalse();

        verifyNoInteractions(permissionService);
    }

    @Test
    void testConnectionTheCallerMayNotEditIsNotUsable() {
        when(permissionService.hasResourceScope(5L, "Connection", "CONNECTION_EDIT")).thenReturn(false);

        assertThat(appConnectionUsability.isUsable(5L, CredentialStatus.VALID)).isFalse();
    }
}
