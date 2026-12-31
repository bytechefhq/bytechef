/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.APP;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.DEVELOPMENT_ADMIN;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.EDITOR;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.OUTSIDER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.PRODUCTION_ONLY_VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.VIEWER;
import static com.bytechef.ee.automation.app.facade.AppAuthorizationFixture.authenticate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ProposedAppNeeds;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade.NeedsAcceptance;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
@ExtendWith(ObjectMapperSetupExtension.class)
@ActiveProfiles("testint")
@SpringBootTest(classes = AppAuthorizationTestConfiguration.class, properties = "bytechef.edition=ee")
class AppDraftFacadeAuthorizationIntTest {

    private static final String COMMIT = "a".repeat(40);
    private static final ProposedAppNeeds PROPOSED_NEEDS = new ProposedAppNeeds(
        AppNeeds.empty(), new ByteChefAppPlanDTO(null, null, null, null, null, null), AppNeedChoices.empty(), null);
    private static final String SHA256 = "0".repeat(64);

    @Autowired
    private AppDraftFacade appDraftFacade;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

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
    void testDraftNeedsAppManage(String login) {
        authenticate(login);

        assertThatThrownBy(() -> appDraftFacade.getDraft(APP)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDraftFacade.updateNeeds(APP, AppNeeds.empty()))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(
            () -> appDraftFacade.updateNeeds(APP, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDraftFacade.accept(APP, SHA256, SHA256, SHA256))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDraftFacade.updateNeeds(APP, AppNeeds.empty(), SHA256))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDraftFacade.proposeNeeds(APP, PROPOSED_NEEDS, SHA256))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> appDraftFacade.discardProposal(APP, SHA256))
            .isInstanceOf(AccessDeniedException.class);

        verify(appService, never()).proposeNeeds(anyLong(), any());
        verify(appService, never()).updateNeeds(anyLong(), any());
        verify(appService, never()).acceptNeeds(anyLong());
    }

    @Test
    void testAppManageInDevelopmentIsEnough() {
        App app = appService.getApp(APP);

        app.setKind(AppKind.STANDALONE);

        when(appService.acceptNeeds(APP)).thenReturn(app);
        when(appService.updateNeeds(APP, AppNeeds.empty())).thenReturn(app);

        authenticate(DEVELOPMENT_ADMIN);

        assertThatCode(() -> appDraftFacade.getDraft(APP)).doesNotThrowAnyException();
        assertThatCode(() -> appDraftFacade.updateNeeds(APP, AppNeeds.empty())).doesNotThrowAnyException();
        assertThatCode(() -> appDraftFacade.accept(APP, null, null, AppNeedRules.hashWithSchemas(AppNeeds.empty())))
            .doesNotThrowAnyException();
    }

    @Test
    void testSetCommitNeedsAppDeploy() {
        App app = appService.getApp(APP);

        app.setKind(AppKind.STANDALONE);

        when(appService.updateGitCommit(APP, "main", COMMIT)).thenReturn(app);

        authenticate(VIEWER);

        assertThatThrownBy(() -> appDraftFacade.setCommit(APP, "main", COMMIT))
            .isInstanceOf(AccessDeniedException.class);

        authenticate(PRODUCTION_ONLY_VIEWER);

        assertThatThrownBy(() -> appDraftFacade.setCommit(APP, "main", COMMIT))
            .isInstanceOf(AccessDeniedException.class);

        verify(appService, never()).updateGitCommit(anyLong(), any(), any());

        authenticate(EDITOR);

        assertThatCode(() -> appDraftFacade.setCommit(APP, "main", COMMIT)).doesNotThrowAnyException();
    }

    @Test
    void testAppsOutsideTheProjectsOfTheCallerAreNotFound() {
        authenticate(OUTSIDER);

        assertErrorType(() -> appDraftFacade.getDraft(APP), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appDraftFacade.updateNeeds(APP, AppNeeds.empty()), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(APP, AppNeeds.empty(), NeedsAcceptance.LEAVE_UNACCEPTED),
            AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appDraftFacade.accept(APP, SHA256, SHA256, SHA256), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appDraftFacade.setCommit(APP, "main", COMMIT), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> appDraftFacade.updateNeeds(APP, AppNeeds.empty(), SHA256), AppErrorType.APP_NOT_FOUND);
        assertErrorType(
            () -> appDraftFacade.proposeNeeds(APP, PROPOSED_NEEDS, SHA256), AppErrorType.APP_NOT_FOUND);
        assertErrorType(() -> appDraftFacade.discardProposal(APP, SHA256), AppErrorType.APP_NOT_FOUND);
    }

    private static void assertErrorType(ThrowingCallable throwingCallable, AppErrorType appErrorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOfSatisfying(
                ConfigurationException.class,
                configurationException -> assertThat(configurationException.getErrorKey())
                    .isEqualTo(appErrorType.getErrorKey()));
    }
}
