/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.TWO_WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_B;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newApp;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newAppInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstancePromotion;
import com.bytechef.ee.automation.app.domain.AppInstancePromotionStatus;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppInstanceDTO;
import com.bytechef.ee.automation.app.dto.AppInstancePromotionDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstancePromotionHook;
import com.bytechef.ee.automation.app.service.AppInstancePromotionService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.ee.automation.configuration.service.WorkspaceUserService;
import com.bytechef.ee.platform.resource.grant.service.ResourceGrantService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.security.domain.ResourceVisibility;
import com.bytechef.platform.user.service.UserService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs linking, unlinking and listing of promotion targets through real Spring method security, the production
 * expression root and permission evaluator and the EE visibility resolver (see
 * {@link AppAuthorizationTestConfiguration}). The instance service is an in-memory stand-in over the instances of one
 * test, so the lineage rules run against the same reads the production service answers.
 *
 * <p>
 * The source lives in DEVELOPMENT and the target in PRODUCTION, both in workspace A, unless a test says otherwise.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppInstanceFacadeIntTest {

    private static final long OTHER_APP = 12L;
    private static final long SOURCE_ID = 61L;
    private static final long TARGET_ID = 62L;
    private static final long OTHER_ID = 63L;

    private static final UUID SMALLER_LINEAGE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID LARGER_LINEAGE = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID THIRD_LINEAGE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    private final List<AppInstance> appInstances = new ArrayList<>();
    private final List<AppInstancePromotion> appInstancePromotions = new ArrayList<>();

    @Autowired
    private AppInstanceFacade appInstanceFacade;

    @Autowired
    private AppInstancePromotionHook appInstancePromotionHook;

    @Autowired
    private AppInstancePromotionService appInstancePromotionService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ResourceGrantService resourceGrantService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @Autowired
    private WorkspaceUserService workspaceUserService;

    @BeforeEach
    void beforeEach() {
        appInstances.clear();
        appInstancePromotions.clear();

        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, userService, workspaceConnectionRepository,
            workspaceUserRepository);
        AppAuthorizationFixture.stubMembership(workspaceUserService);
        AppAuthorizationFixture.stubGrants(resourceGrantService);

        when(appService.fetchApp(OTHER_APP)).thenReturn(Optional.of(newApp(OTHER_APP, ResourceVisibility.WORKSPACE)));
        when(appService.getApp(OTHER_APP)).thenReturn(newApp(OTHER_APP, ResourceVisibility.WORKSPACE));
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testLinkGivesTheTargetTheSourceLineage() {
        AppInstance source = register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        AppInstance target = register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        AppInstanceDTO linkedTarget = appInstanceFacade.linkPromotionTarget(SOURCE_ID, TARGET_ID);

        assertThat(linkedTarget.id()).isEqualTo(TARGET_ID);
        assertThat(target.getLineageUuid()).isEqualTo(source.getLineageUuid());

        verify(appInstanceService).updateLineage(TARGET_ID, SMALLER_LINEAGE);
    }

    @Test
    void testLinkLocksBothLineagesInAscendingOrderThenTheTarget() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, LARGER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        appInstanceFacade.linkPromotionTarget(SOURCE_ID, TARGET_ID);

        InOrder inOrder = inOrder(appInstanceService);

        inOrder.verify(appInstanceService)
            .lockLineage(SMALLER_LINEAGE);
        inOrder.verify(appInstanceService)
            .lockLineage(LARGER_LINEAGE);
        inOrder.verify(appInstanceService)
            .lockAppInstance(TARGET_ID);
        inOrder.verify(appInstanceService)
            .updateLineage(TARGET_ID, LARGER_LINEAGE);
    }

    @Test
    void testLinkRejectsATargetOfAnotherApp() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, OTHER_APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "another app");
    }

    @Test
    void testLinkRejectsATargetOfTheSameEnvironment() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "same environment");
    }

    @Test
    void testLinkRejectsATargetOfAnotherWorkspace() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_B, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(TWO_WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "another workspace");
    }

    @Test
    void testLinkRejectsATargetThatSharesItsLineage() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);
        register(OTHER_ID, APP, WORKSPACE_A, Environment.STAGING, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "shares its lineage");
    }

    @Test
    void testLinkRejectsATerminatedTarget() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);

        AppInstance target = register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        target.setStatus(AppInstanceStatus.TERMINATED);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "terminated");
    }

    @Test
    void testLinkRejectsAnExistingCounterpartInTheTargetEnvironment() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);
        register(OTHER_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        assertTargetInvalid(SOURCE_ID, TARGET_ID, "counterpart");
    }

    @Test
    void testUnlinkGivesAFreshLineage() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);

        AppInstance target = register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);

        stubInstanceService();
        authenticate(WORKSPACE_ADMIN);

        AppInstanceDTO unlinkedTarget = appInstanceFacade.unlinkPromotionTarget(TARGET_ID);

        assertThat(unlinkedTarget.id()).isEqualTo(TARGET_ID);
        assertThat(target.getLineageUuid()).isNotNull()
            .isNotEqualTo(SMALLER_LINEAGE);

        InOrder inOrder = inOrder(appInstanceService);

        inOrder.verify(appInstanceService)
            .lockLineage(SMALLER_LINEAGE);
        inOrder.verify(appInstanceService)
            .lockAppInstance(TARGET_ID);
        inOrder.verify(appInstanceService)
            .updateLineage(eq(TARGET_ID), any(UUID.class));
    }

    @Test
    void testLinkNeedsAppManageOnBoth() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(PRODUCTION_VIEWER);

        assertThatThrownBy(() -> appInstanceFacade.linkPromotionTarget(SOURCE_ID, TARGET_ID))
            .as("APP_MANAGE on the source only")
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appInstanceFacade.linkPromotionTarget(TARGET_ID, SOURCE_ID))
            .as("APP_MANAGE on the target only")
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appInstanceFacade.unlinkPromotionTarget(TARGET_ID))
            .isInstanceOf(AccessDeniedException.class);

        verify(appInstanceService, never()).updateLineage(anyLong(), any());
        verify(appInstanceService, never()).lockLineage(any());

        authenticate(WORKSPACE_ADMIN);

        appInstanceFacade.linkPromotionTarget(SOURCE_ID, TARGET_ID);

        verify(appInstanceService).updateLineage(TARGET_ID, SMALLER_LINEAGE);
    }

    @Test
    void testGetPromotionTargetsListsOnlyUnlinkedInstancesOfThatEnvironment() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);
        register(OTHER_ID, APP, WORKSPACE_A, Environment.PRODUCTION, THIRD_LINEAGE);
        register(64L, APP, WORKSPACE_A, Environment.PRODUCTION,
            UUID.fromString("00000000-0000-0000-0000-000000000004"));
        register(65L, APP, WORKSPACE_A, Environment.STAGING, UUID.fromString("00000000-0000-0000-0000-000000000005"));
        register(66L, APP, WORKSPACE_B, Environment.PRODUCTION,
            UUID.fromString("00000000-0000-0000-0000-000000000006"));
        register(67L, APP, WORKSPACE_A, Environment.PRODUCTION,
            UUID.fromString("00000000-0000-0000-0000-000000000007"));
        register(68L, APP, WORKSPACE_A, Environment.DEVELOPMENT, THIRD_LINEAGE);

        appInstances.stream()
            .filter(appInstance -> appInstance.getId() == 64L)
            .forEach(appInstance -> appInstance.setStatus(AppInstanceStatus.TERMINATED));
        appInstances.stream()
            .filter(appInstance -> appInstance.getId() == 67L)
            .forEach(appInstance -> appInstance.setVisibility(ResourceVisibility.PRIVATE));

        stubInstanceService();
        authenticate(VIEWER);

        List<AppInstanceDTO> promotionTargets = appInstanceFacade.getPromotionTargets(
            SOURCE_ID, Environment.PRODUCTION);

        assertThat(promotionTargets).extracting(AppInstanceDTO::id)
            .as("the unlinked, live, readable instances of the environment and workspace")
            .containsExactly(TARGET_ID);
    }

    @Test
    void testGetLinkedAppInstancesListsTheOtherInstancesOfTheLineage() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);
        register(OTHER_ID, APP, WORKSPACE_A, Environment.STAGING, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(VIEWER);

        assertThat(appInstanceFacade.getLinkedAppInstances(SOURCE_ID)).extracting(AppInstanceDTO::id)
            .containsExactly(TARGET_ID);
        assertThat(appInstanceFacade.getLinkedAppInstances(OTHER_ID)).isEmpty();
    }

    @Test
    void testGetLinkedAppInstancesOmitsInstancesTheCallerCannotRead() {
        register(SOURCE_ID, APP, WORKSPACE_A, Environment.DEVELOPMENT, SMALLER_LINEAGE);

        AppInstance target = register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, SMALLER_LINEAGE);

        target.setVisibility(ResourceVisibility.PRIVATE);

        stubInstanceService();
        authenticate(VIEWER);

        assertThat(appInstanceFacade.getLinkedAppInstances(SOURCE_ID)).isEmpty();

        authenticate(WORKSPACE_ADMIN);

        assertThat(appInstanceFacade.getLinkedAppInstances(SOURCE_ID)).extracting(AppInstanceDTO::id)
            .containsExactly(TARGET_ID);
    }

    @Test
    void testGetPendingPromotionReturnsTheOpenOne() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        addPromotion(1L, TARGET_ID, AppInstancePromotionStatus.FAILED, false);
        addPromotion(2L, TARGET_ID, AppInstancePromotionStatus.BINDINGS_ONLY, false);
        addPromotion(3L, TARGET_ID, AppInstancePromotionStatus.COMPLETED, false);

        stubInstanceService();
        stubPromotionService();
        authenticate(VIEWER);

        AppInstancePromotionDTO appInstancePromotionDTO = appInstanceFacade.getPendingPromotion(TARGET_ID)
            .orElseThrow();

        assertThat(appInstancePromotionDTO.id()).isEqualTo(2L);
        assertThat(appInstancePromotionDTO.status()).isEqualTo(AppInstancePromotionStatus.BINDINGS_ONLY);
        assertThat(appInstancePromotionDTO.ciDeployRequired()).isTrue();
        assertThat(appInstancePromotionDTO.version()
            .name()).isEqualTo("1.0");
    }

    @Test
    void testGetPendingPromotionReturnsAnUndismissedFailedOne() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        addPromotion(1L, TARGET_ID, AppInstancePromotionStatus.FAILED, true);
        addPromotion(2L, TARGET_ID, AppInstancePromotionStatus.FAILED, false);

        stubInstanceService();
        stubPromotionService();
        authenticate(VIEWER);

        assertThat(appInstanceFacade.getPendingPromotion(TARGET_ID)).map(AppInstancePromotionDTO::id)
            .contains(2L);
    }

    @Test
    void testGetPendingPromotionNeedsAppView() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        addPromotion(1L, TARGET_ID, AppInstancePromotionStatus.DEPLOYING, false);

        stubInstanceService();
        stubPromotionService();
        authenticate(OUTSIDER);

        assertThatThrownBy(() -> appInstanceFacade.getPendingPromotion(TARGET_ID))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testDismissHidesAFailedPromotion() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        addPromotion(1L, TARGET_ID, AppInstancePromotionStatus.FAILED, false);

        stubInstanceService();
        stubPromotionService();
        authenticate(WORKSPACE_ADMIN);

        assertThat(appInstanceFacade.getPendingPromotion(TARGET_ID)).isPresent();

        appInstanceFacade.dismissPromotion(TARGET_ID, 1L);

        assertThat(appInstanceFacade.getPendingPromotion(TARGET_ID)).isEmpty();

        InOrder inOrder = inOrder(appInstanceService, appInstancePromotionService);

        inOrder.verify(appInstanceService)
            .lockAppInstance(TARGET_ID);
        inOrder.verify(appInstancePromotionService)
            .update(appInstancePromotions.getFirst());
    }

    @Test
    void testDismissNeedsAppManage() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        addPromotion(1L, TARGET_ID, AppInstancePromotionStatus.FAILED, false);

        stubInstanceService();
        stubPromotionService();
        authenticate(VIEWER);

        assertThatThrownBy(() -> appInstanceFacade.dismissPromotion(TARGET_ID, 1L))
            .isInstanceOf(AccessDeniedException.class);

        verify(appInstancePromotionService, never()).update(any());
    }

    @Test
    void testDropNeedsAppManage() {
        register(TARGET_ID, APP, WORKSPACE_A, Environment.PRODUCTION, LARGER_LINEAGE);

        stubInstanceService();
        authenticate(VIEWER);

        assertThatThrownBy(() -> appInstanceFacade.dropPendingPromotion(TARGET_ID))
            .isInstanceOf(AccessDeniedException.class);

        verify(appInstancePromotionHook, never()).dropPendingPromotion(anyLong());

        authenticate(WORKSPACE_ADMIN);

        appInstanceFacade.dropPendingPromotion(TARGET_ID);

        verify(appInstancePromotionHook).dropPendingPromotion(TARGET_ID);
        verify(appInstanceService, never()).lockAppInstance(anyLong());
    }

    private void addPromotion(long id, long targetId, AppInstancePromotionStatus status, boolean dismissed) {
        AppInstancePromotion appInstancePromotion = new AppInstancePromotion();

        appInstancePromotion.setAppVersionId(7L);
        appInstancePromotion.setCreatedDate(Instant.parse("2026-12-02T10:00:00Z"));
        appInstancePromotion.setDismissed(dismissed);
        appInstancePromotion.setId(id);
        appInstancePromotion.setStatus(status);
        appInstancePromotion.setTargetAppInstanceId(targetId);

        appInstancePromotions.add(appInstancePromotion);
    }

    private void assertTargetInvalid(long sourceId, long targetId, String messagePart) {
        assertThatThrownBy(() -> appInstanceFacade.linkPromotionTarget(sourceId, targetId))
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> {
                    assertThat(configurationException.getErrorKey())
                        .isEqualTo(AppErrorType.APP_PROMOTION_TARGET_INVALID.getErrorKey());
                    assertThat(configurationException.getMessage()).contains(messagePart);
                });

        verify(appInstanceService, never()).updateLineage(anyLong(), any());
    }

    private AppInstance register(long id, long appId, long workspaceId, Environment environment, UUID lineageUuid) {
        AppInstance appInstance = newAppInstance(id, appId, workspaceId, WORKSPACE_ADMIN);

        appInstance.setEnvironment(environment);
        appInstance.setLineageUuid(lineageUuid);
        appInstance.setName("instance-" + id);

        appInstances.add(appInstance);

        return appInstance;
    }

    private void stubPromotionService() {
        AppVersion appVersion = new AppVersion();

        appVersion.setId(7L);
        appVersion.setAppId(APP);
        appVersion.setName("1.0");

        when(appVersionService.getAppVersion(7L)).thenReturn(appVersion);

        when(appInstancePromotionService.fetchLatestVisiblePromotion(anyLong())).thenAnswer(invocation -> {
            long targetId = invocation.getArgument(0);

            return appInstancePromotions.stream()
                .filter(promotion -> promotion.getTargetAppInstanceId() == targetId)
                .filter(promotion -> promotion.getStatus()
                    .isOpen()
                    || (promotion.getStatus() == AppInstancePromotionStatus.FAILED && !promotion.isDismissed()))
                .reduce((first, second) -> second);
        });
        when(appInstancePromotionService.getPromotion(anyLong())).thenAnswer(invocation -> {
            long id = invocation.getArgument(0);

            return appInstancePromotions.stream()
                .filter(promotion -> promotion.getId() == id)
                .findFirst()
                .orElseThrow();
        });
        when(appInstancePromotionService.update(any(AppInstancePromotion.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubInstanceService() {
        for (AppInstance appInstance : appInstances) {
            when(appInstanceService.fetchAppInstance(appInstance.getId())).thenReturn(Optional.of(appInstance));
            when(appInstanceService.getAppInstance(appInstance.getId())).thenReturn(appInstance);
        }

        for (long appId : List.of(APP, OTHER_APP)) {
            when(appInstanceService.getAppInstances(appId)).thenReturn(
                appInstances.stream()
                    .filter(appInstance -> appInstance.getAppId() == appId)
                    .toList());
        }

        when(appInstanceService.fetchAppInstanceByLineage(any(UUID.class), any(Environment.class)))
            .thenAnswer(invocation -> appInstances.stream()
                .filter(appInstance -> appInstance.getLineageUuid()
                    .equals(invocation.getArgument(0)) && appInstance.getEnvironment() == invocation.getArgument(1))
                .findFirst());
        when(appInstanceService.updateLineage(anyLong(), any(UUID.class))).thenAnswer(invocation -> {
            long id = invocation.getArgument(0);

            AppInstance appInstance = appInstances.stream()
                .filter(candidate -> candidate.getId() == id)
                .findFirst()
                .orElseThrow();

            appInstance.setLineageUuid(invocation.getArgument(1));

            return appInstance;
        });
    }
}
