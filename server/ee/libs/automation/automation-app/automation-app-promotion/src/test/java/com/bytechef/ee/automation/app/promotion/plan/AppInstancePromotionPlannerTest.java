/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.apiplatform.configuration.domain.ApiCollection;
import com.bytechef.ee.automation.apiplatform.configuration.service.ApiCollectionService;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedApiCollection;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.TranslatedWorkflow;
import com.bytechef.ee.automation.app.promotion.plan.AppBindingReferenceTranslator.VersionMismatch;
import com.bytechef.ee.automation.app.security.AppConnectionUsability;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.domain.Connection.CredentialStatus;
import com.bytechef.platform.connection.service.ConnectionService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AppInstancePromotionPlannerTest {

    private static final UUID COLLECTION_LINEAGE_UUID = UUID.fromString("6f1c2a52-6b8a-4c1e-9d8e-2f3b4a5c6d7e");
    private static final long SOURCE_ID = 1L;
    private static final long TARGET_ID = 2L;
    private static final UUID TARGET_DEPLOYMENT_UUID = UUID.fromString("0b9e4d3a-7c21-4f58-8a6e-1d2c3b4a5f60");
    private static final Environment TARGET_ENVIRONMENT = Environment.PRODUCTION;
    private static final long WORKSPACE_ID = 7L;

    @Mock
    private ApiCollectionService apiCollectionService;

    @Mock
    private AppApiCollectionService appApiCollectionService;

    @Mock
    private AppBindingReferenceTranslator appBindingReferenceTranslator;

    @Mock
    private AppConnectionService appConnectionService;

    @Mock
    private AppConnectionUsability appConnectionUsability;

    @Mock
    private AppWorkflowService appWorkflowService;

    @Mock
    private AppDataTableService appDataTableService;

    @Mock
    private ByteChefAppPromotionPreconditions byteChefAppPromotionPreconditions;

    @Mock
    private ConnectionService connectionService;

    @Mock
    private WorkspaceConnectionEnvironmentMapper workspaceConnectionEnvironmentMapper;

    private final Map<Long, Connection> connectionsById = new HashMap<>();
    private final Map<Long, List<AppConnection>> connectionBindingsByInstanceId = new HashMap<>();

    private AppInstancePromotionPlanner appInstancePromotionPlanner;
    private AppInstance source;
    private AppInstance target;

    @BeforeEach
    void beforeEach() {
        appInstancePromotionPlanner = new AppInstancePromotionPlanner(
            apiCollectionService, appApiCollectionService, appBindingReferenceTranslator, appConnectionService,
            appConnectionUsability, appDataTableService, appWorkflowService, byteChefAppPromotionPreconditions,
            connectionService, workspaceConnectionEnvironmentMapper);

        source = appInstance(SOURCE_ID, Environment.DEVELOPMENT, "Support desk");
        target = appInstance(TARGET_ID, TARGET_ENVIRONMENT, "Support desk");

        lenient().when(appConnectionService.getBindings(anyLong()))
            .thenAnswer(invocation -> connectionBindingsByInstanceId.getOrDefault(
                invocation.<Long>getArgument(0), List.of()));
        lenient().when(appWorkflowService.getBindings(anyLong()))
            .thenReturn(List.of());
        lenient().when(appApiCollectionService.getBindings(anyLong()))
            .thenReturn(List.of());
        lenient().when(connectionService.getConnections(anyList()))
            .thenAnswer(invocation -> {
                List<Long> connectionIds = invocation.getArgument(0);

                return connectionIds.stream()
                    .map(connectionsById::get)
                    .filter(connection -> connection != null)
                    .toList();
            });
        lenient().when(workspaceConnectionEnvironmentMapper.candidates(anyLong(), anyString(), anyInt(), any()))
            .thenReturn(List.of());
        lenient().when(workspaceConnectionEnvironmentMapper.suggest(anyLong(), anySet(), any()))
            .thenReturn(Map.of());
        lenient().when(appConnectionUsability.isBindableAndUsable(eq(WORKSPACE_ID), eq(TARGET_ENVIRONMENT), any()))
            .thenReturn(true);

        addConnection(10L, "Slack dev", "slack");
        addConnection(20L, "Slack prod", "slack");
        addConnection(22L, "Slack prod backup", "slack");

        lenient().when(workspaceConnectionEnvironmentMapper.candidates(WORKSPACE_ID, "slack", 1, TARGET_ENVIRONMENT))
            .thenReturn(
                List.of(
                    new PromotionConnectionCandidate(20L, "Slack prod"),
                    new PromotionConnectionCandidate(22L, "Slack prod backup")));
    }

    @Test
    void testNewBindingIsAWideningCreate() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of(10L, 20L));

        PlannedChange plannedChange = findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION, "slack");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.CREATE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.WIDENING);
        assertThat(promotionChange.destructive()).isTrue();
        assertThat(promotionChange.detail()).isEqualTo("Grants new access");
        assertThat(applyData(plannedChange)).containsEntry("targetConnectionId", 20L)
            .containsEntry("actionNames", List.of("sendMessage"));
        assertThat(plan.widenings()).contains(plannedChange);
    }

    @Test
    void testRemovedBindingIsANarrowingDelete() {
        bindConnection(target, 50L, "crm", 20L, List.of("read"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        PlannedChange plannedChange = findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION, "crm");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.DELETE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.NARROWING);
        assertThat(promotionChange.detail()).isEqualTo("Removes access");
        assertThat(promotionChange.destructive()).isTrue();
        assertThat(plan.deferred()).contains(plannedChange);
    }

    @Test
    void testAddedOperationIsItsOwnWideningKeyedByBindingAndOperation() {
        bindConnection(source, null, "slack", 10L, List.of("readChannel", "sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("readChannel"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).extracting(PromotionChange::assetType, PromotionChange::key,
            PromotionChange::kind)
            .containsExactly(
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, "slack#sendMessage", Kind.CREATE));

        PlannedChange plannedChange =
            findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, "slack#sendMessage");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.WIDENING);
        assertThat(promotionChange.detail()).isEqualTo("Grants new access");
        assertThat(applyData(plannedChange)).containsEntry("operationType", "ACTION")
            .containsEntry("operationName", "sendMessage")
            .containsEntry("targetConnectionId", 20L);
    }

    @Test
    void testActionAndToolOfTheSameNameAreDistinctChanges() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of("sendMessage"), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of(), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).extracting(PromotionChange::key)
            .containsExactlyInAnyOrder("slack#sendMessage", "slack#tool:sendMessage");
        assertThat(
            applyData(findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, "slack#tool:sendMessage")))
                .containsEntry("operationType", "TOOL");

        connectionBindingsByInstanceId.remove(SOURCE_ID);

        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan actionOnlyPlan = plan(target, 100L, Map.of());

        assertThat(plan.destructiveChangesHash()).isNotEqualTo(actionOnlyPlan.destructiveChangesHash());
    }

    @Test
    void testRemovedProxyMethodIsANarrowingKeyedByMethod() {
        bindConnection(source, null, "slack", 10L, List.of(), List.of(), true, List.of("GET"));
        bindConnection(target, 50L, "slack", 20L, List.of(), List.of(), true, List.of("GET", "DELETE"));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).hasSize(1);

        PlannedChange plannedChange =
            findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy:DELETE");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.DELETE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.NARROWING);
        assertThat(applyData(plannedChange)).containsEntry("proxyMethod", "DELETE");
    }

    @Test
    void testProxyTurnedOnIsAWidening() {
        bindConnection(source, null, "slack", 10L, List.of(), List.of(), true, List.of("GET"));
        bindConnection(target, 50L, "slack", 20L, List.of(), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).extracting(PromotionChange::assetType, PromotionChange::key,
            PromotionChange::kind)
            .containsExactlyInAnyOrder(
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy", Kind.CREATE),
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy:GET", Kind.CREATE));

        PlannedChange proxyChange = findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy");

        assertThat(proxyChange.changeClass()).isEqualTo(ChangeClass.WIDENING);
    }

    @Test
    void testProxyTurnedOffIsANarrowing() {
        bindConnection(source, null, "slack", 10L, List.of(), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of(), List.of(), true, List.of("GET", "POST"));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).extracting(PromotionChange::key, PromotionChange::kind)
            .containsExactlyInAnyOrder(
                tuple("slack#proxy", Kind.DELETE),
                tuple("slack#proxy:GET", Kind.DELETE),
                tuple("slack#proxy:POST", Kind.DELETE));
        assertThat(plan.deferred()).hasSize(3);
    }

    @Test
    void testConnectionRemapIsARetargetUpdate() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of(10L, 22L));

        assertThat(bindingChanges(plan)).hasSize(1);

        PlannedChange plannedChange = findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION, "slack");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.UPDATE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.RETARGET);
        assertThat(promotionChange.detail()).isEqualTo("Points at another connection");
        assertThat(applyData(plannedChange)).containsEntry("targetConnectionId", 22L)
            .containsEntry("previousConnectionId", 20L);
    }

    @Test
    void testMappingToAConnectionThatIsNotACandidateIsRefused() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        when(appConnectionUsability.isBindableAndUsable(eq(WORKSPACE_ID), eq(TARGET_ENVIRONMENT), any()))
            .thenAnswer(invocation -> {
                Connection connection = invocation.getArgument(2);

                return connection.getId() != 22L;
            });

        assertThatThrownBy(() -> plan(target, 100L, Map.of(10L, 22L)))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey());
    }

    @Test
    void testUnchangedTargetReportsOnlySyntheticChanges() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of("search"), true, List.of("GET"));
        bindConnection(target, 50L, "slack", 20L, List.of("sendMessage"), List.of("search"), true, List.of("GET"));
        bindIdenticalWorkflowsAndApiCollections();

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of(10L, 20L));

        assertThat(plan.promotionChanges()).extracting(PromotionChange::assetType, PromotionChange::key,
            PromotionChange::kind)
            .containsExactlyInAnyOrder(
                tuple(AppInstancePromotionPlanner.APP_VERSION, "100", Kind.UPDATE),
                tuple(
                    AppInstancePromotionPlanner.APP_INSTANCE_TARGET, String.valueOf(TARGET_ID), Kind.UPDATE));
        assertThat(plan.changes()).extracting(PlannedChange::changeClass)
            .containsOnly(ChangeClass.SYNTHETIC);
        assertThat(plan.promotionChanges()).allMatch(PromotionChange::destructive);
        assertThat(plan.warnings()).isEmpty();
    }

    @Test
    void testHashDiffersForAnotherVersion() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan firstPlan = plan(target, 100L, Map.of());
        AppInstancePromotionPlan secondPlan = plan(target, 101L, Map.of());

        assertThat(firstPlan.destructiveChangesHash()).isNotEqualTo(secondPlan.destructiveChangesHash());
        assertThat(firstPlan.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(firstPlan.promotionChanges()));
    }

    @Test
    void testHashDiffersForAnotherTarget() {
        AppInstance otherTarget = appInstance(3L, TARGET_ENVIRONMENT, "Support desk");

        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(otherTarget, 51L, "slack", 20L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan firstPlan = plan(target, 100L, Map.of());
        AppInstancePromotionPlan secondPlan = plan(otherTarget, 100L, Map.of());
        AppInstancePromotionPlan newTargetPlan = plan(null, 100L, Map.of(10L, 20L));

        assertThat(firstPlan.destructiveChangesHash()).isNotEqualTo(secondPlan.destructiveChangesHash());
        assertThat(firstPlan.destructiveChangesHash()).isNotEqualTo(newTargetPlan.destructiveChangesHash());
    }

    @Test
    void testHashDiffersWhenOneMoreOperationIsAdded() {
        bindConnection(target, 50L, "slack", 20L, List.of(), List.of(), false, List.of());
        bindConnection(source, null, "slack", 10L, List.of("read"), List.of(), false, List.of());

        AppInstancePromotionPlan readPlan = plan(target, 100L, Map.of());

        connectionBindingsByInstanceId.remove(SOURCE_ID);

        bindConnection(source, null, "slack", 10L, List.of("deleteAll", "read"), List.of(), false, List.of());

        AppInstancePromotionPlan readAndDeleteAllPlan = plan(target, 100L, Map.of());

        assertThat(readPlan.destructiveChangesHash()).isNotEqualTo(readAndDeleteAllPlan.destructiveChangesHash());
    }

    @Test
    void testHashDiffersForAnotherTargetConnection() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan prodPlan = plan(target, 100L, Map.of(10L, 20L));
        AppInstancePromotionPlan prodBackupPlan = plan(target, 100L, Map.of(10L, 22L));

        assertThat(prodPlan.promotionChanges()).isEqualTo(prodBackupPlan.promotionChanges());
        assertThat(prodPlan.destructiveChangesHash()).isNotEqualTo(prodBackupPlan.destructiveChangesHash());
    }

    @Test
    void testHashDiffersForAnotherRetargetConnection() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 30L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan prodPlan = plan(target, 100L, Map.of(10L, 20L));
        AppInstancePromotionPlan prodBackupPlan = plan(target, 100L, Map.of(10L, 22L));

        PlannedChange plannedChange = findChange(prodPlan, AppInstancePromotionPlanner.APP_CONNECTION, "slack");

        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.RETARGET);
        assertThat(prodPlan.promotionChanges()).isEqualTo(prodBackupPlan.promotionChanges());
        assertThat(prodPlan.destructiveChangesHash()).isNotEqualTo(prodBackupPlan.destructiveChangesHash());
    }

    @Test
    void testHashDiffersForAnotherWorkflowTarget() {
        UUID otherDeploymentUuid = UUID.fromString("9c8b7a6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d");
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppWorkflow targetWorkflow = workflow(60L, "createTicket", 402L, "workflow-uuid");

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid", null, null));

        AppInstancePromotionPlan createPlan = plan(target, 100L, Map.of());

        when(appWorkflowService.getBindings(TARGET_ID)).thenReturn(List.of(targetWorkflow));

        AppInstancePromotionPlan updatePlan = plan(target, 100L, Map.of());

        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(401L, otherDeploymentUuid, "workflow-uuid", null, null));

        AppInstancePromotionPlan otherUpdatePlan = plan(target, 100L, Map.of());

        when(appWorkflowService.getBindings(TARGET_ID)).thenReturn(List.of());

        AppInstancePromotionPlan otherCreatePlan = plan(target, 100L, Map.of());

        assertThat(createPlan.promotionChanges()).isEqualTo(otherCreatePlan.promotionChanges());
        assertThat(createPlan.destructiveChangesHash()).isNotEqualTo(otherCreatePlan.destructiveChangesHash());
        assertThat(updatePlan.promotionChanges()).isEqualTo(otherUpdatePlan.promotionChanges());
        assertThat(updatePlan.destructiveChangesHash()).isNotEqualTo(otherUpdatePlan.destructiveChangesHash());
    }

    @Test
    void testHashDiffersForAnotherTargetProjectVersion() {
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(
                new TranslatedWorkflow(
                    400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid",
                    new VersionMismatch(TARGET_DEPLOYMENT_UUID, "Tickets", 5, 3), null));

        AppInstancePromotionPlan versionThreePlan = plan(target, 100L, Map.of());

        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(
                new TranslatedWorkflow(
                    400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid",
                    new VersionMismatch(TARGET_DEPLOYMENT_UUID, "Tickets", 5, 4), null));

        AppInstancePromotionPlan versionFourPlan = plan(target, 100L, Map.of());

        assertThat(versionThreePlan.destructiveChangesHash())
            .isNotEqualTo(versionFourPlan.destructiveChangesHash());
    }

    @Test
    void testNewTargetPlansOnlyWideningsAndSynthetics() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of("search"), true, List.of("GET"));
        bindSourceWorkflowAndApiCollection();

        AppInstancePromotionPlan plan = plan(null, 100L, Map.of(10L, 20L));

        assertThat(plan.changes()).extracting(PlannedChange::changeClass)
            .containsOnly(ChangeClass.WIDENING, ChangeClass.SYNTHETIC);
        assertThat(plan.deferred()).isEmpty();
        assertThat(plan.promotionChanges()).extracting(PromotionChange::assetType, PromotionChange::key)
            .contains(
                tuple(AppInstancePromotionPlanner.APP_CONNECTION, "slack"),
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, "slack#sendMessage"),
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_OPERATION, "slack#tool:search"),
                tuple(AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy"),
                tuple(
                    AppInstancePromotionPlanner.APP_CONNECTION_PROXY, "slack#proxy:GET"),
                tuple(AppInstancePromotionPlanner.APP_WORKFLOW, "createTicket"),
                tuple(
                    AppInstancePromotionPlanner.APP_API_COLLECTION, COLLECTION_LINEAGE_UUID.toString()),
                tuple(AppInstancePromotionPlanner.APP_INSTANCE_TARGET, "new"));
    }

    @Test
    void testUnmappedConnectionSkipsItsBindingsWithAWarning() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).isEmpty();
        assertThat(plan.warnings()).singleElement()
            .asString()
            .contains("slack")
            .contains("Slack dev");
        assertThat(plan.unresolvedConnectionIds()).containsExactly(10L);
        assertThat(plan.connections()).extracting(PromotionConnectionMapping::sourceConnectionId)
            .containsExactly(10L);
    }

    @Test
    void testSuggestedConnectionIsUsedWithoutAMapping() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        when(workspaceConnectionEnvironmentMapper.suggest(eq(WORKSPACE_ID), anySet(), eq(TARGET_ENVIRONMENT)))
            .thenReturn(Map.of(10L, 20L));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(applyData(findChange(plan, AppInstancePromotionPlanner.APP_CONNECTION, "slack")))
            .containsEntry("targetConnectionId", 20L);

        List<PromotionConnectionMapping> connectionMappings = plan.connections();

        PromotionConnectionMapping connectionMapping = connectionMappings.getFirst();

        assertThat(connectionMapping.suggestedTargetConnectionId()).isEqualTo(20L);
        assertThat(connectionMapping.usedBy()).containsExactly("slack");
        assertThat(connectionMapping.targetCandidates()).extracting(PromotionConnectionCandidate::connectionId)
            .containsExactly(20L, 22L);
    }

    @Test
    void testSeveralTargetConnectionsOfOneSourceConnectionAreKeptWithoutASuggestion() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(source, null, "slackAlerts", 10L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("sendMessage"), List.of(), false, List.of());
        bindConnection(target, 51L, "slackAlerts", 22L, List.of("sendMessage"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        List<PromotionConnectionMapping> connectionMappings = plan.connections();

        PromotionConnectionMapping connectionMapping = connectionMappings.getFirst();

        assertThat(connectionMapping.suggestedTargetConnectionId()).isNull();
        assertThat(connectionMapping.existingTargetConnectionIds()).containsExactly(20L, 22L);
        assertThat(bindingChanges(plan)).isEmpty();
    }

    @Test
    void testSuggestionOutsideTheUsableCandidatesIsDropped() {
        bindConnection(source, null, "slack", 10L, List.of("sendMessage"), List.of(), false, List.of());

        when(workspaceConnectionEnvironmentMapper.suggest(eq(WORKSPACE_ID), anySet(), eq(TARGET_ENVIRONMENT)))
            .thenReturn(Map.of(10L, 20L));
        when(appConnectionUsability.isBindableAndUsable(eq(WORKSPACE_ID), eq(TARGET_ENVIRONMENT), any()))
            .thenAnswer(invocation -> {
                Connection connection = invocation.getArgument(2);

                return connection.getId() != 20L;
            });

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).isEmpty();
        assertThat(plan.unresolvedConnectionIds()).containsExactly(10L);

        List<PromotionConnectionMapping> connectionMappings = plan.connections();

        PromotionConnectionMapping connectionMapping = connectionMappings.getFirst();

        assertThat(connectionMapping.targetCandidates()).extracting(PromotionConnectionCandidate::connectionId)
            .containsExactly(22L);
    }

    @Test
    void testBindingIdAndVersionAreRecordedForDeferredChanges() {
        bindConnection(source, null, "slack", 10L, List.of("read"), List.of(), false, List.of());
        bindConnection(target, 50L, "slack", 20L, List.of("read", "deleteAll"), List.of(), false, List.of());

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of(10L, 22L));

        assertThat(plan.deferred()).hasSize(2)
            .allSatisfy(plannedChange -> {
                assertThat(plannedChange.bindingId()).isEqualTo(50L);
                assertThat(plannedChange.bindingVersion()).isEqualTo(4L);
            });
        assertThat(plan.deferred()).extracting(PlannedChange::change)
            .extracting(PromotionChange::key)
            .containsExactlyInAnyOrder("slack", "slack#deleteAll");
    }

    @Test
    void testWorkflowRetargetIsADeferredUpdate() {
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppWorkflow targetWorkflow = workflow(60L, "createTicket", 401L, "workflow-uuid");

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appWorkflowService.getBindings(TARGET_ID)).thenReturn(List.of(targetWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid", null, null));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        PlannedChange plannedChange = findChange(plan, AppInstancePromotionPlanner.APP_WORKFLOW, "createTicket");

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.UPDATE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.RETARGET);
        assertThat(promotionChange.detail()).isEqualTo("Points at another connection");
        assertThat(plannedChange.bindingId()).isEqualTo(60L);
        assertThat(plannedChange.bindingVersion()).isEqualTo(4L);
        assertThat(applyData(plannedChange)).containsEntry("targetProjectDeploymentId", 400L)
            .containsEntry("workflowUuid", "workflow-uuid");
    }

    @Test
    void testSkippedWorkflowWarnsAndKeepsTheTargetBinding() {
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppWorkflow targetWorkflow = workflow(60L, "createTicket", 401L, "workflow-uuid");

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appWorkflowService.getBindings(TARGET_ID)).thenReturn(List.of(targetWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(null, null, null, null, "promote the deployment first"));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).isEmpty();
        assertThat(plan.warnings()).containsExactly("promote the deployment first");
    }

    @Test
    void testVersionMismatchIsAnAcknowledgedUpdateKeyedByTheDeployment() {
        UUID deploymentUuid = UUID.randomUUID();
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppWorkflow otherSourceWorkflow = workflow(null, "closeTicket", 300L, "other-workflow-uuid");

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow, otherSourceWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(any(AppWorkflow.class), eq(WORKSPACE_ID),
            eq(TARGET_ENVIRONMENT)))
                .thenAnswer(invocation -> {
                    AppWorkflow appWorkflow = invocation.getArgument(0);

                    return new TranslatedWorkflow(
                        400L, deploymentUuid, appWorkflow.getWorkflowUuid(),
                        new VersionMismatch(deploymentUuid, "Tickets", 5, 3), null);
                });

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        PlannedChange plannedChange =
            findChange(plan, AppInstancePromotionPlanner.APP_WORKFLOW_VERSION, deploymentUuid.toString());

        PromotionChange promotionChange = plannedChange.change();

        assertThat(promotionChange.kind()).isEqualTo(Kind.UPDATE);
        assertThat(plannedChange.changeClass()).isEqualTo(ChangeClass.VERSION_MISMATCH);
        assertThat(promotionChange.detail()).isEqualTo("Tested against project version 5; Production runs version 3");
        assertThat(plan.promotionChanges()).filteredOn(
            change -> AppInstancePromotionPlanner.APP_WORKFLOW_VERSION.equals(change.assetType()))
            .hasSize(1);
    }

    @Test
    void testApiCollectionsAreMatchedByLineage() {
        UUID keptLineageUuid = UUID.randomUUID();
        UUID removedLineageUuid = UUID.randomUUID();
        AppApiCollection sourceApiCollection = apiCollectionBinding(null, 500L);
        AppApiCollection keptTargetApiCollection = apiCollectionBinding(70L, 600L);
        AppApiCollection removedTargetApiCollection = apiCollectionBinding(71L, 601L);

        when(appApiCollectionService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceApiCollection));
        when(appApiCollectionService.getBindings(TARGET_ID))
            .thenReturn(List.of(keptTargetApiCollection, removedTargetApiCollection));
        when(appBindingReferenceTranslator.translateApiCollection(
            sourceApiCollection, WORKSPACE_ID, TARGET_ENVIRONMENT))
                .thenReturn(new TranslatedApiCollection(keptLineageUuid, "Tickets API", 600L, null));
        when(apiCollectionService.fetchApiCollection(600L))
            .thenReturn(Optional.of(apiCollection(600L, keptLineageUuid, "Tickets API")));
        when(apiCollectionService.fetchApiCollection(601L))
            .thenReturn(Optional.of(apiCollection(601L, removedLineageUuid, "Legacy API")));

        AppInstancePromotionPlan plan = plan(target, 100L, Map.of());

        assertThat(bindingChanges(plan)).extracting(PromotionChange::assetType, PromotionChange::key,
            PromotionChange::kind)
            .containsExactly(
                tuple(
                    AppInstancePromotionPlanner.APP_API_COLLECTION, removedLineageUuid.toString(), Kind.DELETE));

        List<PlannedChange> deferredChanges = plan.deferred();

        PlannedChange deferredChange = deferredChanges.getFirst();

        assertThat(deferredChange.bindingId()).isEqualTo(71L);
    }

    private void bindIdenticalWorkflowsAndApiCollections() {
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppWorkflow targetWorkflow = workflow(60L, "createTicket", 400L, "workflow-uuid");
        AppApiCollection sourceApiCollection = apiCollectionBinding(null, 500L);
        AppApiCollection targetApiCollection = apiCollectionBinding(70L, 600L);

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appWorkflowService.getBindings(TARGET_ID)).thenReturn(List.of(targetWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid", null, null));
        when(appApiCollectionService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceApiCollection));
        when(appApiCollectionService.getBindings(TARGET_ID)).thenReturn(List.of(targetApiCollection));
        when(appBindingReferenceTranslator.translateApiCollection(
            sourceApiCollection, WORKSPACE_ID, TARGET_ENVIRONMENT))
                .thenReturn(new TranslatedApiCollection(COLLECTION_LINEAGE_UUID, "Tickets API", 600L, null));
        when(apiCollectionService.fetchApiCollection(600L))
            .thenReturn(Optional.of(apiCollection(600L, COLLECTION_LINEAGE_UUID, "Tickets API")));
    }

    private void bindSourceWorkflowAndApiCollection() {
        AppWorkflow sourceWorkflow = workflow(null, "createTicket", 300L, "workflow-uuid");
        AppApiCollection sourceApiCollection = apiCollectionBinding(null, 500L);

        when(appWorkflowService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceWorkflow));
        when(appBindingReferenceTranslator.translateWorkflow(sourceWorkflow, WORKSPACE_ID, TARGET_ENVIRONMENT))
            .thenReturn(new TranslatedWorkflow(400L, TARGET_DEPLOYMENT_UUID, "workflow-uuid", null, null));
        when(appApiCollectionService.getBindings(SOURCE_ID)).thenReturn(List.of(sourceApiCollection));
        when(appBindingReferenceTranslator.translateApiCollection(
            sourceApiCollection, WORKSPACE_ID, TARGET_ENVIRONMENT))
                .thenReturn(new TranslatedApiCollection(COLLECTION_LINEAGE_UUID, "Tickets API", 600L, null));
    }

    private AppInstancePromotionPlan plan(
        @Nullable AppInstance targetAppInstance, long appVersionId, Map<Long, Long> connectionMappings) {

        AppVersion appVersion = new AppVersion();

        appVersion.setId(appVersionId);
        appVersion.setName("v" + appVersionId);

        return appInstancePromotionPlanner.plan(
            source, targetAppInstance, TARGET_ENVIRONMENT, appVersion, connectionMappings);
    }

    private void addConnection(long id, String name, String componentName) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setName(name);
        connection.setComponentName(componentName);
        connection.setConnectionVersion(1);
        connection.setCredentialStatus(CredentialStatus.VALID);

        connectionsById.put(id, connection);
    }

    private void bindConnection(
        AppInstance appInstance, @Nullable Long bindingId, String bindingKey, long connectionId,
        List<String> actionNames, List<String> toolNames, boolean proxyEnabled, List<String> proxyMethods) {

        AppConnection appConnection = new AppConnection();

        appConnection.setAppInstanceId(appInstance.getId());
        appConnection.setBindingKey(bindingKey);
        appConnection.setConnectionId(connectionId);
        appConnection.setId(bindingId);
        appConnection.setOperations(actionNames, toolNames);
        appConnection.setProxyEnabled(proxyEnabled);
        appConnection.setProxyAllowedMethodList(proxyMethods);
        appConnection.setVersion(4);

        List<AppConnection> bindings =
            connectionBindingsByInstanceId.computeIfAbsent(appInstance.getId(), id -> new ArrayList<>());

        bindings.add(appConnection);
    }

    private static Map<String, Object> applyData(PlannedChange plannedChange) {
        return new HashMap<>(plannedChange.applyData());
    }

    private static List<PromotionChange> bindingChanges(AppInstancePromotionPlan plan) {
        List<PlannedChange> plannedChanges = plan.changes();

        return plannedChanges.stream()
            .filter(plannedChange -> plannedChange.changeClass() != ChangeClass.SYNTHETIC)
            .map(PlannedChange::change)
            .toList();
    }

    private static PlannedChange findChange(AppInstancePromotionPlan plan, String assetType, String key) {
        List<PlannedChange> plannedChanges = plan.changes();

        return plannedChanges.stream()
            .filter(plannedChange -> {
                PromotionChange promotionChange = plannedChange.change();

                return assetType.equals(promotionChange.assetType()) && key.equals(promotionChange.key());
            })
            .findFirst()
            .orElseThrow(() -> new AssertionError("No %s change keyed %s in %s".formatted(
                assetType, key, plan.promotionChanges())));
    }

    private static AppInstance appInstance(long id, Environment environment, String name) {
        AppInstance appInstance = new AppInstance();

        appInstance.setId(id);
        appInstance.setAppId(9L);
        appInstance.setEnvironment(environment);
        appInstance.setName(name);
        appInstance.setWorkspaceId(WORKSPACE_ID);

        return appInstance;
    }

    private static AppWorkflow workflow(
        @Nullable Long id, String workflowKey, long projectDeploymentId, String workflowUuid) {

        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setId(id);
        appWorkflow.setProjectDeploymentId(projectDeploymentId);
        appWorkflow.setVersion(4);
        appWorkflow.setWorkflowKey(workflowKey);
        appWorkflow.setWorkflowUuid(workflowUuid);

        return appWorkflow;
    }

    private static AppApiCollection apiCollectionBinding(@Nullable Long id, long apiCollectionId) {
        AppApiCollection appApiCollection = new AppApiCollection();

        appApiCollection.setApiCollectionId(apiCollectionId);
        appApiCollection.setId(id);
        appApiCollection.setVersion(2);

        return appApiCollection;
    }

    private static ApiCollection apiCollection(long id, UUID uuid, String name) {
        ApiCollection apiCollection = new ApiCollection();

        apiCollection.setId(id);
        apiCollection.setName(name);
        apiCollection.setUuid(uuid);

        return apiCollection;
    }
}
