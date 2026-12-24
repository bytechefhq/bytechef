/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.FOREIGN_APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.FOREIGN_APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_ONLY_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_A;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.assertErrorType;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticateAnonymously;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.newAppInstance;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.AppDeployment;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.service.AppDeploymentService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs the {@code @PreAuthorize} guards on {@link AppDeploymentFacadeImpl} through real Spring method security, the
 * production expression root and permission evaluator, the EE {@code PermissionServiceImpl} and the production App and
 * AppInstance resolvers (see {@link AppAuthorizationTestConfiguration}). Every denial is paired with an allowance on
 * the same guard, and every refused write also checks that the facade body never ran.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppDeploymentFacadeAuthorizationIntTest {

    private static final long APP_VERSION = 50L;
    private static final long DEVELOPMENT_APP_INSTANCE = 34L;
    private static final long FOREIGN_APP_VERSION = 51L;

    private static final List<Long> BATCH_APP_INSTANCES = List.of(
        APP_INSTANCE, FOREIGN_APP_INSTANCE, DEVELOPMENT_APP_INSTANCE);

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppDeploymentService appDeploymentService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppMovedLinks appMovedLinks;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, projectRepository, projectService, userService,
            workspaceConnectionRepository, workspaceUserRepository);

        AppInstance developmentAppInstance = newAppInstance(
            DEVELOPMENT_APP_INSTANCE, APP, WORKSPACE_A, WORKSPACE_ADMIN);

        developmentAppInstance.setName("Development");
        developmentAppInstance.setEnvironment(Environment.DEVELOPMENT);

        when(appInstanceService.fetchAppInstance(DEVELOPMENT_APP_INSTANCE))
            .thenReturn(Optional.of(developmentAppInstance));
        when(appInstanceService.getAppInstance(DEVELOPMENT_APP_INSTANCE)).thenReturn(developmentAppInstance);

        for (AppVersion appVersion : List.of(
            newAppVersion(APP_VERSION, APP), newAppVersion(FOREIGN_APP_VERSION, FOREIGN_APP))) {

            when(appVersionService.getAppVersion(appVersion.getId())).thenReturn(appVersion);
            when(appVersionService.fetchAppVersion(appVersion.getAppId(), 1)).thenReturn(Optional.of(appVersion));
        }

        when(appDeploymentService.create(any())).thenAnswer(invocation -> {
            AppDeployment appDeployment = invocation.getArgument(0);

            appDeployment.setId(60L);
            appDeployment.setCreatedBy(WORKSPACE_ADMIN);
            appDeployment.setCreatedDate(Instant.now());

            return appDeployment;
        });
        when(appDeploymentService.getAppDeployments(anyLong(), anyInt())).thenReturn(List.of());
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void testEditorMayRecordAndViewerMayNot() {
        authenticate(VIEWER);

        assertThatThrownBy(() -> recordDeployment(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDeploymentService, never()).create(any());
        verify(appInstanceService, never()).updateCurrentAppDeployment(anyLong(), anyLong());

        assertThat(appDeploymentFacade.getDeployments(APP_INSTANCE, 50)).isEmpty();

        authenticate(EDITOR);

        assertThat(recordDeployment(APP_INSTANCE).id()).isEqualTo(60L);

        verify(appInstanceService).updateCurrentAppDeployment(APP_INSTANCE, 60L);
    }

    @Test
    void testRecordInProductionNeedsProductionRole() {
        authenticate(PRODUCTION_VIEWER);

        assertThatThrownBy(() -> recordDeployment(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDeploymentService, never()).create(any());

        assertThat(appDeploymentFacade.getDeployments(APP_INSTANCE, 50)).isEmpty();
        assertThat(recordDeployment(DEVELOPMENT_APP_INSTANCE).id()).isEqualTo(60L);

        authenticate(DEVELOPMENT_ADMIN);

        assertThatThrownBy(() -> recordDeployment(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(recordDeployment(DEVELOPMENT_APP_INSTANCE).id()).isEqualTo(60L);
    }

    @Test
    void testRecordOnForeignInstanceNeedsDeployInItsOwnWorkspace() {
        authenticate(WORKSPACE_ADMIN);

        assertThatThrownBy(() -> recordDeployment(FOREIGN_APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDeploymentService, never()).create(any());

        authenticate(OUTSIDER);

        assertThat(recordDeployment(FOREIGN_APP_INSTANCE).id()).isEqualTo(60L);
    }

    @Test
    void testListingDeploymentsNeedsViewOnTheInstance() {
        authenticate(OUTSIDER);

        assertErrorType(
            () -> appDeploymentFacade.getDeployments(APP_INSTANCE, 50), AppErrorType.APP_INSTANCE_NOT_FOUND);

        verify(appDeploymentService, never()).getAppDeployments(anyLong(), anyInt());

        authenticate(PRODUCTION_ONLY_VIEWER);

        assertThat(appDeploymentFacade.getDeployments(APP_INSTANCE, 50)).isEmpty();
    }

    @Test
    void testReadingTheCurrentDeploymentNeedsViewOnTheInstance() {
        authenticate(OUTSIDER);

        assertErrorType(
            () -> appDeploymentFacade.getCurrentDeployment(APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);

        verify(appDeploymentService, never()).getAppDeployment(anyLong());

        authenticate(PRODUCTION_ONLY_VIEWER);

        assertThat(appDeploymentFacade.getCurrentDeployment(APP_INSTANCE)).isEmpty();
    }

    @Test
    void testListingTheDeploymentsOfSeveralInstancesLeavesOutTheInstancesTheCallerMayNotSee() {
        stubBatchReads();

        authenticate(WORKSPACE_ADMIN);

        assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50))
            .containsOnlyKeys(APP_INSTANCE, FOREIGN_APP_INSTANCE, DEVELOPMENT_APP_INSTANCE);

        authenticate(DEVELOPMENT_ADMIN);

        assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50))
            .containsOnlyKeys(DEVELOPMENT_APP_INSTANCE);

        authenticate(OUTSIDER);

        assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50))
            .containsOnlyKeys(FOREIGN_APP_INSTANCE);
        assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50)
            .get(FOREIGN_APP_INSTANCE)).extracting(AppDeploymentDTO::appInstanceId)
                .containsOnly(FOREIGN_APP_INSTANCE);

        authenticate(PRODUCTION_ONLY_VIEWER);

        assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50)).containsOnlyKeys(APP_INSTANCE);
    }

    @Test
    void testReadingTheCurrentDeploymentsOfSeveralInstancesLeavesOutTheInstancesTheCallerMayNotSee() {
        stubBatchReads();

        authenticate(WORKSPACE_ADMIN);

        assertThat(appDeploymentFacade.getCurrentDeployments(BATCH_APP_INSTANCES))
            .containsOnlyKeys(APP_INSTANCE, FOREIGN_APP_INSTANCE, DEVELOPMENT_APP_INSTANCE);

        authenticate(DEVELOPMENT_ADMIN);

        assertThat(appDeploymentFacade.getCurrentDeployments(BATCH_APP_INSTANCES))
            .containsOnlyKeys(DEVELOPMENT_APP_INSTANCE);

        authenticate(OUTSIDER);

        assertThat(appDeploymentFacade.getCurrentDeployments(BATCH_APP_INSTANCES))
            .containsOnlyKeys(FOREIGN_APP_INSTANCE);

        authenticateAnonymously();

        assertThatThrownBy(() -> appDeploymentFacade.getCurrentDeployments(BATCH_APP_INSTANCES))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testReadingTheMovedLinksOfSeveralInstancesLeavesOutTheInstancesTheCallerMayNotSee() {
        stubBatchReads();

        when(appMovedLinks.getMovedLinks(anyList())).thenAnswer(invocation -> {
            List<AppInstance> appInstances = invocation.getArgument(0);

            return appInstances.stream()
                .collect(
                    Collectors.toMap(
                        AppInstance::getId, appInstance -> List.of(new MovedLinkDTO("requests", "customer"))));
        });

        authenticate(WORKSPACE_ADMIN);

        assertThat(appDeploymentFacade.getMovedLinks(BATCH_APP_INSTANCES))
            .containsOnlyKeys(APP_INSTANCE, FOREIGN_APP_INSTANCE, DEVELOPMENT_APP_INSTANCE);

        authenticate(DEVELOPMENT_ADMIN);

        assertThat(appDeploymentFacade.getMovedLinks(BATCH_APP_INSTANCES)).containsOnlyKeys(DEVELOPMENT_APP_INSTANCE);

        authenticate(OUTSIDER);

        assertThat(appDeploymentFacade.getMovedLinks(BATCH_APP_INSTANCES)).containsOnlyKeys(FOREIGN_APP_INSTANCE);

        authenticateAnonymously();

        assertThatThrownBy(() -> appDeploymentFacade.getMovedLinks(BATCH_APP_INSTANCES))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testBatchDeploymentReadsMatchTheSingleInstanceReadsForEveryCaller() {
        stubBatchReads();

        for (String login : List.of(
            VIEWER, EDITOR, WORKSPACE_ADMIN, PRODUCTION_VIEWER, OUTSIDER, DEVELOPMENT_ADMIN, PRODUCTION_ONLY_VIEWER)) {

            authenticate(login);

            List<Long> visibleAppInstanceIds = BATCH_APP_INSTANCES.stream()
                .filter(this::isVisibleOnItsOwn)
                .toList();

            assertThat(appDeploymentFacade.getDeployments(BATCH_APP_INSTANCES, 50)
                .keySet()).as(login)
                    .containsExactlyInAnyOrderElementsOf(visibleAppInstanceIds);
            assertThat(appDeploymentFacade.getCurrentDeployments(BATCH_APP_INSTANCES)
                .keySet()).as(login)
                    .containsExactlyInAnyOrderElementsOf(visibleAppInstanceIds);
        }
    }

    @Test
    void testReadingADeploymentNeedsViewOnTheInstance() {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setId(60L);
        appDeployment.setAppInstanceId(APP_INSTANCE);
        appDeployment.setAppVersionId(APP_VERSION);
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.BUILDING);
        appDeployment.setCreatedBy(WORKSPACE_ADMIN);
        appDeployment.setCreatedDate(Instant.now());

        when(appDeploymentService.getAppDeployment(60L)).thenReturn(appDeployment);

        authenticate(OUTSIDER);

        assertErrorType(
            () -> appDeploymentFacade.getDeployment(APP_INSTANCE, 60L), AppErrorType.APP_INSTANCE_NOT_FOUND);

        verify(appDeploymentService, never()).getAppDeployment(anyLong());

        authenticate(PRODUCTION_ONLY_VIEWER);

        assertThat(appDeploymentFacade.getDeployment(APP_INSTANCE, 60L)
            .id()).isEqualTo(60L);
    }

    @Test
    void testAskingWhetherAProviderIsAvailableNeedsAnAuthenticatedCaller() {
        authenticateAnonymously();

        assertThatThrownBy(() -> appDeploymentFacade.isDeploymentProviderAvailable(AppHostingTarget.VERCEL))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(OUTSIDER);

        assertThat(appDeploymentFacade.isDeploymentProviderAvailable(AppHostingTarget.VERCEL)).isFalse();
    }

    private static AppDeployment newAppDeployment(long id, long appInstanceId) {
        AppDeployment appDeployment = new AppDeployment();

        appDeployment.setId(id);
        appDeployment.setAppInstanceId(appInstanceId);
        appDeployment.setAppVersionId(APP_VERSION);
        appDeployment.setProvider(AppDeploymentProviderType.VERCEL);
        appDeployment.setStatus(AppDeploymentStatus.READY);
        appDeployment.setCreatedBy(WORKSPACE_ADMIN);
        appDeployment.setCreatedDate(Instant.now());

        return appDeployment;
    }

    private static AppVersion newAppVersion(long id, long appId) {
        AppVersion appVersion = new AppVersion();

        appVersion.setId(id);
        appVersion.setAppId(appId);
        appVersion.setNeeds(AppNeeds.empty());
        appVersion.setCreatedBy(WORKSPACE_ADMIN);
        appVersion.setCreatedDate(Instant.now());

        return appVersion;
    }

    private boolean isVisibleOnItsOwn(long appInstanceId) {
        try {
            appDeploymentFacade.getDeployments(appInstanceId, 50);

            return true;
        } catch (AccessDeniedException | ConfigurationException exception) {
            return false;
        }
    }

    private void stubBatchReads() {
        when(appInstanceService.getAppInstancesByIds(any())).thenAnswer(invocation -> {
            Collection<Long> appInstanceIds = invocation.getArgument(0);

            return appInstanceIds.stream()
                .map(appInstanceService::fetchAppInstance)
                .flatMap(Optional::stream)
                .map(appInstance -> {
                    appInstance.setCurrentAppDeploymentId(appInstance.getId() + 100);

                    return appInstance;
                })
                .toList();
        });
        when(appDeploymentService.getAppDeployments(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> appDeploymentIds = invocation.getArgument(0);

            return appDeploymentIds.stream()
                .map(appDeploymentId -> newAppDeployment(appDeploymentId, appDeploymentId - 100))
                .toList();
        });
        when(appDeploymentService.getLatestAppDeployments(anyCollection(), anyInt())).thenAnswer(invocation -> {
            Collection<Long> appInstanceIds = invocation.getArgument(0);

            return appInstanceIds.stream()
                .map(appInstanceId -> newAppDeployment(appInstanceId + 100, appInstanceId))
                .toList();
        });
        when(appVersionService.getAppVersionsByIds(any())).thenReturn(List.of(newAppVersion(APP_VERSION, APP)));
    }

    private AppDeploymentDTO recordDeployment(long appInstanceId) {
        AppInstance appInstance = appInstanceService.getAppInstance(appInstanceId);

        appInstance.setProjectVersion(1);

        return appDeploymentFacade.recordDeployment(appInstanceId, "a".repeat(40), "https://crm.example.com");
    }
}
