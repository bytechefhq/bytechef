/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.promotion.apply.AppInstancePromotionApplier;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlan;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPreconditions;
import com.bytechef.ee.automation.app.promotion.plan.ChangeClass;
import com.bytechef.ee.automation.app.promotion.plan.PlannedChange;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppInstancePromotionContributorConnectionEditTest {

    private static final long APP_ID = 10L;
    private static final long APP_VERSION_ID = 20L;
    private static final String BINDING_KEY = "crm";
    private static final long CURRENT_CONNECTION_ID = 100L;
    private static final long NEW_CONNECTION_ID = 101L;
    private static final long SOURCE_ID = 1L;
    private static final long TARGET_BINDING_ID = 7L;
    private static final long TARGET_ID = 2L;

    private final AppConnectionService appConnectionService = mock(AppConnectionService.class);
    private final AppInstancePromotionPlanner appInstancePromotionPlanner = mock(AppInstancePromotionPlanner.class);
    private final PermissionService permissionService = mock(PermissionService.class);

    private AppInstancePromotionContributor appInstancePromotionContributor;

    @BeforeEach
    void beforeEach() {
        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppVersionService appVersionService = mock(AppVersionService.class);

        UUID lineageUuid = UUID.randomUUID();

        AppInstance source = new AppInstance();

        source.setAppId(APP_ID);
        source.setEnvironment(Environment.STAGING);
        source.setId(SOURCE_ID);
        source.setLineageUuid(lineageUuid);

        AppInstance target = new AppInstance();

        target.setAppId(APP_ID);
        target.setEnvironment(Environment.PRODUCTION);
        target.setId(TARGET_ID);
        target.setLineageUuid(lineageUuid);

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(APP_ID);
        appVersion.setId(APP_VERSION_ID);

        when(appInstanceService.getAppInstance(SOURCE_ID)).thenReturn(source);
        when(appInstanceService.fetchAppInstanceByLineage(lineageUuid, Environment.PRODUCTION))
            .thenReturn(Optional.of(target));
        when(appVersionService.getAppVersion(APP_VERSION_ID)).thenReturn(appVersion);
        when(permissionService.hasResourceScope(any(), anyString(), anyString())).thenReturn(true);

        AppConnection targetBinding = new AppConnection();

        targetBinding.setBindingKey(BINDING_KEY);
        targetBinding.setConnectionId(CURRENT_CONNECTION_ID);
        targetBinding.setId(TARGET_BINDING_ID);

        when(appConnectionService.getBindings(TARGET_ID)).thenReturn(List.of(targetBinding));

        AppInstancePromotionPreconditions appInstancePromotionPreconditions = new AppInstancePromotionPreconditions(
            appConnectionService, mock(AppDeploymentService.class), appInstanceService, appVersionService,
            permissionService);

        appInstancePromotionContributor = new AppInstancePromotionContributor(
            appConnectionService, mock(AppDeploymentFacade.class), mock(AppInstancePromotionApplier.class),
            appInstancePromotionPlanner, appInstancePromotionPreconditions, mock(AppInstancePromotionService.class),
            appInstanceService);
    }

    @Test
    void testPreviewRefusesACreatedBindingWithoutConnectionEditOnItsConnection() {
        givenPlannedChanges(createdBindingChange());
        givenConnectionEditDenied(NEW_CONNECTION_ID);

        assertThatThrownBy(this::preview).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testPreviewRefusesARetargetWithoutConnectionEditOnTheNewConnection() {
        givenPlannedChanges(retargetChange());
        givenConnectionEditDenied(NEW_CONNECTION_ID);

        assertThatThrownBy(this::preview).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testPreviewRefusesAWidenedRetargetedBindingWithoutConnectionEditOnItsCurrentConnection() {
        givenPlannedChanges(retargetChange(), addedOperationChange());
        givenConnectionEditDenied(CURRENT_CONNECTION_ID);

        assertThatThrownBy(this::preview).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testPreviewChecksConnectionEditOnTheNewAndTheCurrentConnection() {
        givenPlannedChanges(retargetChange(), addedOperationChange());

        EnvironmentPromotionPreview preview = preview();

        assertThat(preview.changes()).hasSize(2);

        verify(permissionService).hasResourceScope(NEW_CONNECTION_ID, "Connection", "CONNECTION_EDIT");
        verify(permissionService).hasResourceScope(CURRENT_CONNECTION_ID, "Connection", "CONNECTION_EDIT");
    }

    private void givenConnectionEditDenied(long connectionId) {
        when(permissionService.hasResourceScope(connectionId, "Connection", "CONNECTION_EDIT")).thenReturn(false);
    }

    private void givenPlannedChanges(PlannedChange... plannedChanges) {
        AppInstancePromotionPlan appInstancePromotionPlan = new AppInstancePromotionPlan(
            List.of(plannedChanges), List.of(), List.of(), "hash", List.of());

        when(appInstancePromotionPlanner.plan(any(), any(), any(), any(), any())).thenReturn(appInstancePromotionPlan);
    }

    private EnvironmentPromotionPreview preview() {
        return appInstancePromotionContributor.preview(
            SOURCE_ID, Environment.STAGING, Environment.PRODUCTION,
            Map.of(AppInstancePromotionContributor.APP_VERSION_ID_PARAMETER, String.valueOf(APP_VERSION_ID)));
    }

    private static PlannedChange addedOperationChange() {
        PromotionChange promotionChange = new PromotionChange(
            Kind.CREATE, AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, BINDING_KEY + "#createLead",
            BINDING_KEY, "createLead", "Grants new access", true);

        return new PlannedChange(
            promotionChange, ChangeClass.WIDENING, TARGET_BINDING_ID, null,
            Map.of(
                "bindingKey", BINDING_KEY, "operationName", "createLead", "operationType", "ACTION",
                "targetConnectionId", NEW_CONNECTION_ID));
    }

    private static PlannedChange createdBindingChange() {
        PromotionChange promotionChange = new PromotionChange(
            Kind.CREATE, AppInstancePromotionPlanner.APP_CONNECTION, BINDING_KEY, null, BINDING_KEY,
            "Grants new access", true);

        return new PlannedChange(
            promotionChange, ChangeClass.WIDENING, null, null,
            Map.of("bindingKey", BINDING_KEY, "targetConnectionId", NEW_CONNECTION_ID));
    }

    private static PlannedChange retargetChange() {
        PromotionChange promotionChange = new PromotionChange(
            Kind.UPDATE, AppInstancePromotionPlanner.APP_CONNECTION, BINDING_KEY, null, BINDING_KEY,
            "Points at another connection", true);

        return new PlannedChange(
            promotionChange, ChangeClass.RETARGET, TARGET_BINDING_ID, 0L,
            Map.of(
                "bindingKey", BINDING_KEY, "previousConnectionId", CURRENT_CONNECTION_ID, "targetConnectionId",
                NEW_CONNECTION_ID));
    }
}
