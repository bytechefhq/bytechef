/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.web.graphql;

import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.domain.ScimGroupWorkspaceRole;
import com.bytechef.ee.automation.configuration.dto.ScimGroupWorkspaceRoleInputDTO;
import com.bytechef.ee.automation.configuration.facade.ScimGroupWorkspaceRoleFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = ScimGroupWorkspaceRoleGraphQlController.class)
@GraphQlTest(
    controllers = ScimGroupWorkspaceRoleGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class ScimGroupWorkspaceRoleGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private ScimGroupWorkspaceRoleFacade scimGroupWorkspaceRoleFacade;

    @Test
    void testSaveScimGroupWorkspaceRolesKeepsTheOrderAndTheKindOfRole() {
        when(
            scimGroupWorkspaceRoleFacade.saveLinks(
                5L,
                List.of(
                    new ScimGroupWorkspaceRoleInputDTO(7L, 1L, WorkspaceRole.EDITOR, null),
                    new ScimGroupWorkspaceRoleInputDTO(8L, 1L, null, 9L)))).thenReturn(
                        List.of(createLink(11L, 7L, WorkspaceRole.EDITOR, null), createLink(12L, 8L, null, 9L)));

        graphQlTester
            .document("""
                mutation {
                    saveScimGroupWorkspaceRoles(identityProviderId: 5, links: [
                        {scimGroupId: 7, workspaceId: 1, workspaceRole: EDITOR}
                        {scimGroupId: 8, workspaceId: 1, customRoleId: 9}
                    ]) {
                        id
                        scimGroupId
                        workspaceId
                        workspaceRole
                        customRoleId
                    }
                }
                """)
            .execute()
            .path("saveScimGroupWorkspaceRoles")
            .matchesJson("""
                [
                    {"id": "11", "scimGroupId": "7", "workspaceId": "1", "workspaceRole": "EDITOR",
                        "customRoleId": null},
                    {"id": "12", "scimGroupId": "8", "workspaceId": "1", "workspaceRole": null, "customRoleId": "9"}
                ]
                """);
    }

    @Test
    void testScimGroupWorkspaceRoles() {
        when(scimGroupWorkspaceRoleFacade.getLinks(5L)).thenReturn(
            List.of(createLink(11L, 7L, WorkspaceRole.VIEWER, null)));

        graphQlTester
            .document("{ scimGroupWorkspaceRoles(identityProviderId: 5) { id workspaceRole } }")
            .execute()
            .path("scimGroupWorkspaceRoles")
            .matchesJson("[{\"id\": \"11\", \"workspaceRole\": \"VIEWER\"}]");
    }

    private static ScimGroupWorkspaceRole createLink(
        long id, long scimGroupId, WorkspaceRole workspaceRole, Long customRoleId) {

        ScimGroupWorkspaceRole scimGroupWorkspaceRole = new ScimGroupWorkspaceRole(
            5L, scimGroupId, 1L, workspaceRole, customRoleId, 0);

        ReflectionTestUtils.setField(scimGroupWorkspaceRole, "id", id);

        return scimGroupWorkspaceRole;
    }
}
