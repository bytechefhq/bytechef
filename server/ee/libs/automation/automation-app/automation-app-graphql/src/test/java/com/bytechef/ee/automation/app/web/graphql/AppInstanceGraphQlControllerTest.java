/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppBindableConnectionDTO;
import com.bytechef.ee.automation.app.dto.AppBindingDTO;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppSecretKeyDTO;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.ee.automation.app.web.graphql.AppInstanceGraphQlController.AppBindableConnectionResponse;
import com.bytechef.ee.automation.app.web.graphql.AppInstanceGraphQlController.AppBindingResponse;
import com.bytechef.ee.automation.app.web.graphql.AppInstanceGraphQlController.AppInstanceDeploymentSettingsInput;
import com.bytechef.ee.automation.app.web.graphql.AppInstanceGraphQlController.AppInstanceUpdateInput;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.domain.ResourceVisibility;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * @version ee
 */
class AppInstanceGraphQlControllerTest {

    private static final Instant CREATED_DATE = Instant.parse("2026-01-01T00:00:00Z");

    private static final long APP_ID = 5L;
    private static final long APP_INSTANCE_ID = 50L;

    private AppInstanceFacade appInstanceFacade;
    private AppInstanceGraphQlController controller;

    @BeforeEach
    void beforeEach() {
        appInstanceFacade = mock(AppInstanceFacade.class);

        controller = new AppInstanceGraphQlController(appInstanceFacade);
    }

    @Test
    void testControllerOwnsNoAuthorization() {
        for (Method method : AppInstanceGraphQlController.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).as(method.getName())
                .isNull();
        }

        for (Method method : AppGraphQlMapper.class.getDeclaredMethods()) {
            assertThat(method.getAnnotation(PreAuthorize.class)).as(method.getName())
                .isNull();
        }
    }

    @Test
    void testAppInstanceDelegates() {
        when(appInstanceFacade.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstanceDto(APP_INSTANCE_ID));

        AppInstanceResponse response = controller.appInstance(APP_INSTANCE_ID);

        assertThat(response.id()).isEqualTo(APP_INSTANCE_ID);
        assertThat(response.app()
            .id()).isEqualTo(APP_ID);
        assertThat(response.environmentId()).isEqualTo(Environment.PRODUCTION.ordinal());
        assertThat(response.visibility()).isEqualTo("WORKSPACE");
        assertThat(response.createdDate()).isEqualTo(CREATED_DATE.toString());
        assertThat(response.configuration()).isEqualTo(Map.of("country", "HR"));
        assertThat(response.deploymentConnectionId()).isEqualTo(9L);
        assertThat(response.deploymentSettings()).isEqualTo(Map.of("projectId", "prj_1"));
    }

    @Test
    void testUpdateAppInstanceDeploymentSettingsIsOneFacadeCall() {
        Map<String, Object> deploymentSettings = Map.of("projectId", "prj_2");

        when(appInstanceFacade.updateAppInstanceDeploymentSettings(APP_INSTANCE_ID, 9L, deploymentSettings))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        AppInstanceResponse response = controller.updateAppInstanceDeploymentSettings(
            APP_INSTANCE_ID, new AppInstanceDeploymentSettingsInput(9L, deploymentSettings));

        assertThat(response.id()).isEqualTo(APP_INSTANCE_ID);

        verify(appInstanceFacade).updateAppInstanceDeploymentSettings(APP_INSTANCE_ID, 9L, deploymentSettings);
        verifyNoMoreInteractions(appInstanceFacade);
    }

    @Test
    void testUpdateAppInstanceDeploymentSettingsWithNoConnectionAndNoSettingsAsksTheFacadeToClear() {
        when(appInstanceFacade.updateAppInstanceDeploymentSettings(APP_INSTANCE_ID, null, null))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        controller.updateAppInstanceDeploymentSettings(
            APP_INSTANCE_ID, new AppInstanceDeploymentSettingsInput(null, null));

        verify(appInstanceFacade).updateAppInstanceDeploymentSettings(APP_INSTANCE_ID, null, null);
    }

    @Test
    void testUpdateAppInstanceConfigurationPassesTheValueThroughUnchecked() {
        Map<String, Object> configuration = Map.of("country", "DE");

        when(appInstanceFacade.updateAppInstanceConfiguration(eq(APP_INSTANCE_ID), any()))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        AppInstanceResponse response = controller.updateAppInstanceConfiguration(APP_INSTANCE_ID, configuration);

        assertThat(response.id()).isEqualTo(APP_INSTANCE_ID);

        List<String> notAnObject = List.of("a");

        controller.updateAppInstanceConfiguration(APP_INSTANCE_ID, notAnObject);

        verify(appInstanceFacade).updateAppInstanceConfiguration(APP_INSTANCE_ID, configuration);
        verify(appInstanceFacade).updateAppInstanceConfiguration(APP_INSTANCE_ID, notAnObject);
        verifyNoMoreInteractions(appInstanceFacade);
    }

    @Test
    void testUpdateAppInstanceUserAuthIsOneFacadeCall() {
        when(appInstanceFacade.updateAppInstanceUserAuth(APP_INSTANCE_ID, AppUserAuthMode.REQUIRED))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        assertThat(controller.updateAppInstanceUserAuth(APP_INSTANCE_ID, AppUserAuthMode.REQUIRED)
            .id()).isEqualTo(APP_INSTANCE_ID);

        verify(appInstanceFacade).updateAppInstanceUserAuth(APP_INSTANCE_ID, AppUserAuthMode.REQUIRED);
    }

    @Test
    void testUpdateAppInstanceIsOneFacadeCall() {
        when(appInstanceFacade.updateAppInstance(APP_INSTANCE_ID, AppHostingTarget.VERCEL, "https://x.test"))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        controller.updateAppInstance(
            APP_INSTANCE_ID, new AppInstanceUpdateInput(AppHostingTarget.VERCEL, "https://x.test"));

        verify(appInstanceFacade).updateAppInstance(APP_INSTANCE_ID, AppHostingTarget.VERCEL, "https://x.test");
        verifyNoMoreInteractions(appInstanceFacade);
    }

    @Test
    void testEnableAppInstanceDelegates() {
        when(appInstanceFacade.enableAppInstance(APP_INSTANCE_ID, true))
            .thenReturn(appInstanceDto(APP_INSTANCE_ID));

        assertThat(controller.enableAppInstance(APP_INSTANCE_ID, true)
            .enabled()).isTrue();

        verify(appInstanceFacade).enableAppInstance(APP_INSTANCE_ID, true);
    }

    @Test
    void testDeleteDormantAppDelegatesAndReturnsTrue() {
        assertThat(controller.deleteDormantApp(APP_INSTANCE_ID)).isTrue();

        verify(appInstanceFacade).deleteAppInstance(APP_INSTANCE_ID);
    }

    @Test
    void testRotateAppInstanceSecretKeyReturnsTheNewKeyInOneCall() {
        when(appInstanceFacade.rotateSecretKey(APP_INSTANCE_ID))
            .thenReturn(new AppSecretKeyDTO(appInstanceDto(APP_INSTANCE_ID), "rotated"));

        assertThat(controller.rotateAppInstanceSecretKey(APP_INSTANCE_ID)
            .secretKey()).isEqualTo("rotated");

    }

    @Test
    void testAppBindingsDelegatesAndCarriesTheInstanceId() {
        when(appInstanceFacade.getBindings(APP_INSTANCE_ID)).thenReturn(List.of(bindingDto()));

        assertThat(controller.appBindings(APP_INSTANCE_ID)).containsExactly(
            new AppBindingResponse(
                1L, APP_INSTANCE_ID, "sales_slack", 9L, "Slack", "slack", 1, 2, List.of("a"), List.of("t"), true,
                List.of("GET")));
    }

    @Test
    void testAppBindingsKeepsANullComponentVersion() {
        when(appInstanceFacade.getBindings(APP_INSTANCE_ID)).thenReturn(
            List.of(
                new AppBindingDTO(
                    1L, APP_INSTANCE_ID, "legacy", 9L, "Legacy", "deleted-component", 1, null, List.of("a"),
                    List.of("t"), false, List.of())));

        assertThat(controller.appBindings(APP_INSTANCE_ID)).extracting(AppBindingResponse::componentVersion)
            .containsOnlyNulls();
    }

    @Test
    void testAppBindableConnectionsDelegatesToFacade() {
        when(appInstanceFacade.getBindableConnections(APP_INSTANCE_ID, null))
            .thenReturn(List.of(new AppBindableConnectionDTO(9L, "Slack", "slack", 1, 2, true)));

        assertThat(controller.appBindableConnections(APP_INSTANCE_ID)).containsExactly(
            new AppBindableConnectionResponse(9L, "Slack", "slack", 1, 2));
    }

    private static AppInstanceDTO appInstanceDto(long id) {
        return new AppInstanceDTO(
            id, "instance-uuid-" + id,
            new AppInstanceDTO.AppSummary(APP_ID, "Sales", null, null, false, AppStatus.ACTIVE), 7L,
            Environment.PRODUCTION, "Production", 3L, 31L, true, true, 1, ResourceVisibility.WORKSPACE,
            AppHostingTarget.VERCEL, "https://x.test", "hint", null, AppUserAuthMode.REQUIRED,
            Map.of("country", "HR"), null, 9L, Map.of("projectId", "prj_1"), "alice", CREATED_DATE, "bob",
            CREATED_DATE, 0);
    }

    private static AppBindingDTO bindingDto() {
        return new AppBindingDTO(
            1L, APP_INSTANCE_ID, "sales_slack", 9L, "Slack", "slack", 1, 2, List.of("a"), List.of("t"), true,
            List.of("GET"));
    }
}
