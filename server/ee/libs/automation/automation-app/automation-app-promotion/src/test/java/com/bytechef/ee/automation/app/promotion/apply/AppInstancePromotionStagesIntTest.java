/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion.apply;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
import com.bytechef.ee.automation.app.audit.AppAuditEvent;
import com.bytechef.ee.automation.app.audit.AppAuditPublisher;
import com.bytechef.ee.automation.app.deployment.AppDeploymentSynchronizer;
import com.bytechef.ee.automation.app.deployment.ProviderDeployment;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppConnection;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppOperationType;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppInstancePromotionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.facade.AppInstanceFacade;
import com.bytechef.ee.automation.app.promotion.config.AppInstancePromotionIntTestConfiguration;
import com.bytechef.ee.automation.app.promotion.config.StubAppDeploymentProvider;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.dto.ConnectionDTO;
import com.bytechef.platform.connection.repository.ConnectionRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AppInstancePromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class AppInstancePromotionStagesIntTest {

    private static final String ACTION_NAME = "createLead";
    private static final String APPLIED_CHANGES = "appliedChanges";
    private static final String BINDING_KEY = "crm";
    private static final String COMPONENT_NAME = "hubspot";
    private static final String CONNECTION_NAME = "hubspot-account";
    private static final int CONNECTION_VERSION = 1;
    private static final String DROPPED_CHANGES = "droppedChanges";
    private static final String LEGACY_BINDING_KEY = "legacy";
    private static final String LEGACY_DELETE_LINE = "DELETE APP_CONNECTION " + LEGACY_BINDING_KEY;
    private static final String OTHER_ACTION_NAME = "updateLead";
    private static final String PENDING_CHANGES = "pendingChanges";
    private static final String REVERTED_CHANGES = "revertedChanges";
    private static final String SKIPPED_CHANGES = "skippedChanges";

    @MockitoSpyBean
    private AppAuditPublisher appAuditPublisher;

    @Autowired
    private AppConnectionService appConnectionService;

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppDeploymentSynchronizer appDeploymentSynchronizer;

    @Autowired
    private AppInstanceFacade appInstanceFacade;

    @MockitoSpyBean
    private AppInstancePromotionApplier appInstancePromotionApplier;

    @MockitoSpyBean
    private AppInstancePromotionBindingWriter appInstancePromotionBindingWriter;

    @Autowired
    private EnvironmentPromotionContributor appInstancePromotionContributor;

    @Autowired
    private AppInstancePromotionService appInstancePromotionService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ConnectionRepository connectionRepository;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private StubAppDeploymentProvider stubAppDeploymentProvider;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionFacade workspaceConnectionFacade;

    @Autowired
    private WorkspaceConnectionService workspaceConnectionService;

    private long appId;
    private AppVersion appVersion;
    private long deploymentConnectionId;
    private long productionConnectionId;
    private AppInstance source;
    private long stagingConnectionId;
    private long workspaceId;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();
        stubAppDeploymentProvider.reset();

        reset(userService, workspaceConnectionFacade);

        User user = new User();

        user.setId(1L);

        when(userService.getCurrentUser()).thenReturn(user);

        when(workspaceConnectionFacade.getConnections(anyLong(), anyString(), any(), any(), any()))
            .thenAnswer(invocation -> {
                String componentName = invocation.getArgument(1);
                Integer connectionVersion = invocation.getArgument(2);
                Long environmentId = invocation.getArgument(3);

                List<ConnectionDTO> connectionDTOs = new ArrayList<>();

                for (Connection connection : connectionRepository.findAll()) {
                    if (!Objects.equals(connection.getComponentName(), componentName)) {
                        continue;
                    }

                    if (connectionVersion != null && connection.getConnectionVersion() != connectionVersion) {
                        continue;
                    }

                    if (environmentId != null && connection.getEnvironmentId() != environmentId) {
                        continue;
                    }

                    connectionDTOs.add(new ConnectionDTO(true, Map.of(), null, connection, Map.of(), List.of()));
                }

                return connectionDTOs;
            });

        workspaceId = createWorkspace();
        appId = createApp();

        stagingConnectionId = createConnection(COMPONENT_NAME, CONNECTION_NAME, Environment.STAGING);
        productionConnectionId = createConnection(COMPONENT_NAME, CONNECTION_NAME, Environment.PRODUCTION);
        deploymentConnectionId = createConnection(
            StubAppDeploymentProvider.DEPLOYMENT_CONNECTION_COMPONENT_NAME, "deploy-hook", Environment.PRODUCTION);

        source = createAppInstance(Environment.STAGING);

        appConnectionService.bind(
            source, BINDING_KEY, stagingConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        appVersion = createAppVersion("1.0");

        deploy(source, appVersion);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE app, connection, workspace CASCADE");
    }

    @Test
    void testReadyEventAppliesNarrowingsAndCompletes() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        assertThat(deployingPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        completeDeployment(appDeploymentId);

        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(promotion.getAppDeploymentId()).isEqualTo(appDeploymentId);
        assertThat(changeLines(promotion, APPLIED_CHANGES)).contains(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, PENDING_CHANGES)).isEmpty();
        assertThat(changeLines(promotion, SKIPPED_CHANGES)).isEmpty();

        Map<String, Object> auditData = auditData(AppAuditEvent.APP_PROMOTION_COMPLETED);

        assertThat(auditData).containsEntry("appInstancePromotionId", promotion.getId())
            .containsEntry("appInstanceId", target.getId())
            .containsEntry("appDeploymentId", appDeploymentId)
            .containsEntry("appliedCount", changeLines(promotion, APPLIED_CHANGES).size())
            .containsEntry("skippedCount", 0)
            .containsEntry("revertedCount", 0);
    }

    @Test
    void testReadyEventMatchesByVersionBeforeTheDeploymentIdIsStored() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        jdbcTemplate.update(
            "UPDATE app_instance_promotion SET app_deployment_id = NULL WHERE id = ?", deployingPromotion.getId());

        completeDeployment(appDeploymentId);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(promotion.getAppDeploymentId()).isEqualTo(appDeploymentId);
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);
    }

    @Test
    void testFailedEventRevertsWideningsAndDropsNarrowings() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(deployingPromotion, APPLIED_CHANGES);

        assertThat(widenedLines).isNotEmpty();

        failDeployment(Objects.requireNonNull(deployingPromotion.getAppDeploymentId()));

        assertRevertedAndDropped(target, deployingPromotion, widenedLines, "The deployment failed");
    }

    @Test
    void testCanceledEventDoesTheSame() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(deployingPromotion, APPLIED_CHANGES);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        appDeploymentSynchronizer.cancel(appDeploymentId, appDeployment.getProviderDeploymentId());

        assertRevertedAndDropped(target, deployingPromotion, widenedLines, "The deployment was canceled");
    }

    @Test
    void testStage3SkipsANarrowingWhoseBindingChanged() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        appInstanceFacade.bindConnection(
            target.getId(), LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME, OTHER_ACTION_NAME),
            List.of(), false, List.of());

        completeDeployment(Objects.requireNonNull(deployingPromotion.getAppDeploymentId()));

        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppConnection legacyBinding = getBinding(target, LEGACY_BINDING_KEY);

        assertThat(legacyBinding.getOperationNames(AppOperationType.ACTION))
            .containsExactlyInAnyOrder(ACTION_NAME, OTHER_ACTION_NAME);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(changeLines(promotion, SKIPPED_CHANGES)).containsExactly(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, APPLIED_CHANGES)).doesNotContain(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, PENDING_CHANGES)).isEmpty();
        assertThat(auditData(AppAuditEvent.APP_PROMOTION_COMPLETED)).containsEntry("skippedCount", 1);
    }

    @Test
    void testFailurePathLeavesAWideningThatWasEditedSinceAndListsIt() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(target, BINDING_KEY, productionConnectionId, List.of(), List.of(), false, List.of());

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(deployingPromotion, APPLIED_CHANGES);

        assertThat(widenedLines).hasSize(1);

        AppConnection widenedBinding = getBinding(target, BINDING_KEY);

        assertThat(widenedBinding.getOperationNames(AppOperationType.ACTION)).containsExactly(ACTION_NAME);

        appInstanceFacade.bindConnection(
            target.getId(), BINDING_KEY, productionConnectionId, List.of(ACTION_NAME, OTHER_ACTION_NAME), List.of(),
            false, List.of());

        failDeployment(Objects.requireNonNull(deployingPromotion.getAppDeploymentId()));

        AppConnection editedBinding = getBinding(target, BINDING_KEY);

        assertThat(editedBinding.getOperationNames(AppOperationType.ACTION))
            .containsExactlyInAnyOrder(ACTION_NAME, OTHER_ACTION_NAME);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(changeLines(promotion, APPLIED_CHANGES)).containsExactlyInAnyOrderElementsOf(widenedLines);
        assertThat(changeLines(promotion, SKIPPED_CHANGES)).containsExactlyInAnyOrderElementsOf(widenedLines);
        assertThat(changeLines(promotion, REVERTED_CHANGES)).isEmpty();
        assertThat(auditData(AppAuditEvent.APP_PROMOTION_FAILED)).containsEntry("appliedCount", 1)
            .containsEntry("skippedCount", 1)
            .containsEntry("revertedCount", 0);
    }

    @Test
    void testPendingPromotionCountsMatchAnAppliedRow() {
        AppInstance target = createTargetWithLegacyBinding(false);

        AppInstancePromotion bindingsOnlyPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(bindingsOnlyPromotion, APPLIED_CHANGES);

        assertThat(widenedLines).isNotEmpty();

        AppInstancePromotionDTO openPromotionDTO = appInstanceFacade.getPendingPromotion(target.getId())
            .orElseThrow();

        assertThat(openPromotionDTO.status()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(openPromotionDTO.widenings()).isEqualTo(widenedLines.size());
        assertThat(openPromotionDTO.narrowings()).isEqualTo(1);
        assertThat(openPromotionDTO.retargets()).isZero();
        assertThat(openPromotionDTO.skipped()).isZero();
        assertThat(openPromotionDTO.reverted()).isZero();

        appInstanceFacade.dropPendingPromotion(target.getId());

        assertThat(appInstanceFacade.getPendingPromotion(target.getId())).isEmpty();

        AppInstancePromotion failedPromotion = getPromotion(bindingsOnlyPromotion);

        assertThat(failedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);

        AppInstancePromotionDTO failedPromotionDTO = AppInstancePromotionDTO.of(
            failedPromotion, openPromotionDTO.version(), null);

        assertThat(failedPromotionDTO.widenings()).isZero();
        assertThat(failedPromotionDTO.narrowings()).isZero();
        assertThat(failedPromotionDTO.skipped()).isZero();
        assertThat(failedPromotionDTO.reverted()).isEqualTo(widenedLines.size());
    }

    @Test
    void testPendingPromotionCountsMatchAFailedRowWithSkippedChanges() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(target, BINDING_KEY, productionConnectionId, List.of(), List.of(), false, List.of());

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        appInstanceFacade.bindConnection(
            target.getId(), BINDING_KEY, productionConnectionId, List.of(ACTION_NAME, OTHER_ACTION_NAME), List.of(),
            false, List.of());

        failDeployment(Objects.requireNonNull(deployingPromotion.getAppDeploymentId()));

        AppInstancePromotionDTO appInstancePromotionDTO = appInstanceFacade.getPendingPromotion(target.getId())
            .orElseThrow();

        assertThat(appInstancePromotionDTO.status()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(appInstancePromotionDTO.widenings()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.skipped()).isEqualTo(1);
        assertThat(appInstancePromotionDTO.narrowings()).isZero();
        assertThat(appInstancePromotionDTO.retargets()).isZero();
        assertThat(appInstancePromotionDTO.reverted()).isZero();
    }

    @Test
    void testStage3IsANoOpOnATerminalPromotion() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        appInstancePromotionApplier.runStage3(deployingPromotion.getId());

        AppInstancePromotion completedPromotion = getPromotion(deployingPromotion);

        assertThat(completedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        AppConnection binding = getBinding(target, BINDING_KEY);

        appInstancePromotionApplier.runStage3(deployingPromotion.getId());
        appInstancePromotionApplier.runFailurePath(deployingPromotion.getId(), "The deployment failed", true);

        AppInstancePromotion unchangedPromotion = getPromotion(deployingPromotion);

        assertThat(unchangedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(unchangedPromotion.getVersion()).isEqualTo(completedPromotion.getVersion());
        assertThat(unchangedPromotion.getChanges()).isEqualTo(completedPromotion.getChanges());
        assertThat(unchangedPromotion.getReason()).isNull();
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        AppConnection unchangedBinding = getBinding(target, BINDING_KEY);

        assertThat(unchangedBinding.getVersion()).isEqualTo(binding.getVersion());

        verify(appInstancePromotionBindingWriter, times(1)).applyDeferredChanges(any(), any());
        verify(appInstancePromotionBindingWriter, times(0)).revertWidenings(any(), any());
        verify(appAuditPublisher, times(1)).publish(eq(AppAuditEvent.APP_PROMOTION_COMPLETED), eq(appId), anyMap());
        verify(appAuditPublisher, times(0)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
    }

    @Test
    void testRecordDeploymentOfTheVersionCompletesABindingsOnlyPromotion() {
        AppInstance target = createTargetWithLegacyBinding(false);

        AppInstancePromotion bindingsOnlyPromotion = promoteSingle(target);

        assertThat(bindingsOnlyPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppDeploymentDTO recordedDeployment = appDeploymentFacade.recordDeployment(
            target.getId(), appVersion.getName(), "https://crm.example.com", null);

        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        AppInstancePromotion promotion = getPromotion(bindingsOnlyPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(promotion.getAppDeploymentId()).isEqualTo(recordedDeployment.id());
        assertThat(changeLines(promotion, APPLIED_CHANGES)).contains(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, PENDING_CHANGES)).isEmpty();
    }

    @Test
    void testAnotherVersionDeployedFailsABindingsOnlyPromotionWithoutRevert() {
        AppInstance target = createTargetWithLegacyBinding(false);

        AppInstancePromotion bindingsOnlyPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(bindingsOnlyPromotion, APPLIED_CHANGES);

        AppVersion otherAppVersion = createAppVersion("2.0");

        appDeploymentFacade.recordDeployment(
            target.getId(), otherAppVersion.getName(), "https://crm.example.com", null);

        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = getPromotion(bindingsOnlyPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(promotion.getReason()).isEqualTo("a different version was deployed");
        assertThat(promotion.getAppDeploymentId()).isNull();
        assertThat(changeLines(promotion, APPLIED_CHANGES)).containsExactlyInAnyOrderElementsOf(widenedLines);
        assertThat(changeLines(promotion, REVERTED_CHANGES)).isEmpty();
        assertThat(changeLines(promotion, DROPPED_CHANGES)).containsExactly(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, PENDING_CHANGES)).isEmpty();

        verify(appInstancePromotionBindingWriter, times(0)).revertWidenings(any(), any());
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void testTerminatingTheTargetFailsItsOpenPromotion() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        List<String> widenedLines = changeLines(deployingPromotion, APPLIED_CHANGES);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        appInstanceFacade.updateAppInstanceStatus(target.getId(), AppInstanceStatus.TERMINATED);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(promotion.getReason()).isEqualTo("instance terminated");
        assertThat(changeLines(promotion, APPLIED_CHANGES)).containsExactlyInAnyOrderElementsOf(widenedLines);
        assertThat(changeLines(promotion, REVERTED_CHANGES)).isEmpty();
        assertThat(changeLines(promotion, DROPPED_CHANGES)).containsExactly(LEGACY_DELETE_LINE);

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        assertThat(appDeployment.getStatus()).isEqualTo(AppDeploymentStatus.CANCELED);
        assertThat(stubAppDeploymentProvider.getCancelCount()).isEqualTo(1);

        verify(appInstancePromotionBindingWriter, times(0)).revertWidenings(any(), any());
        verify(appAuditPublisher, times(1)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void testDropRevertsAndFails() {
        AppInstance target = createTargetWithLegacyBinding(false);

        AppInstancePromotion bindingsOnlyPromotion = promoteSingle(target);

        assertThat(bindingsOnlyPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);

        List<String> widenedLines = changeLines(bindingsOnlyPromotion, APPLIED_CHANGES);

        assertThat(widenedLines).isNotEmpty();

        appInstanceFacade.dropPendingPromotion(target.getId());

        assertRevertedAndDropped(target, bindingsOnlyPromotion, widenedLines, "Dropped");

        assertThat(appInstancePromotionService.fetchOpenPromotion(target.getId())).isEmpty();

        appInstanceFacade.dropPendingPromotion(target.getId());

        verify(appAuditPublisher, times(1)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void testDropWhileDeployingIsRefusedAndChangesNothing() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        assertThat(deployingPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);

        assertThatThrownBy(() -> appInstanceFacade.dropPendingPromotion(target.getId()))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(AppErrorType.APP_PROMOTION_IN_PROGRESS.getErrorKey());

        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(promotion.getReason()).isNull();
        assertThat(promotion.getVersion()).isEqualTo(deployingPromotion.getVersion());
        assertThat(promotion.getChanges()).isEqualTo(deployingPromotion.getChanges());

        verify(appInstancePromotionBindingWriter, times(0)).revertWidenings(any(), any());
        verify(appAuditPublisher, times(0)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
    }

    @Test
    void testFailedEventOfAnotherDeploymentOfTheVersionLeavesThePromotionOpen() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        AppDeployment otherAppDeployment = new AppDeployment();

        otherAppDeployment.setAppInstanceId(target.getId());
        otherAppDeployment.setAppVersionId(appVersion.getId());
        otherAppDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        otherAppDeployment.setErrorMessage("The manual redeploy failed");
        otherAppDeployment.setStatus(AppDeploymentStatus.FAILED);

        appDeploymentService.create(otherAppDeployment);

        AppInstancePromotion openPromotion = getPromotion(deployingPromotion);

        assertThat(openPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(openPromotion.getAppDeploymentId()).isEqualTo(appDeploymentId);
        assertThat(changeLines(openPromotion, PENDING_CHANGES)).containsExactly(LEGACY_DELETE_LINE);
        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        verify(appInstancePromotionBindingWriter, times(0)).revertWidenings(any(), any());

        completeDeployment(appDeploymentId);

        AppInstancePromotion completedPromotion = getPromotion(deployingPromotion);

        assertThat(completedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);
    }

    @Test
    void testAnAuditFailureDoesNotFailThePromote() {
        AppInstance target = createLinkedTarget(false);

        doThrow(new IllegalStateException("audit store unavailable")).when(appAuditPublisher)
            .publish(eq(AppAuditEvent.APP_PROMOTION_COMPLETED), anyLong(), anyMap());

        AppInstancePromotion completedPromotion = promoteSingle(target);

        assertThat(completedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        verify(appAuditPublisher, times(1)).publish(eq(AppAuditEvent.APP_PROMOTION_COMPLETED), eq(appId), anyMap());
    }

    @Test
    void testPromoteThatCreatesTheTargetAuditsTheCreatedInstance() {
        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        EnvironmentPromotionResult result = appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), preview.destructiveChangesHash());

        assertThat(result.created()).isTrue();

        Map<String, Object> auditData = auditData(AppAuditEvent.APP_INSTANCE_CREATED);

        assertThat(auditData).containsEntry("appInstanceId", result.targetId())
            .containsEntry("name", source.getName())
            .containsEntry("workspaceId", workspaceId)
            .containsEntry("environment", Environment.PRODUCTION.name());
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void testARolledBackTerminationLeavesThePromotionOpen() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        long appDeploymentId = Objects.requireNonNull(deployingPromotion.getAppDeploymentId());

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            appInstanceFacade.updateAppInstanceStatus(target.getId(), AppInstanceStatus.TERMINATED);

            transactionStatus.setRollbackOnly();
        });

        AppInstance rolledBackTarget = appInstanceService.getAppInstance(target.getId());

        assertThat(rolledBackTarget.getStatus()).isNotEqualTo(AppInstanceStatus.TERMINATED);
        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        assertThat(appDeployment.getStatus()).isEqualTo(AppDeploymentStatus.QUEUED);

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(promotion.getReason()).isNull();
        assertThat(changeLines(promotion, PENDING_CHANGES)).containsExactly(LEGACY_DELETE_LINE);

        verify(appAuditPublisher, times(0)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
    }

    @Test
    @Timeout(value = 2, unit = TimeUnit.MINUTES)
    void testAPromotionErrorDoesNotBlockTermination() {
        AppInstance target = createTargetWithLegacyBinding(true);

        AppInstancePromotion deployingPromotion = promoteSingle(target);

        AppInstancePromotionApplier applierSpy = AopTestUtils.getUltimateTargetObject(appInstancePromotionApplier);

        doThrow(new IllegalStateException("promotion bookkeeping failed")).when(applierSpy)
            .runFailurePath(anyLong(), anyString(), anyBoolean());
        doThrow(new IllegalStateException("promotion bookkeeping failed")).when(applierSpy)
            .runFailurePath(anyLong(), anyLong(), anyString(), anyBoolean());

        appInstanceFacade.updateAppInstanceStatus(target.getId(), AppInstanceStatus.TERMINATED);

        AppInstance terminatedTarget = appInstanceService.getAppInstance(target.getId());

        assertThat(terminatedTarget.getStatus()).isEqualTo(AppInstanceStatus.TERMINATED);
        assertThat(bindingKeys(target)).isEmpty();

        AppInstancePromotion promotion = getPromotion(deployingPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);

        verify(applierSpy).runFailurePath(deployingPromotion.getId(), AppInstancePromotionApplier.INSTANCE_TERMINATED,
            false);
    }

    @Test
    void testPromoteCompletedInStepAIsAudited() {
        AppInstance target = createLinkedTarget(false);

        AppInstancePromotion completedPromotion = promoteSingle(target);

        assertThat(completedPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        List<String> appliedLines = changeLines(completedPromotion, APPLIED_CHANGES);

        assertThat(appliedLines).isNotEmpty();

        Map<String, Object> auditData = auditData(AppAuditEvent.APP_PROMOTION_COMPLETED);

        assertThat(auditData).containsEntry("appInstancePromotionId", completedPromotion.getId())
            .containsEntry("appInstanceId", target.getId())
            .containsEntry("appliedCount", appliedLines.size())
            .containsEntry("skippedCount", 0)
            .containsEntry("revertedCount", 0)
            .doesNotContainKey("appDeploymentId");
    }

    @Test
    void testARefusedPromoteAfterASupersedeAuditsNothing() {
        AppInstance target = createTargetWithLegacyBinding(false);

        AppInstancePromotion bindingsOnlyPromotion = promoteSingle(target);

        assertThat(bindingsOnlyPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);

        assertThatThrownBy(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), "stale-hash"))
                    .isInstanceOf(ConfigurationException.class)
                    .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        AppInstancePromotion promotion = getPromotion(bindingsOnlyPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(promotion.getReason()).isNull();

        verify(appAuditPublisher, times(0)).publish(eq(AppAuditEvent.APP_PROMOTION_FAILED), eq(appId), anyMap());
        verify(appAuditPublisher, times(0)).publish(eq(AppAuditEvent.APP_PROMOTION_COMPLETED), eq(appId), anyMap());
    }

    private void assertRevertedAndDropped(
        AppInstance target, AppInstancePromotion openPromotion, List<String> widenedLines, String reason) {

        assertThat(bindingKeys(target)).containsExactly(LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = getPromotion(openPromotion);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(promotion.getReason()).isEqualTo(reason);
        assertThat(changeLines(promotion, REVERTED_CHANGES)).containsExactlyInAnyOrderElementsOf(widenedLines);
        assertThat(changeLines(promotion, DROPPED_CHANGES)).containsExactly(LEGACY_DELETE_LINE);
        assertThat(changeLines(promotion, APPLIED_CHANGES)).isEmpty();
        assertThat(changeLines(promotion, PENDING_CHANGES)).isEmpty();
        assertThat(changeLines(promotion, SKIPPED_CHANGES)).isEmpty();

        Map<String, Object> auditData = auditData(AppAuditEvent.APP_PROMOTION_FAILED);

        assertThat(auditData).containsEntry("appInstancePromotionId", promotion.getId())
            .containsEntry("appInstanceId", target.getId())
            .containsEntry("appliedCount", 0)
            .containsEntry("skippedCount", 0)
            .containsEntry("revertedCount", widenedLines.size());

        Long appDeploymentId = openPromotion.getAppDeploymentId();

        if (appDeploymentId == null) {
            assertThat(auditData).doesNotContainKey("appDeploymentId");
        } else {
            assertThat(auditData).containsEntry("appDeploymentId", appDeploymentId);
        }
    }

    private Map<String, Object> auditData(AppAuditEvent appAuditEvent) {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> auditDataCaptor = ArgumentCaptor.forClass(Map.class);

        verify(appAuditPublisher, times(1)).publish(eq(appAuditEvent), eq(appId), auditDataCaptor.capture());

        return auditDataCaptor.getValue();
    }

    private List<String> bindingKeys(AppInstance appInstance) {
        return appConnectionService.getBindings(appInstance.getId())
            .stream()
            .map(AppConnection::getBindingKey)
            .toList();
    }

    private static List<String> changeLines(AppInstancePromotion promotion, String changeListName) {
        Map<String, ?> changes = promotion.getChanges();

        Object changeList = changes.get(changeListName);

        if (changeList == null) {
            return List.of();
        }

        assertThat(changeList).isInstanceOf(List.class);

        List<String> changeLines = new ArrayList<>();

        for (Object change : (List<?>) changeList) {
            Map<?, ?> changeMap = (Map<?, ?>) change;

            changeLines.add(changeMap.get("kind") + " " + changeMap.get("assetType") + " " + changeMap.get("key"));
        }

        return changeLines;
    }

    private long createApp() {
        App app = new App();

        app.setName("crm");
        app.setOwnerUserId(1L);
        app.setVisibility(ResourceVisibility.WORKSPACE);
        app.setWorkspaceId(workspaceId);

        App createdApp = appService.create(app);

        return createdApp.getId();
    }

    private AppInstance createAppInstance(Environment environment) {
        AppInstance appInstance = new AppInstance();

        appInstance.setAppId(appId);
        appInstance.setEnvironment(environment);
        appInstance.setHostingTarget(AppHostingTarget.SELF_HOSTED);
        appInstance.setName("CRM");
        appInstance.setOwnerUserId(1L);
        appInstance.setWorkspaceId(workspaceId);

        AppInstanceService.CreatedAppInstance createdAppInstance = appInstanceService.create(appInstance);

        return createdAppInstance.appInstance();
    }

    private AppVersion createAppVersion(String name) {
        AppVersion createdAppVersion = new AppVersion();

        createdAppVersion.setAppId(appId);
        createdAppVersion.setGitRef("main");
        createdAppVersion.setName(name);

        return appVersionService.create(createdAppVersion);
    }

    private long createConnection(String componentName, String name, Environment environment) {
        Connection connection = connectionService.create(
            AuthorizationType.BASIC_AUTH, componentName, CONNECTION_VERSION, environment.ordinal(), name,
            Map.of("username", "user"), PlatformType.AUTOMATION);

        long connectionId = Objects.requireNonNull(connection.getId(), "id");

        workspaceConnectionService.create(connectionId, workspaceId);

        return connectionId;
    }

    private AppInstance createLinkedTarget(boolean withProvider) {
        AppInstance target = createAppInstance(Environment.PRODUCTION);

        AppInstance linkedTarget = appInstanceService.updateLineage(target.getId(), source.getLineageUuid());

        if (withProvider) {
            return appInstanceService.updateDeploymentSettings(target.getId(), deploymentConnectionId, Map.of());
        }

        return linkedTarget;
    }

    private AppInstance createTargetWithLegacyBinding(boolean withProvider) {
        AppInstance target = createLinkedTarget(withProvider);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        return target;
    }

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private void deploy(AppInstance appInstance, AppVersion deployedAppVersion) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstance.getId());
        appDeployment.setAppVersionId(deployedAppVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(AppDeploymentStatus.READY);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        appInstanceService.updateCurrentAppDeployment(appInstance.getId(), createdAppDeployment.getId());
    }

    private void failDeployment(long appDeploymentId) {
        appDeploymentService.updateStatus(appDeploymentId, AppDeploymentStatus.FAILED, null, null);
    }

    private void completeDeployment(long appDeploymentId) {
        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        appDeploymentSynchronizer.applyProviderDeployment(
            appDeploymentId,
            new ProviderDeployment(
                Objects.requireNonNull(appDeployment.getProviderDeploymentId()), AppDeploymentStatus.READY, null));
    }

    private AppConnection getBinding(AppInstance appInstance, String bindingKey) {
        Optional<AppConnection> binding = appConnectionService.fetchBinding(appInstance.getId(), bindingKey);

        assertThat(binding).isPresent();

        return binding.get();
    }

    private AppInstancePromotion getPromotion(AppInstancePromotion promotion) {
        return appInstancePromotionService.getPromotion(promotion.getId());
    }

    private AppInstancePromotion promoteSingle(AppInstance target) {
        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), preview.destructiveChangesHash());

        List<Long> promotionIds = jdbcTemplate.queryForList(
            "SELECT id FROM app_instance_promotion WHERE target_app_instance_id = ? ORDER BY id", Long.class,
            target.getId());

        assertThat(promotionIds).hasSize(1);

        return appInstancePromotionService.getPromotion(promotionIds.getFirst());
    }
}
