/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.bytechef.automation.configuration.event.WorkspaceUserRemovedEvent;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppFavoriteService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppWorkspaceUserRemovalListenerTest {

    private static final long REMOVED_USER_ID = 7L;
    private static final long OTHER_USER_ID = 8L;
    private static final long WORKSPACE_ID = 42L;
    private static final long OTHER_WORKSPACE_ID = 43L;
    private static final long NON_MEMBER_WORKSPACE_ID = 44L;

    @Mock
    private AppAuditPublisher appAuditPublisher;

    @Mock
    private AppFavoriteService appFavoriteService;

    @Mock
    private AppInstanceClients appInstanceClients;

    @Mock
    private AppInstanceService appInstanceService;

    @Mock
    private AppInstanceUsageService appInstanceUsageService;

    @Mock
    private ResourceGrantService resourceGrantService;

    @InjectMocks
    private AppWorkspaceUserRemovalListener listener;

    @Test
    void testRemovalRevokesInstanceGrantsOfThatWorkspaceOnly() {
        AppInstance instance = newAppInstance(200L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);
        AppInstance otherAppInstance = newAppInstance(201L, 300L, OTHER_USER_ID, ResourceVisibility.PRIVATE);

        stubWorkspaceAppInstances(Environment.PRODUCTION, List.of(instance, otherAppInstance));

        listener
            .onWorkspaceUserRemoved(new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

        verify(resourceGrantService).revokeUserGrants("AppInstance", REMOVED_USER_ID, List.of(200L, 201L));

        for (Environment environment : Environment.values()) {
            verify(appInstanceService).getWorkspaceAppInstances(WORKSPACE_ID, environment);
        }

        verify(appAuditPublisher, never()).publish(any(), anyLong(), any());
    }

    @Test
    void testRemovalDeletesTheUsersFavoritesAndUsageOfTheWorkspacesInstancesOnly() {
        AppInstance instance = newAppInstance(200L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);
        AppInstance siblingInstance = newAppInstance(201L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);
        AppInstance otherAppInstance = newAppInstance(202L, 300L, OTHER_USER_ID, ResourceVisibility.PRIVATE);

        stubWorkspaceAppInstances(Environment.PRODUCTION, List.of(instance, siblingInstance, otherAppInstance));

        listener
            .onWorkspaceUserRemoved(new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

        verify(appInstanceUsageService).deleteUsages(REMOVED_USER_ID, List.of(200L, 201L, 202L));
        verify(appFavoriteService).deleteFavorites(REMOVED_USER_ID, List.of(100L, 300L));
        verifyNoMoreInteractions(appFavoriteService, appInstanceUsageService);
    }

    @Test
    void testOwnerLeavingPublishesOwnerLeftForPrivateInstancesOnly() {
        AppInstance privateOwnedInstance = newAppInstance(200L, 100L, REMOVED_USER_ID, ResourceVisibility.PRIVATE);
        AppInstance workspaceOwnedInstance =
            newAppInstance(201L, 100L, REMOVED_USER_ID, ResourceVisibility.WORKSPACE);
        AppInstance privateForeignOwnedInstance =
            newAppInstance(202L, 100L, OTHER_USER_ID, ResourceVisibility.PRIVATE);

        stubWorkspaceAppInstances(Environment.DEVELOPMENT,
            List.of(privateOwnedInstance, workspaceOwnedInstance, privateForeignOwnedInstance));

        listener
            .onWorkspaceUserRemoved(new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

        verify(appAuditPublisher).publish(
            AppAuditEvent.APP_INSTANCE_OWNER_LEFT, 100L,
            Map.of("appInstanceId", 200L, "userId", REMOVED_USER_ID, "workspaceId", WORKSPACE_ID));
        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_INSTANCE_OWNER_LEFT), anyLong(), eq(
            Map.of("appInstanceId", 201L, "userId", REMOVED_USER_ID, "workspaceId", WORKSPACE_ID)));
        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_INSTANCE_OWNER_LEFT), anyLong(), eq(
            Map.of("appInstanceId", 202L, "userId", REMOVED_USER_ID, "workspaceId", WORKSPACE_ID)));
    }

    @Test
    void testOwnerLeavingDoesNotChangeVisibilityOrOwner() {
        AppInstance appInstance = newAppInstance(200L, 100L, REMOVED_USER_ID, ResourceVisibility.PRIVATE);

        stubWorkspaceAppInstances(Environment.PRODUCTION, List.of(appInstance));

        listener
            .onWorkspaceUserRemoved(new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

        assertThat(appInstance.getOwnerUserId()).isEqualTo(REMOVED_USER_ID);
        assertThat(appInstance.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);

        verify(appInstanceService, never()).updateVisibility(anyLong(), any());
    }

    @Test
    void testRemovalRevokesTheUsersAuthorizationsOnTheWorkspacesInstanceClientsAfterCommit() {
        AppInstance registeredInstance = newAppInstance(200L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);
        AppInstance unregisteredInstance = newAppInstance(201L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);

        registeredInstance.setRegisteredClientId("app-registered");

        stubWorkspaceAppInstances(Environment.STAGING, List.of(registeredInstance, unregisteredInstance));

        TransactionSynchronizationManager.initSynchronization();

        try {
            listener.onWorkspaceUserRemoved(
                new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

            verify(appInstanceClients, never()).revokeGrant(any(), any());

            for (TransactionSynchronization transactionSynchronization : TransactionSynchronizationManager
                .getSynchronizations()) {

                transactionSynchronization.afterCommit();
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(appInstanceClients).revokeGrant("app-registered", "gone@example.com");
        verifyNoMoreInteractions(appInstanceClients);
    }

    @Test
    void testRolledBackRemovalRevokesNoAuthorization() {
        AppInstance registeredInstance = newAppInstance(200L, 100L, OTHER_USER_ID, ResourceVisibility.WORKSPACE);

        registeredInstance.setRegisteredClientId("app-registered");

        stubWorkspaceAppInstances(Environment.STAGING, List.of(registeredInstance));

        TransactionSynchronizationManager.initSynchronization();

        try {
            listener.onWorkspaceUserRemoved(
                new WorkspaceUserRemovedEvent(WORKSPACE_ID, REMOVED_USER_ID, "gone@example.com"));

            for (TransactionSynchronization transactionSynchronization : TransactionSynchronizationManager
                .getSynchronizations()) {

                transactionSynchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verifyNoInteractions(appInstanceClients);
    }

    private void stubWorkspaceAppInstances(Environment populatedEnvironment, List<AppInstance> appInstances) {
        for (Environment environment : Environment.values()) {
            lenient().when(appInstanceService.getWorkspaceAppInstances(WORKSPACE_ID, environment))
                .thenReturn(environment == populatedEnvironment ? appInstances : List.of());
        }
    }

    private static AppInstance newAppInstance(long id, long appId, long ownerUserId, ResourceVisibility visibility) {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(id);
        appInstance.setAppId(appId);
        appInstance.setOwnerUserId(ownerUserId);
        appInstance.setVisibility(visibility);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        return appInstance;
    }
}
