/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.mockito.Mockito.verify;

import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.app.AppTestFixture;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.facade.AppTableTestHelper.CommittedDataTableWebhookEvents;
import com.bytechef.ee.automation.app.reach.AppReachResolver;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.security.AppPrincipal;
import com.bytechef.ee.automation.app.security.AppUser;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.execution.facade.DataTableRowFacade;
import com.bytechef.platform.data.table.execution.service.DataTableRowService;
import com.bytechef.platform.external.invocation.ExternalInvocationEvent;
import com.bytechef.platform.external.invocation.ExternalInvocationRecorder;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import({
    PostgreSQLContainerConfiguration.class,
    CommittedDataTableWebhookEvents.class
})
abstract class AppTableIntTestSupport {

    static final int ENVIRONMENT_ID = Environment.PRODUCTION.ordinal();
    static final int OTHER_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    static final String TENANT_ID = "public";
    static final long USER_A_ID = 41L;
    static final long USER_B_ID = 42L;
    static final long WORKSPACE_ID = 1L;

    @Autowired
    AppDataTableService appDataTableService;

    @Autowired
    AppDeploymentService appDeploymentService;

    @Autowired
    AppInstanceService appInstanceService;

    @Autowired
    ApplicationProperties applicationProperties;

    @MockitoSpyBean
    AppReachResolver appReachResolver;

    @Autowired
    AppRepository appRepository;

    @Autowired
    AppService appService;

    @Autowired
    AppVersionService appVersionService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    AppTableExecutionFacade appTableExecutionFacade;

    @Autowired
    CommittedDataTableWebhookEvents committedDataTableWebhookEvents;

    @MockitoSpyBean
    DataTableRowFacade dataTableRowFacade;

    @MockitoSpyBean
    DataTableRowService dataTableRowService;

    @Autowired
    DataTableService dataTableService;

    @Autowired
    ExternalInvocationRecorder externalInvocationRecorder;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    PlatformTransactionManager platformTransactionManager;

    long appInstanceId;
    final List<Long> createdDataTableIds = new ArrayList<>();
    int tableCounter;

    @AfterEach
    void afterEachTable() {
        SecurityContextHolder.clearContext();

        setMaxSizeBytes(0);

        appRepository.deleteAll();

        for (int index = createdDataTableIds.size() - 1; index >= 0; index--) {
            dataTableService.dropTable(createdDataTableIds.get(index), ENVIRONMENT_ID);
        }

        createdDataTableIds.clear();

        Mockito.reset(dataTableRowFacade, dataTableRowService, externalInvocationRecorder);
    }

    void authenticateAs(long instanceId, @Nullable Long userId) {
        AppInstance appInstance = appInstanceService.getAppInstance(instanceId);

        AppUser appUser = userId == null ? null : new AppUser(userId, "user" + userId);

        AppPrincipal appPrincipal = new AppPrincipal(
            TENANT_ID, appInstance.getAppId(), instanceId, WORKSPACE_ID, Environment.PRODUCTION, appUser);

        SecurityContext securityContext = SecurityContextHolder.getContext();

        securityContext.setAuthentication(new TestingAuthenticationToken(appPrincipal, null));
    }

    List<ExternalInvocationEvent> captureRecordedEvents() {
        ArgumentCaptor<ExternalInvocationEvent> eventCaptor = ArgumentCaptor.forClass(ExternalInvocationEvent.class);

        verify(externalInvocationRecorder, Mockito.atLeastOnce()).record(eventCaptor.capture());

        return eventCaptor.getAllValues();
    }

    AppDataTable confirmTable(long targetAppInstanceId, AppDataTableBindingDTO binding) {
        DataTableInfo dataTableInfo = dataTableService.fetchDataTableInfo(binding.dataTableId(), ENVIRONMENT_ID)
            .orElseThrow();

        Map<String, ColumnType> columns = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columns.put(columnSpec.name(), columnSpec.type());
        }

        return confirmTable(targetAppInstanceId, binding, columns);
    }

    AppDataTable confirmTable(
        long targetAppInstanceId, AppDataTableBindingDTO binding, Map<String, ColumnType> columns) {

        AppDataTable appDataTable = AppTestFixture.confirmTable(
            appDataTableService, targetAppInstanceId, binding, columns);

        newAppTestFixture().nameConfirmedNeeds(targetAppInstanceId);

        return appDataTable;
    }

    long createDataTable(long workspaceId, ColumnSpec... columnSpecs) {
        long dataTableId = dataTableService.createTable(
            workspaceId, "app_call_table_" + (++tableCounter), null, List.of(columnSpecs), ENVIRONMENT_ID);

        createdDataTableIds.add(dataTableId);

        return dataTableId;
    }

    long insertAppInstance(String name, AppHostingTarget hostingTarget) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(1L);
        app.setProjectId(WORKSPACE_ID);

        App createdApp = appService.create(app);

        AppTestFixture appTestFixture = newAppTestFixture();

        AppInstance createdInstance = appTestFixture.insertAppInstance(
            Objects.requireNonNull(createdApp.getId()), Environment.PRODUCTION, hostingTarget);

        return Objects.requireNonNull(createdInstance.getId());
    }

    AppTestFixture newAppTestFixture() {
        return new AppTestFixture(appInstanceService, appService, appVersionService, jdbcTemplate);
    }

    void setMaxSizeBytes(long maxSizeBytes) {
        ApplicationProperties.DataTable dataTable = applicationProperties.getDataTable();

        dataTable.setMaxSizeBytes(maxSizeBytes);
    }
}
