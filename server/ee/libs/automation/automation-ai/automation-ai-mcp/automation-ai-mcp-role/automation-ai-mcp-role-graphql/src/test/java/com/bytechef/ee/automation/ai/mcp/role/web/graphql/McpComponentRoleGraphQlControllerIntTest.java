/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.ai.mcp.role.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.ai.mcp.role.dto.McpComponentRequiredRolesDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.McpRequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.dto.RequiredRoleDTO;
import com.bytechef.ee.automation.ai.mcp.role.facade.McpComponentRoleFacade;
import com.bytechef.ee.automation.configuration.security.constant.WorkspaceRole;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = McpComponentRoleGraphQlController.class)
@GraphQlTest(
    controllers = McpComponentRoleGraphQlController.class,
    properties = {
        "bytechef.edition=ee", "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class McpComponentRoleGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private McpComponentRoleFacade mcpComponentRoleFacade;

    @Test
    void testMcpComponentRequiredRoles() {
        when(mcpComponentRoleFacade.getMcpServerRequiredRoles(1L)).thenReturn(
            List.of(
                new McpComponentRequiredRolesDTO(
                    10L,
                    List.of(
                        new McpRequiredRoleDTO(WorkspaceRole.EDITOR, null, "Editor", true),
                        new McpRequiredRoleDTO(null, 7L, "Finance", false))),
                new McpComponentRequiredRolesDTO(11L, List.of())));

        graphQlTester
            .document("""
                query {
                    mcpComponentRequiredRoles(mcpServerId: "1") {
                        mcpComponentId
                        roles {
                            builtInRole
                            customRoleId
                            name
                            connectable
                        }
                    }
                }
                """)
            .execute()
            .path("mcpComponentRequiredRoles")
            .matchesJsonStrictly("""
                [
                    {
                        "mcpComponentId": "10",
                        "roles": [
                            {"builtInRole": "EDITOR", "customRoleId": null, "name": "Editor", "connectable": true},
                            {"builtInRole": null, "customRoleId": "7", "name": "Finance", "connectable": false}
                        ]
                    },
                    {"mcpComponentId": "11", "roles": []}
                ]
                """);
    }

    @Test
    void testUpdateMcpComponentRequiredRoles() {
        when(
            mcpComponentRoleFacade.updateRequiredRoles(
                10L, List.of(RequiredRoleDTO.of(WorkspaceRole.VIEWER), RequiredRoleDTO.ofCustomRole(7L))))
                    .thenReturn(
                        new McpComponentRequiredRolesDTO(
                            10L, List.of(new McpRequiredRoleDTO(WorkspaceRole.VIEWER, null, "Viewer", true))));

        graphQlTester
            .document("""
                mutation {
                    updateMcpComponentRequiredRoles(
                        mcpComponentId: "10", roles: [{builtInRole: VIEWER}, {customRoleId: "7"}]
                    ) {
                        roles {
                            name
                        }
                    }
                }
                """)
            .execute()
            .path("updateMcpComponentRequiredRoles.roles[*].name")
            .entityList(String.class)
            .containsExactly("Viewer");
    }

    @Test
    void testARoleWithBothKindsIsRefused() {
        graphQlTester
            .document("""
                mutation {
                    updateMcpComponentRequiredRoles(
                        mcpComponentId: "10", roles: [{builtInRole: VIEWER, customRoleId: "7"}]
                    ) {
                        mcpComponentId
                    }
                }
                """)
            .execute()
            .errors()
            .satisfy(errors -> assertThat(errors).hasSize(1));

        verifyNoInteractions(mcpComponentRoleFacade);
    }
}
