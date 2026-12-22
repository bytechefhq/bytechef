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
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppInstanceStatus;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class ByteChefAppPublishFacadeAuthorizationIntTest {

    private static final long APP_VERSION_ID = 70L;
    private static final String SHA256 = "0".repeat(64);

    @Autowired
    private AppDeploymentFacade appDeploymentFacade;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private AppVersionService appVersionService;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

    @Autowired
    private ConnectionService connectionService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkspaceConnectionRepository workspaceConnectionRepository;

    @Autowired
    private WorkspaceUserRepository workspaceUserRepository;

    @BeforeEach
    void beforeEach() {
        AppAuthorizationFixture.stubTenant(
            appInstanceService, appService, connectionService, userService, workspaceConnectionRepository,
            workspaceUserRepository);
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR, OUTSIDER
    })
    void testPublishRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppPublishFacade.publish(APP_INSTANCE, "1.0", SHA256))
            .isInstanceOf(AccessDeniedException.class);

        verify(appVersionService, never()).create(any());
    }

    @Test
    void testPublishedSourceRequiresAppUse() {
        setHostingTarget(AppHostingTarget.BYTECHEF);

        authenticate(OUTSIDER);

        assertThatThrownBy(() -> byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR, WORKSPACE_ADMIN
    })
    void testPublishedSourceIsReadWithAppUse(String login) {
        setHostingTarget(AppHostingTarget.BYTECHEF);

        authenticate(login);

        assertErrorType(
            () -> byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testPublishedSourceOfADevelopmentInstanceRequiresAppManage(String login) {
        setHostingTarget(AppHostingTarget.BYTECHEF);
        setEnvironment(Environment.DEVELOPMENT);

        authenticate(login);

        assertThatThrownBy(() -> byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testPublishedSourceOfASuspendedDevelopmentInstanceIsDeniedWithoutAppManage() {
        setHostingTarget(AppHostingTarget.BYTECHEF);
        setEnvironment(Environment.DEVELOPMENT);

        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setStatus(AppInstanceStatus.SUSPENDED);

        authenticate(VIEWER);

        assertThatThrownBy(() -> byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        WORKSPACE_ADMIN, DEVELOPMENT_ADMIN
    })
    void testPublishedSourceOfADevelopmentInstanceIsReadWithAppManage(String login) {
        setHostingTarget(AppHostingTarget.BYTECHEF);
        setEnvironment(Environment.DEVELOPMENT);

        authenticate(login);

        assertErrorType(
            () -> byteChefAppPublishFacade.getPublishedSource(APP_INSTANCE), AppErrorType.SOURCE_NOT_PUBLISHED);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, OUTSIDER
    })
    void testRollbackRequiresAppDeploy(String login) {
        setHostingTarget(AppHostingTarget.BYTECHEF);

        authenticate(login);

        assertThatThrownBy(() -> appDeploymentFacade.rollback(APP_INSTANCE, APP_VERSION_ID))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testEditorPassesTheRollbackGuard() {
        setHostingTarget(AppHostingTarget.BYTECHEF);

        AppVersion appVersion = new AppVersion();

        appVersion.setAppId(APP);
        appVersion.setId(APP_VERSION_ID);

        when(appVersionService.getAppVersion(APP_VERSION_ID)).thenReturn(appVersion);

        authenticate(EDITOR);

        assertErrorType(
            () -> appDeploymentFacade.rollback(APP_INSTANCE, APP_VERSION_ID), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    @Test
    void testWorkspaceAdminPassesThePublishGuard() {
        setHostingTarget(AppHostingTarget.BYTECHEF);

        authenticate(WORKSPACE_ADMIN);

        assertErrorType(
            () -> byteChefAppPublishFacade.publish(APP_INSTANCE, "1.0", SHA256),
            AppErrorType.APP_OPERATION_DEVELOPMENT_ONLY);
    }

    @Test
    void testUnknownInstanceIsDenied() {
        authenticate(WORKSPACE_ADMIN);

        assertThatThrownBy(() -> byteChefAppPublishFacade.publish(999L, "1.0", SHA256))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> byteChefAppPublishFacade.getPublishedSource(999L))
            .isInstanceOf(AccessDeniedException.class);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
    }

    private void setEnvironment(Environment environment) {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setEnvironment(environment);
    }

    private void setHostingTarget(AppHostingTarget hostingTarget) {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setHostingTarget(hostingTarget);
    }
}
