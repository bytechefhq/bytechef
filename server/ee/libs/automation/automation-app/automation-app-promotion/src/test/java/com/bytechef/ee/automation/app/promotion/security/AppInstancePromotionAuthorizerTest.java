/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppInstancePromotionAuthorizerTest {

    private static final String APP = "App";
    private static final long APP_ID = 3L;
    private static final String APP_DEPLOY = "APP_DEPLOY";
    private static final String APP_INSTANCE = "AppInstance";
    private static final String APP_MANAGE = "APP_MANAGE";
    private static final String APP_VIEW = "APP_VIEW";
    private static final UUID LINEAGE_UUID = UUID.fromString("7d6f1c3e-0f9a-4c55-9b0e-1f2a3b4c5d6e");
    private static final long SOURCE_ID = 10L;
    private static final long TARGET_ID = 20L;
    private static final long WORKSPACE_ID = 5L;

    private final AppInstanceService appInstanceService = mock(AppInstanceService.class);
    private final PermissionService permissionService = mock(PermissionService.class);

    private final AppInstancePromotionAuthorizer appInstancePromotionAuthorizer =
        new AppInstancePromotionAuthorizer(appInstanceService, permissionService);

    @BeforeEach
    void beforeEach() {
        AppInstance source = new AppInstance();

        source.setAppId(APP_ID);
        source.setEnvironment(Environment.STAGING);
        source.setId(SOURCE_ID);
        source.setLineageUuid(LINEAGE_UUID);
        source.setWorkspaceId(WORKSPACE_ID);

        when(appInstanceService.fetchAppInstance(SOURCE_ID)).thenReturn(Optional.of(source));

        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);
        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any(Environment.class))).thenReturn(true);
    }

    @Test
    void testAllowsPromotionIntoALinkedCounterpartWithDeployAndManageOnIt() {
        linkCounterpart();

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isTrue();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isTrue();
    }

    @Test
    void testDeniesWithoutAppViewOnTheSource() {
        linkCounterpart();

        when(permissionService.hasResourceScope(SOURCE_ID, APP_INSTANCE, APP_VIEW)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testDeniesAMissingSource() {
        when(appInstanceService.fetchAppInstance(SOURCE_ID)).thenReturn(Optional.empty());

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testDeniesWithoutAppDeployOnTheCounterpart() {
        linkCounterpart();

        when(permissionService.hasResourceScope(TARGET_ID, APP_INSTANCE, APP_DEPLOY)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testDeniesWithoutAppManageOnTheCounterpart() {
        linkCounterpart();

        when(permissionService.hasResourceScope(TARGET_ID, APP_INSTANCE, APP_MANAGE)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testAllowsCreatingATargetWithManageOnTheAppAndManageAndDeployInTheTargetEnvironment() {
        noCounterpart();

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isTrue();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isTrue();
    }

    @Test
    void testDeniesCreatingATargetWithoutAppManageOnTheApp() {
        noCounterpart();

        when(permissionService.hasResourceScope(APP_ID, APP, APP_MANAGE)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testDeniesCreatingATargetWithoutAppManageInTheTargetEnvironment() {
        noCounterpart();

        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, APP_MANAGE, Environment.PRODUCTION)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testDeniesCreatingATargetWithoutAppDeployInTheTargetEnvironment() {
        noCounterpart();

        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, APP_DEPLOY, Environment.PRODUCTION)).thenReturn(false);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isFalse();
        assertThat(appInstancePromotionAuthorizer.canPromote(SOURCE_ID, Environment.PRODUCTION)).isFalse();
    }

    @Test
    void testCreatingATargetChecksTheSourceWorkspaceAndTheTargetEnvironment() {
        noCounterpart();

        when(permissionService.hasWorkspaceScope(anyLong(), anyString(), any(Environment.class))).thenReturn(false);
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, APP_MANAGE, Environment.PRODUCTION)).thenReturn(true);
        when(permissionService.hasWorkspaceScope(WORKSPACE_ID, APP_DEPLOY, Environment.PRODUCTION)).thenReturn(true);

        assertThat(appInstancePromotionAuthorizer.canPreview(SOURCE_ID, Environment.PRODUCTION)).isTrue();
    }

    private void linkCounterpart() {
        AppInstance counterpart = new AppInstance();

        counterpart.setAppId(APP_ID);
        counterpart.setEnvironment(Environment.PRODUCTION);
        counterpart.setId(TARGET_ID);
        counterpart.setLineageUuid(LINEAGE_UUID);
        counterpart.setWorkspaceId(WORKSPACE_ID);

        when(appInstanceService.fetchAppInstanceByLineage(LINEAGE_UUID, Environment.PRODUCTION))
            .thenReturn(Optional.of(counterpart));
    }

    private void noCounterpart() {
        when(appInstanceService.fetchAppInstanceByLineage(LINEAGE_UUID, Environment.PRODUCTION))
            .thenReturn(Optional.empty());
    }
}
