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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.facade.WorkspaceConnectionFacade;
import com.bytechef.automation.configuration.service.WorkspaceConnectionService;
import com.bytechef.component.definition.Authorization.AuthorizationType;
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
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.promotion.apply.AppInstancePromotionBindingWriter;
import com.bytechef.ee.automation.app.promotion.config.AppInstancePromotionIntTestConfiguration;
import com.bytechef.ee.automation.app.promotion.config.StubAppDeploymentProvider;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlan;
import com.bytechef.ee.automation.app.promotion.plan.AppInstancePromotionPlanner;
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
import com.bytechef.exception.ErrorType;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;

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
class AppInstancePromotionContributorPromoteIntTest {

    private static final String ACTION_NAME = "createLead";
    private static final String BINDING_KEY = "crm";
    private static final String COMPONENT_NAME = "hubspot";
    private static final String CONNECTION_EDIT = "CONNECTION_EDIT";
    private static final String CONNECTION_NAME = "hubspot-account";
    private static final int CONNECTION_VERSION = 1;
    private static final String DEPLOYMENT_NOT_STARTED = "The deployment could not be started";
    private static final String LEGACY_BINDING_KEY = "legacy";
    private static final String OTHER_ACTION_NAME = "updateLead";
    private static final String PROVIDER_START_FAILED = "The hosting provider could not start the deployment";

    @Autowired
    private AppConnectionService appConnectionService;

    @MockitoSpyBean
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @MockitoSpyBean
    private AppInstancePromotionBindingWriter appInstancePromotionBindingWriter;

    @Autowired
    private EnvironmentPromotionContributor appInstancePromotionContributor;

    @Autowired
    private AppInstancePromotionPlanner appInstancePromotionPlanner;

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

    @MockitoSpyBean
    private RecordingPermissionService permissionService;

    @Autowired
    private StubAppDeploymentProvider stubAppDeploymentProvider;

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

        appVersion = createAppVersion("1.0", "main");

        deploy(source, appVersion, AppDeploymentStatus.READY);
    }

    @AfterEach
    void afterEach() {
        jdbcTemplate.execute("TRUNCATE TABLE app, connection, workspace CASCADE");
    }

    @Test
    void testPromoteWidensThenDeploysAndLeavesNarrowingsPending() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        EnvironmentPromotionResult result = promote(previewHash());

        assertThat(result.targetId()).isEqualTo(target.getId());
        assertThat(result.created()).isFalse();
        assertThat(result.targetUrl()).isEqualTo("/automation/apps/instances/" + target.getId());
        assertThat(result.unresolvedConnectionIds()).isEmpty();
        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(promotion.getAppVersionId()).isEqualTo(appVersion.getId());
        assertThat(promotion.getSourceAppInstanceId()).isEqualTo(source.getId());
        assertThat(pendingChangeLines(promotion)).containsExactly("DELETE APP_CONNECTION " + LEGACY_BINDING_KEY);

        Long appDeploymentId = promotion.getAppDeploymentId();

        assertThat(appDeploymentId).isNotNull();

        AppDeployment appDeployment = appDeploymentService.getAppDeployment(appDeploymentId);

        assertThat(appDeployment.getStatus()).isEqualTo(AppDeploymentStatus.QUEUED);
        assertThat(appDeployment.getAppVersionId()).isEqualTo(appVersion.getId());
        assertThat(stubAppDeploymentProvider.getDeployCount()).isEqualTo(1);
    }

    @Test
    void testPromoteRunsStage3WhenDeployReturnsReady() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        stubAppDeploymentProvider.answer(AppDeploymentStatus.READY);

        promote(previewHash());

        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(pendingChangeLines(promotion)).isEmpty();

        verify(appInstancePromotionBindingWriter, times(1)).applyDeferredChanges(any(), any());

        AppInstance promotedTarget = appInstanceService.getAppInstance(target.getId());

        assertThat(promotedTarget.getCurrentAppDeploymentId()).isEqualTo(promotion.getAppDeploymentId());
    }

    @Test
    void testPromoteFailsAndRevertsWhenDeployThrows() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        doThrow(new IllegalStateException("deploy failed")).when(deploymentFacadeSpy())
            .deploy(anyLong(), anyLong());

        promote(previewHash());

        assertThat(bindingKeys(target)).containsExactly(LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(promotion.getReason()).isEqualTo(DEPLOYMENT_NOT_STARTED);
        assertThat(pendingChangeLines(promotion)).isEmpty();
    }

    @Test
    void testPromoteFailsAndRevertsAnAddedOperationWhenTheDeploymentFails() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(target, BINDING_KEY, productionConnectionId, List.of(), List.of(), false, List.of());

        stubAppDeploymentProvider.throwOnDeploy();

        promote(previewHash());

        AppConnection targetBinding = getBinding(target, BINDING_KEY);

        assertThat(targetBinding.getOperationNames(AppOperationType.ACTION)).isEmpty();

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(promotion.getReason()).isEqualTo(PROVIDER_START_FAILED);
        assertThat(promotion.getAppDeploymentId()).isNotNull();
    }

    @Test
    void testPromoteWithAStaleHashWritesNothing() {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        assertErrorType(() -> promote(hash), EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNothingWritten(target, List.of(LEGACY_BINDING_KEY));
    }

    @Test
    void testPromoteAfterABindingWasEditedSinceThePreviewIsStale() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        String hash = previewHash();

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME, OTHER_ACTION_NAME), List.of(),
            false, List.of());

        assertErrorType(() -> promote(hash), EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNothingWritten(target, List.of(LEGACY_BINDING_KEY));

        AppConnection legacyBinding = getBinding(target, LEGACY_BINDING_KEY);

        assertThat(legacyBinding.getOperationNames(AppOperationType.ACTION))
            .containsExactlyInAnyOrder(ACTION_NAME, OTHER_ACTION_NAME);
    }

    @Test
    void testPreviewAndPromoteRefuseATerminatedSource() {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        appInstanceService.updateStatus(source.getId(), AppInstanceStatus.TERMINATED);

        assertErrorType(this::previewHash, AppErrorType.APP_PROMOTION_TARGET_INVALID);
        assertErrorType(() -> promote(hash), AppErrorType.APP_PROMOTION_TARGET_INVALID);

        assertNothingWritten(target, List.of());
    }

    @Test
    void testPromoteIntoANewTargetRefusesASuggestedConnectionThatLostConnectionEdit() {
        String hash = previewHash();

        doReturn(false).when(permissionService)
            .hasResourceScope(productionConnectionId, "Connection", CONNECTION_EDIT);

        assertErrorType(() -> promote(hash), EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        Optional<AppInstance> target =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), Environment.PRODUCTION);

        assertThat(target).isEmpty();
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();
    }

    @Test
    void testPromoteIntoATargetRefusesASuggestedConnectionThatLostConnectionEdit() {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        doReturn(false).when(permissionService)
            .hasResourceScope(productionConnectionId, "Connection", CONNECTION_EDIT);

        assertErrorType(() -> promote(hash), EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNothingWritten(target, List.of());
    }

    @Test
    void testPromoteWithoutHashRefusesAcknowledgedChanges() {
        AppInstance target = createLinkedTarget(true);

        assertErrorType(() -> promote(null), AppErrorType.APP_PROMOTION_ACKNOWLEDGEMENT_REQUIRED);

        assertNothingWritten(target, List.of());
    }

    @Test
    void testPromoteWithoutHashOfANewTargetCreatesNothing() {
        assertErrorType(() -> promote(null), AppErrorType.APP_PROMOTION_ACKNOWLEDGEMENT_REQUIRED);

        Optional<AppInstance> target =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), Environment.PRODUCTION);

        assertThat(target).isEmpty();
    }

    @Test
    void testPromoteOfAnotherVersionThanPreviewedIsStale() {
        AppInstance target = createLinkedTarget(true);

        AppVersion otherAppVersion = createAppVersion("2.0", "main");

        String hash = previewHash();

        assertErrorType(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), hash,
                appVersionParameters(otherAppVersion)),
            EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNothingWritten(target, List.of());
    }

    @Test
    void testPromoteRechecksConnectionEditOnWidenedBindingsRefusingARetarget() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        String hash = previewHash();

        doReturn(false).when(permissionService)
            .hasResourceScope(otherProductionConnectionId, "Connection", CONNECTION_EDIT);

        assertErrorType(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION,
                Map.of(stagingConnectionId, otherProductionConnectionId), hash),
            EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID);

        assertNothingWritten(target, List.of(BINDING_KEY));

        AppConnection targetBinding = getBinding(target, BINDING_KEY);

        assertThat(targetBinding.getConnectionId()).isEqualTo(productionConnectionId);
    }

    @Test
    void testPromoteRechecksConnectionEditOnWidenedBindingsRefusingTheCurrentConnection() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(target, BINDING_KEY, productionConnectionId, List.of(), List.of(), false, List.of());

        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        Map<Long, Long> connectionMappings = Map.of(stagingConnectionId, otherProductionConnectionId);

        doReturn(false).when(permissionService)
            .hasResourceScope(productionConnectionId, "Connection", CONNECTION_EDIT);

        AppInstancePromotionPlan plan = appInstancePromotionPlanner.plan(
            source, appInstanceService.getAppInstance(target.getId()), Environment.PRODUCTION, appVersion,
            connectionMappings);

        assertThat(planLines(plan)).contains(
            "UPDATE APP_CONNECTION " + BINDING_KEY, "CREATE APP_CONNECTION_OPERATION " + BINDING_KEY + "#" +
                ACTION_NAME);

        assertThatThrownBy(() -> appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, connectionMappings,
            plan.destructiveChangesHash()))
                .isInstanceOf(AccessDeniedException.class);

        assertNothingWritten(target, List.of(BINDING_KEY));

        AppConnection targetBinding = getBinding(target, BINDING_KEY);

        assertThat(targetBinding.getConnectionId()).isEqualTo(productionConnectionId);
        assertThat(targetBinding.getOperationNames(AppOperationType.ACTION)).isEmpty();
    }

    @Test
    void testPreviewWithAMappingMatchesThePromoteHash() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        Map<Long, Long> connectionMappings = Map.of(stagingConnectionId, otherProductionConnectionId);

        String hash = previewHash(connectionMappings);

        assertThat(hash).isNotEqualTo(previewHash());

        assertErrorType(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION,
                Map.of(stagingConnectionId, productionConnectionId), hash),
            EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertNothingWritten(target, List.of(BINDING_KEY));

        AppConnection unchangedBinding = getBinding(target, BINDING_KEY);

        assertThat(unchangedBinding.getConnectionId()).isEqualTo(productionConnectionId);

        stubAppDeploymentProvider.answer(AppDeploymentStatus.READY);

        EnvironmentPromotionResult result = appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, connectionMappings, hash);

        assertThat(result.targetId()).isEqualTo(target.getId());
        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);

        AppConnection retargetedBinding = getBinding(target, BINDING_KEY);

        assertThat(retargetedBinding.getConnectionId()).isEqualTo(otherProductionConnectionId);
    }

    @Test
    void testPreviewWithAMappingOfANewBindingMatchesThePromoteHash() {
        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        Map<Long, Long> connectionMappings = Map.of(stagingConnectionId, otherProductionConnectionId);

        String hash = previewHash(connectionMappings);

        assertThat(hash).isNotEqualTo(previewHash());

        assertErrorType(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), hash),
            EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE);

        assertThat(appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), Environment.PRODUCTION))
            .isEmpty();

        EnvironmentPromotionResult result = appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, connectionMappings, hash);

        assertThat(result.created()).isTrue();

        AppInstance target = appInstanceService.getAppInstance(result.targetId());

        AppConnection createdBinding = getBinding(target, BINDING_KEY);

        assertThat(createdBinding.getConnectionId()).isEqualTo(otherProductionConnectionId);
    }

    @Test
    void testPreviewRefusesAMappingOfAConnectionOutsideTheSource() {
        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        assertErrorType(
            () -> previewHash(Map.of(productionConnectionId, otherProductionConnectionId)),
            EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID);
    }

    @Test
    void testPreviewRefusesAMalformedMapping() {
        String stagingMappingKey = AppInstancePromotionContributor.CONNECTION_MAPPING_PARAMETER_PREFIX +
            stagingConnectionId;

        for (Map<String, String> parameters : List.of(
            Map.of(AppInstancePromotionContributor.CONNECTION_MAPPING_PARAMETER_PREFIX + "abc",
                String.valueOf(productionConnectionId)),
            Map.of(AppInstancePromotionContributor.CONNECTION_MAPPING_PARAMETER_PREFIX,
                String.valueOf(productionConnectionId)),
            Map.of(stagingMappingKey, "abc"), Map.of(stagingMappingKey, ""))) {

            assertErrorType(
                () -> appInstancePromotionContributor.preview(
                    source.getId(), Environment.STAGING, Environment.PRODUCTION, parameters),
                EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID);
        }

        Map<String, String> duplicatedParameters = Map.of(
            stagingMappingKey, String.valueOf(productionConnectionId),
            AppInstancePromotionContributor.CONNECTION_MAPPING_PARAMETER_PREFIX + "0" + stagingConnectionId,
            String.valueOf(productionConnectionId));

        assertErrorType(
            () -> appInstancePromotionContributor.preview(
                source.getId(), Environment.STAGING, Environment.PRODUCTION, duplicatedParameters),
            EnvironmentPromotionErrorType.PARAMETER_DUPLICATED);
    }

    @Test
    void testPreviewRefusesARetargetMappingWithoutConnectionEdit() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        doReturn(false).when(permissionService)
            .hasResourceScope(otherProductionConnectionId, "Connection", CONNECTION_EDIT);

        assertErrorType(
            () -> previewHash(Map.of(stagingConnectionId, otherProductionConnectionId)),
            EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID);
    }

    @Test
    void testPromoteRefusesWhileADeploymentIsInProgress() {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        deploy(target, appVersion, AppDeploymentStatus.QUEUED);

        assertErrorType(() -> promote(hash), AppErrorType.APP_DEPLOYMENT_IN_PROGRESS);

        assertThat(bindingKeys(target)).isEmpty();
        assertThat(promotionIds(target)).isEmpty();
    }

    @Test
    void testPromoteRefusesWhileAPromotionIsDeploying() {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        AppInstancePromotion deployingPromotion = new AppInstancePromotion();

        deployingPromotion.setAppVersionId(appVersion.getId());
        deployingPromotion.setChanges(Map.of());
        deployingPromotion.setSourceAppInstanceId(source.getId());
        deployingPromotion.setStatus(AppInstancePromotionStatus.DEPLOYING);
        deployingPromotion.setTargetAppInstanceId(target.getId());

        appInstancePromotionService.create(deployingPromotion);

        assertErrorType(() -> promote(hash), AppErrorType.APP_PROMOTION_IN_PROGRESS);

        assertThat(bindingKeys(target)).isEmpty();
        assertThat(promotionIds(target)).hasSize(1);
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();
    }

    @Test
    void testConcurrentPromotesOfOneTargetLetOneWin() throws ExecutionException, InterruptedException {
        AppInstance target = createLinkedTarget(true);

        String hash = previewHash();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(2);

        List<EnvironmentPromotionResult> results = new CopyOnWriteArrayList<>();
        List<Exception> failures = new CopyOnWriteArrayList<>();

        Callable<Void> promoteTask = () -> {
            SecurityContextHolder.setContext(securityContext);

            try {
                if (!startLatch.await(30, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("The promotes were not started");
                }

                results.add(promote(hash));
            } catch (InterruptedException | RuntimeException exception) {
                failures.add(exception);
            } finally {
                SecurityContextHolder.clearContext();

                doneLatch.countDown();
            }

            return null;
        };

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<Void> firstPromote = executorService.submit(promoteTask);
            Future<Void> secondPromote = executorService.submit(promoteTask);

            startLatch.countDown();

            boolean finished = doneLatch.await(60, TimeUnit.SECONDS);

            assertThat(finished).isTrue();
            assertThat(firstPromote.get()).isNull();
            assertThat(secondPromote.get()).isNull();
        } finally {
            executorService.shutdownNow();
        }

        assertThat(results).hasSize(1);
        assertThat(failures).singleElement()
            .isInstanceOf(ConfigurationException.class)
            .satisfies(
                failure -> assertErrorType((ConfigurationException) failure, AppErrorType.APP_PROMOTION_IN_PROGRESS));

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.DEPLOYING);
        assertThat(stubAppDeploymentProvider.getDeployCount()).isEqualTo(1);
    }

    @Test
    void testPromoteCreatesASuspendedTargetWithSignInOff() {
        appInstanceService.update(source.getId(), null, AppHostingTarget.VERCEL, null);
        appInstanceService.updateVisibility(source.getId(), ResourceVisibility.PRIVATE);

        EnvironmentPromotionResult result = promote(previewHash());

        assertThat(result.created()).isTrue();

        AppInstance target = appInstanceService.getAppInstance(result.targetId());

        assertThat(target.getStatus()).isEqualTo(AppInstanceStatus.SUSPENDED);
        assertThat(target.getUserAuthMode()).isEqualTo(AppUserAuthMode.NONE);
        assertThat(target.getHostingTarget()).isEqualTo(AppHostingTarget.VERCEL);
        assertThat(target.getVisibility()).isEqualTo(ResourceVisibility.PRIVATE);
        assertThat(target.getLineageUuid()).isEqualTo(source.getLineageUuid());
        assertThat(target.getEnvironment()).isEqualTo(Environment.PRODUCTION);
        assertThat(target.getWorkspaceId()).isEqualTo(workspaceId);
        assertThat(target.getName()).isEqualTo(source.getName());
        assertThat(target.getOwnerUserId()).isEqualTo(1L);
        assertThat(target.getUrl()).isNull();
        assertThat(target.getDeploymentConnectionId()).isNull();

        AppConnection createdBinding = getBinding(target, BINDING_KEY);

        assertThat(createdBinding.getConnectionId()).isEqualTo(productionConnectionId);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();
    }

    @Test
    void testPromoteOfANewTargetRefusesATakenName() {
        createAppInstance(Environment.PRODUCTION);

        String hash = previewHash();

        assertErrorType(() -> promote(hash), EnvironmentPromotionErrorType.TARGET_NAME_CONFLICT);

        Optional<AppInstance> target =
            appInstanceService.fetchAppInstanceByLineage(source.getLineageUuid(), Environment.PRODUCTION);

        assertThat(target).isEmpty();
    }

    @Test
    void testPromoteIntoATargetWithoutProviderIsBindingsOnly() {
        AppInstance target = createLinkedTarget(false);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        promote(previewHash());

        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(promotion.getAppDeploymentId()).isNull();
        assertThat(pendingChangeLines(promotion)).containsExactly("DELETE APP_CONNECTION " + LEGACY_BINDING_KEY);
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();
    }

    @Test
    void testPromoteRecordsTheBindingVersionAfterWideningForDeferredChanges() {
        AppInstance target = createLinkedTarget(false);

        long otherProductionConnectionId = createConnection(COMPONENT_NAME, "hubspot-other", Environment.PRODUCTION);

        AppConnection targetBinding = appConnectionService.bind(
            target, BINDING_KEY, otherProductionConnectionId, List.of(), List.of(), false, List.of());

        Map<Long, Long> connectionMappings = Map.of(stagingConnectionId, productionConnectionId);

        AppInstancePromotionPlan plan = appInstancePromotionPlanner.plan(
            source, appInstanceService.getAppInstance(target.getId()), Environment.PRODUCTION, appVersion,
            connectionMappings);

        appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, connectionMappings,
            plan.destructiveChangesHash());

        AppConnection widenedBinding = getBinding(target, BINDING_KEY);

        assertThat(widenedBinding.getVersion()).isGreaterThan(targetBinding.getVersion());
        assertThat(widenedBinding.getConnectionId()).isEqualTo(otherProductionConnectionId);
        assertThat(widenedBinding.getOperationNames(AppOperationType.ACTION)).containsExactly(ACTION_NAME);

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(pendingChanges(promotion)).singleElement()
            .satisfies(pendingChange -> {
                assertThat(pendingChange.get("kind")).isEqualTo("UPDATE");
                assertThat(((Number) pendingChange.get("bindingVersion")).longValue())
                    .isEqualTo(widenedBinding.getVersion());
            });
    }

    @Test
    void testNewPromoteSupersedesABindingsOnlyPromotion() {
        AppInstance target = createLinkedTarget(false);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        promote(previewHash());

        promote(previewHash());

        List<Long> promotionIds = promotionIds(target);

        assertThat(promotionIds).hasSize(2);

        AppInstancePromotion supersededPromotion = appInstancePromotionService.getPromotion(promotionIds.get(0));

        assertThat(supersededPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.FAILED);
        assertThat(supersededPromotion.getReason()).isEqualTo("superseded");
        assertThat(pendingChangeLines(supersededPromotion)).isEmpty();

        AppInstancePromotion newPromotion = appInstancePromotionService.getPromotion(promotionIds.get(1));

        assertThat(newPromotion.getStatus()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(pendingChangeLines(newPromotion)).containsExactly("DELETE APP_CONNECTION " + LEGACY_BINDING_KEY);
        assertThat(bindingKeys(target)).containsExactlyInAnyOrder(BINDING_KEY, LEGACY_BINDING_KEY);
    }

    @Test
    void testPromoteOfTheAlreadyLiveVersionSkipsTheDeploy() {
        AppInstance target = createLinkedTarget(true);

        appConnectionService.bind(
            target, LEGACY_BINDING_KEY, productionConnectionId, List.of(ACTION_NAME), List.of(), false, List.of());

        deploy(target, appVersion, AppDeploymentStatus.READY);

        promote(previewHash());

        assertThat(bindingKeys(target)).containsExactly(BINDING_KEY);
        assertThat(appDeploymentService.getAppDeployments(target.getId(), 10)).hasSize(1);
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();

        AppInstancePromotion promotion = singlePromotion(target);

        assertThat(promotion.getStatus()).isEqualTo(AppInstancePromotionStatus.COMPLETED);
        assertThat(pendingChangeLines(promotion)).isEmpty();

        verify(deploymentFacadeSpy(), times(0)).deploy(anyLong(), anyLong());
    }

    @Test
    void testPromoteRefusesAVersionWithoutGitRefForAProvider() {
        AppInstance target = createLinkedTarget(true);

        AppVersion untrackedAppVersion = createAppVersion("2.0", null);

        Map<String, String> parameters = appVersionParameters(untrackedAppVersion);

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, parameters);

        assertErrorType(
            () -> appInstancePromotionContributor.promote(
                source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(),
                preview.destructiveChangesHash(), parameters),
            AppErrorType.APP_DEPLOYMENT_PROVIDER_UNAVAILABLE);

        assertNothingWritten(target, List.of());
    }

    private void assertNothingWritten(AppInstance target, List<String> expectedBindingKeys) {
        assertThat(bindingKeys(target)).containsExactlyInAnyOrderElementsOf(expectedBindingKeys);
        assertThat(promotionIds(target)).isEmpty();
        assertThat(appDeploymentService.getAppDeployments(target.getId(), 10)).isEmpty();
        assertThat(stubAppDeploymentProvider.getDeployCount()).isZero();
    }

    private AppDeploymentFacade deploymentFacadeSpy() {
        return AopTestUtils.getUltimateTargetObject(appDeploymentFacade);
    }

    private List<String> bindingKeys(AppInstance appInstance) {
        return appConnectionService.getBindings(appInstance.getId())
            .stream()
            .map(AppConnection::getBindingKey)
            .toList();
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

    private AppVersion createAppVersion(String name, String gitRef) {
        AppVersion createdAppVersion = new AppVersion();

        createdAppVersion.setAppId(appId);
        createdAppVersion.setGitRef(gitRef);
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

    private long createWorkspace() {
        Long createdWorkspaceId = jdbcTemplate.queryForObject(
            "INSERT INTO workspace (name, created_by, created_date, last_modified_by, last_modified_date, version) " +
                "VALUES ('test-workspace', 'test', now(), 'test', now(), 1) RETURNING id",
            Long.class);

        return Objects.requireNonNull(createdWorkspaceId, "id");
    }

    private void deploy(AppInstance appInstance, AppVersion deployedAppVersion, AppDeploymentStatus status) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setAppInstanceId(appInstance.getId());
        appDeployment.setAppVersionId(deployedAppVersion.getId());
        appDeployment.setProvider(AppDeploymentProviderType.EXTERNAL);
        appDeployment.setStatus(status);

        AppDeployment createdAppDeployment = appDeploymentService.create(appDeployment);

        if (status == AppDeploymentStatus.READY) {
            appInstanceService.updateCurrentAppDeployment(appInstance.getId(), createdAppDeployment.getId());
        }
    }

    private AppConnection getBinding(AppInstance appInstance, String bindingKey) {
        Optional<AppConnection> binding = appConnectionService.fetchBinding(appInstance.getId(), bindingKey);

        assertThat(binding).isPresent();

        return binding.get();
    }

    private static List<Map<?, ?>> pendingChanges(AppInstancePromotion promotion) {
        Map<String, ?> changes = promotion.getChanges();

        Object pendingChanges = changes.get("pendingChanges");

        assertThat(pendingChanges).isInstanceOf(List.class);

        List<Map<?, ?>> pendingChangeMaps = new ArrayList<>();

        for (Object pendingChange : (List<?>) pendingChanges) {
            pendingChangeMaps.add((Map<?, ?>) pendingChange);
        }

        return pendingChangeMaps;
    }

    private static List<String> pendingChangeLines(AppInstancePromotion promotion) {
        return pendingChanges(promotion).stream()
            .map(pendingChange -> pendingChange.get("kind") + " " + pendingChange.get("assetType") + " " +
                pendingChange.get("key"))
            .toList();
    }

    private static List<String> planLines(AppInstancePromotionPlan plan) {
        return plan.promotionChanges()
            .stream()
            .map(change -> change.kind() + " " + change.assetType() + " " + change.key())
            .toList();
    }

    private EnvironmentPromotionResult promote(String hash) {
        return appInstancePromotionContributor.promote(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, Map.of(), hash);
    }

    private List<Long> promotionIds(AppInstance target) {
        return jdbcTemplate.queryForList(
            "SELECT id FROM app_instance_promotion WHERE target_app_instance_id = ? ORDER BY id", Long.class,
            target.getId());
    }

    private String previewHash() {
        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION);

        return preview.destructiveChangesHash();
    }

    private String previewHash(Map<Long, Long> connectionMappings) {
        Map<String, String> parameters = new LinkedHashMap<>();

        for (Map.Entry<Long, Long> connectionMapping : connectionMappings.entrySet()) {
            parameters.put(
                AppInstancePromotionContributor.CONNECTION_MAPPING_PARAMETER_PREFIX + connectionMapping.getKey(),
                String.valueOf(connectionMapping.getValue()));
        }

        EnvironmentPromotionPreview preview = appInstancePromotionContributor.preview(
            source.getId(), Environment.STAGING, Environment.PRODUCTION, parameters);

        return preview.destructiveChangesHash();
    }

    private AppInstancePromotion singlePromotion(AppInstance target) {
        List<Long> promotionIds = promotionIds(target);

        assertThat(promotionIds).hasSize(1);

        return appInstancePromotionService.getPromotion(promotionIds.getFirst());
    }

    private static Map<String, String> appVersionParameters(AppVersion parameterAppVersion) {
        return Map.of(
            AppInstancePromotionContributor.APP_VERSION_ID_PARAMETER, String.valueOf(parameterAppVersion.getId()));
    }

    private static void assertErrorType(ConfigurationException configurationException, ErrorType errorType) {
        assertThat(configurationException.getEntityClass()).isEqualTo(errorType.getErrorClass());
        assertThat(configurationException.getErrorKey()).isEqualTo(errorType.getErrorKey());
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, ErrorType errorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertErrorType((ConfigurationException) exception, errorType));
    }
}
