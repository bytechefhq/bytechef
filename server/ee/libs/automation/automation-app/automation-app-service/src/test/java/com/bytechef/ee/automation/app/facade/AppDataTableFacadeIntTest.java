/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppServerSetValue;
import com.bytechef.ee.automation.app.domain.AppServerSetValueType;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.repository.AppRepository;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppInstanceService.CreatedAppInstance;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppDataTableFacadeIntTest {

    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final String TENANT_ID = "public";
    private static final long WORKSPACE_ID = 1L;

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppDataTableFacade appDataTableFacade;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppService appService;

    @Autowired
    private DataTableService dataTableService;

    private long appInstanceId;
    private final List<Long> createdDataTableIds = new ArrayList<>();
    private long requestsTableId;
    private int tableCounter;

    @BeforeEach
    void beforeEach() {
        appInstanceId = createAppInstance("requests-app", AppHostingTarget.BYTECHEF);

        requestsTableId = createDataTable(
            WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("amount", ColumnType.NUMBER), new ColumnSpec("quantity", ColumnType.INTEGER),
            new ColumnSpec("due", ColumnType.DATE), new ColumnSpec("created_at", ColumnType.DATE_TIME),
            new ColumnSpec("approved", ColumnType.BOOLEAN), new ColumnSpec("requester", ColumnType.STRING),
            new ColumnSpec("status", ColumnType.STRING));
    }

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();

        for (int index = createdDataTableIds.size() - 1; index >= 0; index--) {
            long dataTableId = createdDataTableIds.get(index);

            dataTableService.dropTable(dataTableId, Environment.PRODUCTION.ordinal());
            dataTableService.dropTable(dataTableId, getEnvironmentId());
        }

        createdDataTableIds.clear();

        Mockito.reset(appAuditPublisher);
    }

    @Test
    void testBindStoresTheBindingAndGetBindingsReturnsIt() {
        AppDataTableBindingDTO binding = new AppDataTableBindingDTO(
            "requests", requestsTableId, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE), "requester",
            List.of("title", "amount"),
            Map.of(
                "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"),
                "created_at", new AppServerSetValue(AppServerSetValueType.NOW, null)));

        AppDataTableBindingDTO bound = appDataTableFacade.bind(appInstanceId, binding);

        assertThat(bound).isEqualTo(binding);
        assertThat(appDataTableFacade.getBindings(appInstanceId)).containsExactly(binding);
        assertThat(appDataTableService.getBindings(appInstanceId)).hasSize(1);

        verify(appAuditPublisher).publish(
            eq(AppAuditEvent.APP_DATA_TABLE_BOUND), anyLong(),
            eq(Map.of("appInstanceId", appInstanceId, "key", "requests", "dataTableId", requestsTableId)));
    }

    @Test
    void testBindReplacesTheBindingUnderTheSameKey() {
        appDataTableFacade.bind(appInstanceId, readBinding("requests", requestsTableId));

        long otherTableId =
            createDataTable(WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("name", ColumnType.STRING));

        AppDataTableBindingDTO replacement = new AppDataTableBindingDTO(
            "requests", otherTableId, Set.of(AppDataTableOperation.DELETE), null, List.of(), Map.of());

        assertThat(appDataTableFacade.bind(appInstanceId, replacement)).isEqualTo(replacement);
        assertThat(appDataTableFacade.getBindings(appInstanceId)).containsExactly(replacement);

        verify(appAuditPublisher).publish(
            eq(AppAuditEvent.APP_DATA_TABLE_BOUND), anyLong(),
            eq(Map.of(
                "appInstanceId", appInstanceId, "key", "requests", "dataTableId", otherTableId,
                "previousDataTableId", requestsTableId)));
    }

    @Test
    void testBindMatchesColumnNamesTheWayTheDataTableModuleDoes() {
        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "requests", requestsTableId, Set.of(AppDataTableOperation.READ, AppDataTableOperation.CREATE),
                "REQUESTER", List.of("Title", "AMOUNT"),
                Map.of("Status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"))));

        assertThat(bound.ownerColumn()).isEqualTo("requester");
        assertThat(bound.writableColumns()).containsExactly("title", "amount");
        assertThat(bound.serverSetValues()).containsOnlyKeys("status");
    }

    @Test
    void testBindRefusesTableWithLinkColumn() {
        long targetTableId =
            createDataTable(WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("name", ColumnType.STRING));
        long linkingTableId = createDataTable(
            WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetTableId, LinkDeleteRule.BLOCK, null)));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", linkingTableId)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesTableTargetedByLinkColumn() {
        long targetTableId =
            createDataTable(WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("name", ColumnType.STRING));

        createDataTable(
            WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("target", ColumnType.LINK, new LinkSpec(targetTableId, LinkDeleteRule.BLOCK, null)));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", targetTableId)),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesTableOfOtherWorkspace() {
        long otherWorkspaceTableId = createDataTable(
            OTHER_WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("title", ColumnType.STRING));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", otherWorkspaceTableId)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    @Test
    void testBindRefusesTableThatDoesNotExistTheSameWayAsTableOfOtherWorkspace() {
        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", 987654L)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    @Test
    void testBindRefusesTableMissingInTheEnvironmentOfTheInstance() {
        long productionTableId = createDataTable(
            WORKSPACE_ID, Environment.PRODUCTION.ordinal(), new ColumnSpec("title", ColumnType.STRING));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", productionTableId)),
            AppErrorType.APP_DATA_TABLE_NOT_FOUND);
    }

    @Test
    void testBindRefusesNoOperations() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO("requests", requestsTableId, Set.of(), null, List.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesUnknownWritableColumn() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("missing"),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesDuplicateWritableColumns() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null,
                    List.of("title", "TITLE"), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesOwnerColumnAsWritable() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), "requester",
                    List.of("title", "Requester"), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesUnknownOwnerColumn() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.READ), "missing", List.of(), Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesServerSetValueOnWritableColumn() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("status"),
                    Map.of("status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Approved")))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesServerSetValueOnOwnerColumn() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), "requester", List.of(),
                    Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesServerSetValueOnUnknownColumn() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                    Map.of("missing", new AppServerSetValue(AppServerSetValueType.CONSTANT, "x")))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesServerSetValuesNamingTheSameColumnTwice() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                    Map.of(
                        "status", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting"),
                        "STATUS", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Approved")))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "id", "ID", "external_id"
    })
    void testBindRefusesBuiltInColumnAsWritable(String columnName) {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(columnName),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "id", "external_id"
    })
    void testBindRefusesBuiltInColumnAsOwner(String columnName) {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.READ), columnName, List.of(),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "id", "external_id"
    })
    void testBindRefusesBuiltInColumnAsServerSet(String columnName) {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                    Map.of(columnName, new AppServerSetValue(AppServerSetValueType.CONSTANT, "x")))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @ParameterizedTest
    @MethodSource("serverSetValuesTheColumnTypeCannotHold")
    void testBindRefusesServerSetValueTheColumnTypeCannotHold(String columnName, AppServerSetValue serverSetValue) {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                    Map.of(columnName, serverSetValue))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @ParameterizedTest
    @MethodSource("serverSetValuesTheColumnTypeCanHold")
    void testBindAcceptsServerSetValueTheColumnTypeCanHold(String columnName, AppServerSetValue serverSetValue) {
        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                Map.of(columnName, serverSetValue)));

        assertThat(bound.serverSetValues()).containsExactly(Map.entry(columnName, serverSetValue));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "quantity", "approved", "due", "created_at"
    })
    void testBindRefusesOwnerColumnWhoseTypeCannotHoldAUserId(String columnName) {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.READ), columnName, List.of(),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindAcceptsOwnerColumnOfNumberType() {
        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "requests", requestsTableId, Set.of(AppDataTableOperation.READ), "amount", List.of(), Map.of()));

        assertThat(bound.ownerColumn()).isEqualTo("amount");
    }

    @Test
    void testBindRefusesNonByteChefInstance() {
        long selfHostedInstanceId = createAppInstance("self-hosted-app", AppHostingTarget.SELF_HOSTED);

        assertRefused(
            () -> appDataTableFacade.bind(selfHostedInstanceId, readBinding("requests", requestsTableId)),
            AppErrorType.BYTECHEF_HOSTING_NOT_ALLOWED);

        assertThat(appDataTableService.getBindings(selfHostedInstanceId)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Environment.class, names = "DEVELOPMENT", mode = EnumSource.Mode.EXCLUDE)
    void testBindingChangesAreRefusedOutsideDevelopment(Environment environment) {
        long promotedInstanceId = createAppInstance("promoted-app", AppHostingTarget.BYTECHEF, environment);
        long dataTableId = createDataTable(
            WORKSPACE_ID, environment.ordinal(), new ColumnSpec("title", ColumnType.STRING));

        AppDataTableBindingDTO binding = readBinding("requests", dataTableId);

        assertRefused(
            () -> appDataTableFacade.bind(promotedInstanceId, binding), AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);

        appDataTableService.bind(promotedInstanceId, binding);

        assertRefused(
            () -> appDataTableFacade.bind(
                promotedInstanceId,
                new AppDataTableBindingDTO(
                    "requests", dataTableId, Set.of(AppDataTableOperation.DELETE), null, List.of(), Map.of())),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
        assertRefused(
            () -> appDataTableFacade.unbind(promotedInstanceId, "requests"),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);

        assertThat(appDataTableFacade.getBindings(promotedInstanceId)).containsExactly(binding);

        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DATA_TABLE_BOUND), anyLong(), any());
        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DATA_TABLE_UNBOUND), anyLong(), any());

        if (environment != Environment.PRODUCTION) {
            dataTableService.dropTable(dataTableId, environment.ordinal());
        }
    }

    @Test
    void testBindRefusesTerminatedInstance() {
        appInstanceService.updateStatus(appInstanceId, AppInstanceStatus.TERMINATED);

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("requests", requestsTableId)),
            AppErrorType.APP_INSTANCE_TERMINATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "Requests", "1requests", "re quests"
    })
    void testBindRefusesInvalidKey(String key) {
        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding(key, requestsTableId)),
            AppErrorType.APP_BINDING_KEY_INVALID);
    }

    @Test
    void testBindRefusesKeyThatCollidesWithAnotherKeyAfterNormalisation() {
        appDataTableFacade.bind(appInstanceId, readBinding("my-requests", requestsTableId));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, readBinding("my_requests", requestsTableId)),
            AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
    }

    @Test
    void testRefusedBindStoresAndAuditsNothing() {
        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "requests", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("missing"),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);

        assertThat(appDataTableService.getBindings(appInstanceId)).isEmpty();

        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DATA_TABLE_BOUND), anyLong(), any());
    }

    @Test
    void testUnbindRemovesTheBinding() {
        appDataTableFacade.bind(appInstanceId, readBinding("requests", requestsTableId));
        appDataTableFacade.bind(appInstanceId, readBinding("archive", requestsTableId));

        appDataTableFacade.unbind(appInstanceId, "requests");

        assertThat(appDataTableFacade.getBindings(appInstanceId)).extracting(AppDataTableBindingDTO::key)
            .containsExactly("archive");

        verify(appAuditPublisher).publish(
            eq(AppAuditEvent.APP_DATA_TABLE_UNBOUND), anyLong(),
            eq(Map.of("appInstanceId", appInstanceId, "key", "requests")));
    }

    @Test
    void testUnbindUnknownKeyChangesAndAuditsNothing() {
        appDataTableFacade.bind(appInstanceId, readBinding("requests", requestsTableId));

        appDataTableFacade.unbind(appInstanceId, "missing");

        assertThat(appDataTableFacade.getBindings(appInstanceId)).hasSize(1);

        verify(appAuditPublisher, never()).publish(eq(AppAuditEvent.APP_DATA_TABLE_UNBOUND), anyLong(), any());
    }

    @Test
    void testGetBindingsReturnsOnlyTheBindingsOfTheInstance() {
        long otherInstanceId = createAppInstance("other-app", AppHostingTarget.BYTECHEF);

        appDataTableFacade.bind(appInstanceId, readBinding("requests", requestsTableId));
        appDataTableFacade.bind(otherInstanceId, readBinding("archive", requestsTableId));

        assertThat(appDataTableFacade.getBindings(appInstanceId)).extracting(AppDataTableBindingDTO::key)
            .containsExactly("requests");
    }

    @Test
    void testBindRefusesWritingTheOwnerColumnOfAnotherBindingOfTheTable() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("Requester"),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesServerSettingTheOwnerColumnOfAnotherBindingOfTheTable() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                    Map.of("requester", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)))),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesOwnerColumnThatAnotherBindingOfTheTableWrites() {
        appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"),
                Map.of()));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "REQUESTER")),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindRefusesOwnerColumnThatAnotherBindingOfTheTableServerSets() {
        appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of(),
                Map.of("requester", new AppServerSetValue(AppServerSetValueType.CONSTANT, "someone"))));

        assertRefused(
            () -> appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester")),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    @Test
    void testBindAllowsAnotherBindingOfTheTableWithoutOwnerColumn() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("title"), Map.of()));

        assertThat(bound.key()).isEqualTo("others");
        assertThat(appDataTableFacade.getBindings(appInstanceId)).hasSize(2);
    }

    @Test
    void testBindAllowsAnotherBindingOfAnotherTableToUseTheColumnName() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        long otherTableId = createDataTable(
            WORKSPACE_ID, getEnvironmentId(), new ColumnSpec("requester", ColumnType.STRING));

        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "others", otherTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"), Map.of()));

        assertThat(bound.writableColumns()).containsExactly("requester");
    }

    @Test
    void testBindAllowsTheOwnerColumnOfAnotherInstanceToBeWritten() {
        long otherInstanceId = createAppInstance("other-app", AppHostingTarget.BYTECHEF);

        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        AppDataTableBindingDTO bound = appDataTableFacade.bind(
            otherInstanceId,
            new AppDataTableBindingDTO(
                "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"),
                Map.of()));

        assertThat(bound.writableColumns()).containsExactly("requester");
    }

    @Test
    void testRebindingTheSameKeyComparesOnlyWithTheOtherKeys() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));

        AppDataTableBindingDTO rebound = appDataTableFacade.bind(
            appInstanceId,
            new AppDataTableBindingDTO(
                "mine", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"),
                Map.of()));

        assertThat(rebound.ownerColumn()).isNull();
        assertThat(rebound.writableColumns()).containsExactly("requester");
    }

    @Test
    void testRebindingTheSameKeyStillRefusesTheOwnerColumnOfAnotherKey() {
        appDataTableFacade.bind(appInstanceId, ownerBinding("mine", "requester"));
        appDataTableFacade.bind(appInstanceId, readBinding("others", requestsTableId));

        assertRefused(
            () -> appDataTableFacade.bind(
                appInstanceId,
                new AppDataTableBindingDTO(
                    "others", requestsTableId, Set.of(AppDataTableOperation.CREATE), null, List.of("requester"),
                    Map.of())),
            AppErrorType.APP_DATA_TABLE_BINDING_INVALID);
    }

    private static Stream<Arguments> serverSetValuesTheColumnTypeCannotHold() {
        return Stream.of(
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, "abc")),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CONSTANT, "maybe")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "not a date")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-02-30")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-2-30")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-02-30 10:00")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "12345")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-02-30 10:00:00")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "not a time")),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, "NaN-ish")),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CONSTANT, null)),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.NOW, "2026-01-01")),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CALLER_ID, "7")),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 2147483648L)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, -2147483649L)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 5000000000L)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, "5000000000")),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, 1e40)),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, "1e40")),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, Double.NaN)),
            Arguments.of(
                "amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, "100000000000000000000000000000")),
            Arguments.of(
                "amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, "-100000000000000000000000000000")),
            Arguments.of(
                "amount",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "99999999999999999999999999999.9999999999")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "253402300800000")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "9223372036854775807")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "-62135596800001")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "253402300800000")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "9223372036854775807")));
    }

    private static Stream<Arguments> serverSetValuesTheColumnTypeCanHold() {
        return Stream.of(
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CONSTANT, "Waiting")),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CONSTANT, 12.5)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 3)),
            Arguments.of("approved", new AppServerSetValue(AppServerSetValueType.CONSTANT, false)),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-12-31")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-2-3")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "1767225600000")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-12-31 10:15")),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2026-12-31T10:15:30Z")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("created_at", new AppServerSetValue(AppServerSetValueType.NOW, null)),
            Arguments.of("title", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("amount", new AppServerSetValue(AppServerSetValueType.CALLER_ID, null)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, 2147483647)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, -2147483648)),
            Arguments.of("quantity", new AppServerSetValue(AppServerSetValueType.CONSTANT, "2147483647")),
            Arguments.of(
                "amount",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "99999999999999999999999999999.999999999")),
            Arguments.of(
                "amount",
                new AppServerSetValue(AppServerSetValueType.CONSTANT, "-99999999999999999999999999999.999999999")),
            Arguments.of("due", new AppServerSetValue(AppServerSetValueType.CONSTANT, "9999-12-31")),
            Arguments.of(
                "created_at", new AppServerSetValue(AppServerSetValueType.CONSTANT, "9999-12-31T23:59:59Z")));
    }

    private static void assertRefused(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(appErrorType.getErrorKey());
    }

    private AppDataTableBindingDTO ownerBinding(String key, String ownerColumn) {
        return new AppDataTableBindingDTO(
            key, requestsTableId, Set.of(AppDataTableOperation.READ), ownerColumn, List.of(), Map.of());
    }

    private static AppDataTableBindingDTO readBinding(String key, long dataTableId) {
        return new AppDataTableBindingDTO(
            key, dataTableId, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());
    }

    private long createAppInstance(String name, AppHostingTarget hostingTarget) {
        return createAppInstance(name, hostingTarget, Environment.DEVELOPMENT);
    }

    private long createAppInstance(String name, AppHostingTarget hostingTarget, Environment environment) {
        App app = new App();

        app.setName(name);
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(WORKSPACE_ID);

        App createdApp = appService.create(app);

        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(Objects.requireNonNull(createdApp.getId()));
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(hostingTarget);
        appInstance.setName("Requests");
        appInstance.setOwnerUserId(1L);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        CreatedAppInstance createdAppInstance = TenantContext.callWithTenantId(
            TENANT_ID, () -> appInstanceService.create(appInstance));

        AppInstance createdInstance = createdAppInstance.appInstance();

        return Objects.requireNonNull(createdInstance.getId());
    }

    private long createDataTable(@Nullable Long workspaceId, int environmentId, ColumnSpec... columnSpecs) {
        long dataTableId = dataTableService.createTable(
            workspaceId, "app_table_" + (++tableCounter), null, List.of(columnSpecs), environmentId);

        createdDataTableIds.add(dataTableId);

        return dataTableId;
    }

    private int getEnvironmentId() {
        return Environment.DEVELOPMENT.ordinal();
    }
}
