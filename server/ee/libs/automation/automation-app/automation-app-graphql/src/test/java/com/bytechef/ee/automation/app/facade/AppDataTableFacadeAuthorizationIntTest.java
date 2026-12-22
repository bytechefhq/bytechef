/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.repository.WorkspaceConnectionRepository;
import com.bytechef.ee.automation.app.domain.AppDataTableOperation;
import com.bytechef.ee.automation.app.dto.AppDataTableBindingDTO;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.configuration.repository.WorkspaceUserRepository;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
class AppDataTableFacadeAuthorizationIntTest {

    private static final AppDataTableBindingDTO BINDING = new AppDataTableBindingDTO(
        "requests", 7L, Set.of(AppDataTableOperation.READ), null, List.of(), Map.of());

    @Autowired
    private AppDataTableFacade appDataTableFacade;

    @Autowired
    private AppDataTableService appDataTableService;

    @Autowired
    private AppInstanceService appInstanceService;

    @Autowired
    private AppService appService;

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

    @Test
    void testBindRequiresAppManage() {
        authenticate(EDITOR);

        assertThatThrownBy(() -> appDataTableFacade.bind(APP_INSTANCE, BINDING))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).bind(anyLong(), any());
    }

    @Test
    void testViewerIsDeniedBind() {
        authenticate(VIEWER);

        assertThatThrownBy(() -> appDataTableFacade.bind(APP_INSTANCE, BINDING))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).bind(anyLong(), any());
    }

    @Test
    void testMemberOfAnotherWorkspaceIsDeniedBind() {
        authenticate(OUTSIDER);

        assertThatThrownBy(() -> appDataTableFacade.bind(APP_INSTANCE, BINDING))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).bind(anyLong(), any());
    }

    @Test
    void testWorkspaceAdminPassesTheBindGuard() {
        authenticate(WORKSPACE_ADMIN);

        assertThatThrownBy(() -> appDataTableFacade.bind(APP_INSTANCE, BINDING))
            .isNotInstanceOf(AccessDeniedException.class);

        verify(appInstanceService).lockAppInstance(APP_INSTANCE);
    }

    @Test
    void testViewerIsDeniedGetBindings() {
        authenticate(VIEWER);

        assertThatThrownBy(() -> appDataTableFacade.getBindings(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).getBindings(anyLong());
    }

    @Test
    void testEditorIsDeniedGetBindings() {
        authenticate(EDITOR);

        assertThatThrownBy(() -> appDataTableFacade.getBindings(APP_INSTANCE))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).getBindings(anyLong());
    }

    @Test
    void testWorkspaceAdminCanGetBindings() {
        authenticate(WORKSPACE_ADMIN);

        assertThat(appDataTableFacade.getBindings(APP_INSTANCE)).isEmpty();

        verify(appDataTableService).getBindings(APP_INSTANCE);
    }

    @Test
    void testViewerIsDeniedUnbind() {
        authenticate(VIEWER);

        assertThatThrownBy(() -> appDataTableFacade.unbind(APP_INSTANCE, "requests"))
            .isInstanceOf(AccessDeniedException.class);

        verify(appDataTableService, never()).unbind(anyLong(), anyString());
    }

    @Test
    void testWorkspaceAdminCanUnbind() {
        authenticate(WORKSPACE_ADMIN);

        appDataTableFacade.unbind(APP_INSTANCE, "requests");

        verify(appDataTableService).unbind(APP_INSTANCE, "requests");
    }
}
