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
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppStatus;
import com.bytechef.ee.automation.app.dto.ByteChefAppTableQueryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import java.util.Optional;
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
        when(appInstance.getStatus()).thenReturn(AppInstanceStatus.ACTIVE);

        App app = mock(App.class);

        when(app.getStatus()).thenReturn(AppStatus.ACTIVE);

        AppDataTable binding = mock(AppDataTable.class);

        when(binding.allows(AppDataTableOperation.READ)).thenReturn(true);
        when(binding.getKey()).thenReturn("requests");

        AppDataTableService appDataTableService = mock(AppDataTableService.class);
        AppInstanceService appInstanceService = mock(AppInstanceService.class);
        AppService appService = mock(AppService.class);
        ExternalInvocationRecorder externalInvocationRecorder = mock(ExternalInvocationRecorder.class);

        when(appDataTableService.fetchBinding(2L, "requests")).thenReturn(Optional.of(binding));
        when(appInstanceService.getAppInstance(2L)).thenReturn(appInstance);
        when(appService.getApp(1L)).thenReturn(app);

        ObjectProvider<DataTableRowFacade> dataTableRowFacadeProvider = beanFactory.getBeanProvider(
            DataTableRowFacade.class);
        ObjectProvider<DataTableRowService> dataTableRowServiceProvider = beanFactory.getBeanProvider(
            DataTableRowService.class);
        ObjectProvider<DataTableService> dataTableServiceProvider = beanFactory.getBeanProvider(
            DataTableService.class);

        ByteChefAppTableExecutionFacade byteChefAppTableExecutionFacade = new ByteChefAppTableExecutionFacadeImpl(
            appDataTableService, appInstanceService, appService, dataTableRowFacadeProvider,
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
