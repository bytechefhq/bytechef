/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.web.graphql;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.domain.WorkspaceUser;
import com.bytechef.ee.automation.configuration.dto.WorkspaceScimGroupsDTO;
import com.bytechef.ee.automation.configuration.facade.WorkspaceUserFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = WorkspaceUserGraphQlController.class)
@GraphQlTest(
    controllers = WorkspaceUserGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@MockitoBean(types = UserService.class)
class WorkspaceUserGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private PermissionService permissionService;

    @MockitoBean
    private WorkspaceUserFacade workspaceUserFacade;

    @Test
    void testMyWorkspaceScopesReturnsTheCallersScopes() {
        when(permissionService.getMyWorkspaceScopes(7L, Environment.PRODUCTION))
            .thenReturn(Set.of("API_KEY_VIEW", "API_KEY_CREATE"));

        graphQlTester.document("{ myWorkspaceScopes(workspaceId: \"7\", environment: PRODUCTION) }")
            .execute()
            .path("myWorkspaceScopes")
            .entityList(String.class)
            .hasSize(2)
            .contains("API_KEY_VIEW", "API_KEY_CREATE");

        verify(permissionService).getMyWorkspaceScopes(7L, Environment.PRODUCTION);
    }

    @Test
    void testMyWorkspaceScopesWithoutAnEnvironment() {
        when(permissionService.getMyWorkspaceScopes(7L)).thenReturn(Set.of());

        graphQlTester.document("{ myWorkspaceScopes(workspaceId: \"7\") }")
            .execute()
            .path("myWorkspaceScopes")
            .entityList(String.class)
            .hasSize(0);
    }

    @Test
    void testMyWorkspaceRole() {
        when(permissionService.getMyWorkspaceRole(7L)).thenReturn("VIEWER");

        graphQlTester.document("{ myWorkspaceRole(workspaceId: \"7\") }")
            .execute()
            .path("myWorkspaceRole")
            .entity(String.class)
            .isEqualTo("VIEWER");
    }

    @Test
    void testMyWorkspaceScopesIsDeniedWhenTheServiceDenies() {
        when(permissionService.getMyWorkspaceScopes(7L)).thenThrow(new AccessDeniedException("Access Denied"));

        graphQlTester.document("{ myWorkspaceScopes(workspaceId: \"7\") }")
            .execute()
            .errors()
            .expect(error -> true)
            .verify();
    }

    @Test
    void testWorkspaceUsersNameTheirGroupInOneLookup() {
        ScimGroupWorkspaceRole link = mock(ScimGroupWorkspaceRole.class);

        when(link.getId()).thenReturn(5L);
        when(link.getWorkspaceId()).thenReturn(7L);
        when(link.getWorkspaceRole()).thenReturn(WorkspaceRole.EDITOR);

        List<WorkspaceUser> workspaceUsers = List.of(
            WorkspaceUser.forScimGroup(1L, link), WorkspaceUser.forRole(2L, 7L, WorkspaceRole.VIEWER),
            WorkspaceUser.forRole(3L, 7L, WorkspaceRole.VIEWER));

        when(workspaceUserFacade.getWorkspaceWorkspaceUsers(7L)).thenReturn(workspaceUsers);
        when(workspaceUserFacade.getWorkspaceScimGroups(7L))
            .thenReturn(new WorkspaceScimGroupsDTO(Map.of(5L, "Marketing"), Set.of(1L, 2L)));

        GraphQlTester.Response response = graphQlTester
            .document("{ workspaceUsers(workspaceId: \"7\") { userId scimGroupName } }")
            .execute();

        response.path("workspaceUsers[0].scimGroupName")
            .entity(String.class)
            .isEqualTo("Marketing");
        response.path("workspaceUsers[1].scimGroupName")
            .valueIsNull();

        verify(workspaceUserFacade, times(1)).getWorkspaceScimGroups(7L);

        graphQlTester.document("{ workspaceUsers(workspaceId: \"7\") { groupAvailable } }")
            .execute()
            .path("workspaceUsers[*].groupAvailable")
            .entityList(Boolean.class)
            .containsExactly(true, true, false);
    }

    @Test
    void testSetWorkspaceUsersManagedByGroup() {
        graphQlTester
            .document(
                "mutation { setWorkspaceUsersManagedByGroup(workspaceId: \"7\", userIds: [\"1\", \"2\"], " +
                    "managed: true) }")
            .execute()
            .path("setWorkspaceUsersManagedByGroup")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(workspaceUserFacade).setManagedByGroup(7L, List.of(1L, 2L), true);
    }
}
