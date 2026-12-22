/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.ByteChefAppTableQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppReach;
import com.bytechef.ee.automation.app.reach.AppReach.TableReach;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ByteChefAppTableExecutionFacadeTest {

    private final StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testCallIsRefusedWithoutTheDataTableModule() {
        AppInstance appInstance = mock(AppInstance.class);

        when(appInstance.getAppId()).thenReturn(1L);
        when(appInstance.getId()).thenReturn(2L);
        when(appInstance.getHostingTarget()).thenReturn(AppHostingTarget.BYTECHEF);
        when(appInstance.isEnabled()).thenReturn(true);
        when(appInstance.isInVersion()).thenReturn(true);
        when(appInstance.isProjectDeploymentEnabled()).thenReturn(true);

        App app = mock(App.class);

        when(app.getStatus()).thenReturn(AppStatus.ACTIVE);

        TableNeed tableNeed = new TableNeed(
            "requests", Map.of(), Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());

        AppReach appReach = new AppReach(
            List.of(), List.of(), List.of(new TableReach(1L, "requests", tableNeed, 5L)), List.of());

        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppReachResolver appReachResolver = mock(AppReachResolver.class);
        AppService appService = mock(AppService.class);
        ExternalInvocationRecorder externalInvocationRecorder = mock(ExternalInvocationRecorder.class);

        when(appReachResolver.getReach(appInstance)).thenReturn(appReach);
        when(appInstanceService.getAppInstance(2L)).thenReturn(appInstance);
        when(appService.getApp(1L)).thenReturn(app);

        ObjectProvider<DataTableRowFacade> dataTableRowFacadeProvider = beanFactory.getBeanProvider(
            DataTableRowFacade.class);
        ObjectProvider<DataTableRowService> dataTableRowServiceProvider = beanFactory.getBeanProvider(
            DataTableRowService.class);
        ObjectProvider<DataTableService> dataTableServiceProvider = beanFactory.getBeanProvider(
            DataTableService.class);

        ByteChefAppTableExecutionFacade byteChefAppTableExecutionFacade = new ByteChefAppTableExecutionFacadeImpl(
            appInstanceService, appReachResolver, appService, dataTableRowFacadeProvider,
            dataTableRowServiceProvider, dataTableServiceProvider, externalInvocationRecorder,
            mock(PlatformTransactionManager.class));

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(
            new TestingAuthenticationToken(
                new AppPrincipal("public", 1L, 2L, 3L, Environment.PRODUCTION, new AppUser(4L, "user")), null));

        assertThatThrownBy(
            () -> byteChefAppTableExecutionFacade.list("requests", new ByteChefAppTableQueryDTO(null, null, 10, 0)))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AppErrorType.APP_DATA_TABLE_UNAVAILABLE.getErrorKey());

        verify(externalInvocationRecorder).record(any());
    }
}
