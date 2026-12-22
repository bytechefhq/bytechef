/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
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

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private ByteChefAppPublishFacade byteChefAppPublishFacade;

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
    }

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();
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

        appInstance.setEnabled(false);
        appInstance.setInVersion(true);
        appInstance.setProjectDeploymentEnabled(true);
        appInstance.setProjectDeploymentId(1L);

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

    @Test
    void testUnknownInstanceIsDenied() {
        authenticate(WORKSPACE_ADMIN);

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
