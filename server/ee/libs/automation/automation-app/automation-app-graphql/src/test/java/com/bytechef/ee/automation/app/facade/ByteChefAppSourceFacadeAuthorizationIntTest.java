/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP_INSTANCE;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.WORKSPACE_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppHostingTarget;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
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
class ByteChefAppSourceFacadeAuthorizationIntTest {

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

    @Autowired
    private ByteChefAppSourceFacade byteChefAppSourceFacade;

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

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testGetDraftDiffRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppSourceFacade.getDraftDiff(APP))
            .isInstanceOf(AccessDeniedException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testGetRunnableDraftRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppSourceFacade.getSourceState(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class)
            .hasMessage("Access Denied");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testSetDraftRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppSourceFacade.setDraft(APP, 7L))
            .isInstanceOf(AccessDeniedException.class);

        verify(appService, never()).updateSourceAssetFileId(anyLong(), anyLong());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testSaveSourceRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppSourceFacade.saveSource(APP, "source", null))
            .isInstanceOf(AccessDeniedException.class);

        verify(appService, never()).acceptSource(anyLong(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        VIEWER, EDITOR
    })
    void testUndoRequiresAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> byteChefAppSourceFacade.undo(APP, "a".repeat(64)))
            .isInstanceOf(AccessDeniedException.class);

        verify(appService, never()).acceptSource(anyLong(), any(), any(), any(), any());
    }

    @Test
    void testAppsOutsideTheProjectsOfTheCallerAreNotFound() {
        authenticate(OUTSIDER);

        assertErrorType(() -> byteChefAppSourceFacade.getDraftDiff(APP), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppSourceFacade.saveSource(APP, "source", null), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> byteChefAppSourceFacade.setDraft(APP, 7L), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> byteChefAppSourceFacade.undo(APP, "a".repeat(64)), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);

        assertErrorType(
            () -> byteChefAppSourceFacade.getSourceState(APP_INSTANCE), AppErrorType.APP_INSTANCE_NOT_FOUND);

        verify(appService, never()).updateSourceAssetFileId(anyLong(), anyLong());
    }

    @Test
    void testUnknownAppAndInstanceAreNotFound() {
        authenticate(WORKSPACE_ADMIN);

        assertErrorType(() -> byteChefAppSourceFacade.setDraft(999L, 7L), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> byteChefAppSourceFacade.getRunnableDraft(999L), AppErrorType.APP_INSTANCE_NOT_FOUND);
    }

    @Test
    void testWorkspaceAdminPassesTheGuards() {
        AppInstance appInstance = appInstanceService.getAppInstance(APP_INSTANCE);

        appInstance.setHostingTarget(AppHostingTarget.BYTECHEF);

        App app = appService.getApp(APP);

        app.setKind(AppKind.BYTECHEF);

        authenticate(WORKSPACE_ADMIN);

        assertThat(byteChefAppSourceFacade.getDraftDiff(APP)).isNull();
        assertErrorType(
            () -> byteChefAppSourceFacade.getRunnableDraft(APP_INSTANCE), AppErrorType.SOURCE_NOT_ACCEPTED);
        assertErrorType(() -> byteChefAppSourceFacade.setDraft(APP, 7L), AppErrorType.SOURCE_FILE_NOT_FOUND);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
    }
}
