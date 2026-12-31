/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.repository.ScimGroupWorkspaceRoleRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ScimGroupMembershipReconcilerTest {

    private static final long IDENTITY_PROVIDER_ID = 3L;

    private final ScimGroupWorkspaceRoleRepository scimGroupWorkspaceRoleRepository = mock(
        ScimGroupWorkspaceRoleRepository.class);
    private final ScimGroupMembershipReconciler scimGroupMembershipReconciler = new ScimGroupMembershipReconciler(
        mock(PlatformTransactionManager.class), mock(ScimGroupMembershipWriter.class),
        scimGroupWorkspaceRoleRepository, mock(WorkspaceUserRepository.class));

    @BeforeEach
    void beforeEach() {
        when(scimGroupWorkspaceRoleRepository.findWorkspaceIdsByIdentityProviderId(IDENTITY_PROVIDER_ID))
            .thenReturn(List.of(1L, 2L));
    }

    @Test
    void testAWorkspaceIsTriedAgainAfterAConflict() {
        when(scimGroupWorkspaceRoleRepository.existsByWorkspaceId(1L))
            .thenThrow(new CannotAcquireLockException("deadlock"))
            .thenReturn(false);

        scimGroupMembershipReconciler.reconcileIdentityProvider(IDENTITY_PROVIDER_ID);

        verify(scimGroupWorkspaceRoleRepository, times(2)).existsByWorkspaceId(1L);
        verify(scimGroupWorkspaceRoleRepository).existsByWorkspaceId(2L);
    }

    @Test
    void testAWorkspaceThatKeepsFailingDoesNotStopTheOthers() {
        when(scimGroupWorkspaceRoleRepository.existsByWorkspaceId(1L))
            .thenThrow(new CannotAcquireLockException("deadlock"));

        assertThatCode(() -> scimGroupMembershipReconciler.reconcileIdentityProvider(IDENTITY_PROVIDER_ID))
            .doesNotThrowAnyException();

        verify(scimGroupWorkspaceRoleRepository, times(3)).existsByWorkspaceId(1L);
        verify(scimGroupWorkspaceRoleRepository).existsByWorkspaceId(2L);
    }

    @Test
    void testOtherFailuresAreNotTriedAgain() {
        when(scimGroupWorkspaceRoleRepository.existsByWorkspaceId(1L)).thenThrow(new IllegalStateException("broken"));

        scimGroupMembershipReconciler.reconcileIdentityProvider(IDENTITY_PROVIDER_ID);

        verify(scimGroupWorkspaceRoleRepository).existsByWorkspaceId(1L);
        verify(scimGroupWorkspaceRoleRepository).existsByWorkspaceId(2L);
    }
}
