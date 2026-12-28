/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.dto.AppContextDTO;
import com.bytechef.ee.automation.app.proxy.AppProxyExecutor;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUserTokenVerifier;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceUsageService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.platform.component.facade.ActionDefinitionFacade;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.platform.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppExecutionFacadeTest {

    private static final long APP_ID = 1L;
    private static final long APP_INSTANCE_ID = 2L;
    private static final long WORKSPACE_ID = 3L;

    private AppExecutionFacade appExecutionFacade;
    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

    @BeforeEach
    void beforeEach() {
        App app = mock(App.class);
        AppInstance appInstance = mock(AppInstance.class);

        when(app.getId()).thenReturn(APP_ID);
        when(app.getName()).thenReturn("crm");
        when(app.getStatus()).thenReturn(AppStatus.ACTIVE);
        when(appInstance.getAppId()).thenReturn(APP_ID);
        when(appInstance.getEnvironment()).thenReturn(Environment.PRODUCTION);
        when(appInstance.getId()).thenReturn(APP_INSTANCE_ID);
        when(appInstance.getName()).thenReturn("Production");
        when(appInstance.getUserAuthMode()).thenReturn(AppUserAuthMode.NONE);
        when(appInstance.getWorkspaceId()).thenReturn(WORKSPACE_ID);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);

        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppService appService = mock(AppService.class);

        when(appInstanceService.getAppInstance(APP_INSTANCE_ID)).thenReturn(appInstance);
        when(appService.getApp(APP_ID)).thenReturn(app);

        ApplicationProperties applicationProperties = new ApplicationProperties();

        ApplicationProperties.App appProperties = applicationProperties.getApp();

        ApplicationProperties.App.Execution execution = appProperties.getExecution();

        execution.setConcurrencyLimit(1);

        appExecutionFacade = new AppExecutionFacadeImpl(
            mock(ActionDefinitionFacade.class), appInstanceService, mock(AppInstanceUsageService.class),
            applicationProperties, mock(AppProxyExecutor.class), mock(AppReachResolver.class), appService,
            mock(AppUserTokenVerifier.class), beanFactory.getBeanProvider(AuthorizationServerSettings.class),
            mock(ClusterElementDefinitionFacade.class), mock(ClusterElementDefinitionService.class),
            mock(ComponentDefinitionService.class), mock(ConnectionService.class),
            beanFactory.getBeanProvider(DataTableFileFacade.class), mock(AsyncTaskExecutor.class),
            mock(PermissionService.class), mock(ExternalInvocationRecorder.class), mock(UserService.class),
            mock(WorkspaceConnectionService.class), mock(WorkspaceUserService.class));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new TestingAuthenticationToken(
                new AppPrincipal("public", APP_ID, APP_INSTANCE_ID, WORKSPACE_ID, Environment.PRODUCTION), null));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 0", "0, 0", "10485760, 10485760"
    })
    void testContextGivesTheSizeLimitOfFiles(long maxFileSizeBytes, long expectedMaxFileSizeBytes) {
        DataTableFileFacade dataTableFileFacade = mock(DataTableFileFacade.class);

        when(dataTableFileFacade.getMaxFileSizeBytes()).thenReturn(maxFileSizeBytes);

        beanFactory.addBean("dataTableFileFacade", dataTableFileFacade);

        AppContextDTO appContext = appExecutionFacade.getContext();

        assertThat(appContext.maxFileSizeBytes()).isEqualTo(expectedMaxFileSizeBytes);
    }

    @Test
    void testContextGivesNoSizeLimitOfFilesWithoutDataTableFiles() {
        AppContextDTO appContext = appExecutionFacade.getContext();

        assertThat(appContext.appId()).isEqualTo(APP_ID);
        assertThat(appContext.maxFileSizeBytes()).isZero();
    }
}
