/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.mcp.web.graphql;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.dto.McpServerCatalogEntryDTO;
import com.bytechef.platform.mcp.domain.McpComponent;
import com.bytechef.platform.mcp.domain.McpTool;
import com.bytechef.platform.mcp.facade.McpServerFacade;
import com.bytechef.platform.mcp.service.McpComponentService;
import com.bytechef.platform.mcp.service.McpToolService;
import com.bytechef.platform.mcp.web.graphql.config.McpGraphQlConfigurationSharedMocks;
import com.bytechef.platform.mcp.web.graphql.config.McpGraphQlTestConfiguration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;

/**
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    McpGraphQlTestConfiguration.class,
    McpComponentGraphQlController.class
})
@GraphQlTest(
    controllers = McpComponentGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
@McpGraphQlConfigurationSharedMocks
public class McpComponentGraphQlControllerIntTest {

    @Autowired
    private GraphQlTester graphQlTester;

    @Autowired
    private ComponentDefinitionService componentDefinitionService;

    @Autowired
    private McpComponentService mcpComponentService;

    @Autowired
    private McpServerFacade mcpServerFacade;

    @Autowired
    private McpToolService mcpToolService;

    @Test
    void testGetMcpComponentById() {
        // Given
        McpComponent mockComponent = createMockMcpComponent(1L, "test-component", 1);

        when(mcpServerFacade.getMcpComponent(1L)).thenReturn(mockComponent);

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    mcpComponent(id: "1") {
                        id
                        componentName
                        componentVersion
                    }
                }
                """)
            .execute()
            .path("mcpComponent.id")
            .entity(String.class)
            .isEqualTo("1")
            .path("mcpComponent.componentName")
            .entity(String.class)
            .isEqualTo("test-component")
            .path("mcpComponent.componentVersion")
            .entity(Integer.class)
            .isEqualTo(1);
    }

    @Test
    void testGetAllMcpComponents() {
        // Given
        List<McpComponent> mockComponents = List.of(
            createMockMcpComponent(1L, "component1", 1),
            createMockMcpComponent(2L, "component2", 2));

        when(mcpServerFacade.getMcpComponents()).thenReturn(mockComponents);

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    mcpComponents {
                        id
                        componentName
                        componentVersion
                    }
                }
                """)
            .execute()
            .path("mcpComponents")
            .entityList(Object.class)
            .hasSize(2);
    }

    @Test
    void testGetMcpComponentsByServerId() {
        // Given
        List<McpComponent> mockComponents = List.of(
            createMockMcpComponent(1L, "server-component1", 1),
            createMockMcpComponent(2L, "server-component2", 1));

        when(mcpServerFacade.getMcpServerMcpComponents(1L)).thenReturn(mockComponents);

        // When & Then
        this.graphQlTester
            .document("""
                query {
                    mcpComponentsByServerId(mcpServerId: "1") {
                        id
                        componentName
                        componentVersion
                    }
                }
                """)
            .execute()
            .path("mcpComponentsByServerId")
            .entityList(Object.class)
            .hasSize(2);
    }

    @Test
    void testGetMcpToolTitle() {
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.getName()).thenReturn("sendMessage");
        when(clusterElementDefinition.getTitle()).thenReturn("Send Message");

        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);

        when(componentDefinition.getClusterElements()).thenReturn(List.of(clusterElementDefinition));
        when(componentDefinition.getTitle()).thenReturn("Slack");

        when(componentDefinitionService.fetchComponentDefinition("slack", 1))
            .thenReturn(Optional.of(componentDefinition));

        verifyMcpToolTitle("slack", "Slack", "Send Message");
    }

    @Test
    void testGetMcpToolTitleWhenComponentIsMissing() {
        when(componentDefinitionService.fetchComponentDefinition("missingComponent", 1)).thenReturn(Optional.empty());

        verifyMcpToolTitle("missingComponent", "missingComponent", "sendMessage");
    }

    private void verifyMcpToolTitle(String componentName, String componentTitle, String toolTitle) {
        McpComponent mcpComponent = createMockMcpComponent(1L, componentName, 1);
        McpTool mcpTool = new McpTool("sendMessage", Map.of(), 1L);

        mcpTool.setId(1L);

        when(mcpServerFacade.getMcpComponents()).thenReturn(List.of(mcpComponent));
        when(mcpComponentService.getMcpComponent(1L)).thenReturn(mcpComponent);
        when(mcpToolService.getMcpComponentMcpTools(1L)).thenReturn(List.of(mcpTool));

        this.graphQlTester
            .document("""
                query {
                    mcpComponents {
                        title
                        mcpTools {
                            title
                        }
                    }
                }
                """)
            .execute()
            .path("mcpComponents[0].title")
            .entity(String.class)
            .isEqualTo(componentTitle)
            .path("mcpComponents[0].mcpTools[0].title")
            .entity(String.class)
            .isEqualTo(toolTitle);
    }

    @Test
    void testCreateMcpComponent() {
        // Given
        McpComponent mockComponent = createMockMcpComponent(1L, "new-component", 1);

        when(mcpServerFacade.createMcpComponent(any(McpComponent.class))).thenReturn(mockComponent);

        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    createMcpComponent(input: {
                        componentName: "new-component",
                        componentVersion: 1,
                        mcpServerId: "1",
                        connectionId: "1"
                    }) {
                        id
                        componentName
                        componentVersion
                    }
                }
                """)
            .execute()
            .path("createMcpComponent.id")
            .entity(String.class)
            .isEqualTo("1")
            .path("createMcpComponent.componentName")
            .entity(String.class)
            .isEqualTo("new-component");

        verify(mcpServerFacade).createMcpComponent(any(McpComponent.class));
    }

    @Test
    void testDeleteMcpComponent() {
        // When & Then
        this.graphQlTester
            .document("""
                mutation {
                    deleteMcpComponent(id: "1")
                }
                """)
            .execute()
            .path("deleteMcpComponent")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(mcpServerFacade).deleteMcpComponent(1L);
    }

    @Test
    void testUpdateMcpComponentWithTools() {
        McpComponent mcpComponent = createMockMcpComponent(1L, "component", 1);

        when(mcpServerFacade.update(any(McpComponent.class), any(), any())).thenReturn(mcpComponent);

        this.graphQlTester
            .document("""
                mutation {
                    updateMcpComponentWithTools(id: "1", input: {
                        componentName: "component", componentVersion: 1, mcpServerId: "1", tools: [], version: 1
                    }) {
                        id
                    }
                }
                """)
            .execute()
            .path("updateMcpComponentWithTools.id")
            .entity(String.class)
            .isEqualTo("1");

        verify(mcpServerFacade).update(any(McpComponent.class), isNull(), any());
    }

    @Test
    void testUpdateMcpComponentWithToolsWithEmptyRequiredAuthorities() {
        McpComponent mcpComponent = createMockMcpComponent(1L, "component", 1);

        when(mcpServerFacade.update(any(McpComponent.class), any(), any())).thenReturn(mcpComponent);

        this.graphQlTester
            .document("""
                mutation {
                    updateMcpComponentWithTools(id: "1", input: {
                        componentName: "component", componentVersion: 1, mcpServerId: "1", requiredAuthorities: [],
                        tools: [], version: 1
                    }) {
                        id
                    }
                }
                """)
            .execute()
            .path("updateMcpComponentWithTools.id")
            .entity(String.class)
            .isEqualTo("1");

        verify(mcpServerFacade).update(any(McpComponent.class), eq(Set.of()), any());
    }

    @Test
    void testUpdateMcpComponentWithToolsWithRequiredAuthorities() {
        McpComponent mcpComponent = createMockMcpComponent(1L, "component", 1);

        when(mcpServerFacade.update(any(McpComponent.class), any(), any())).thenReturn(mcpComponent);

        this.graphQlTester
            .document("""
                mutation {
                    updateMcpComponentWithTools(id: "1", input: {
                        componentName: "component", componentVersion: 1, mcpServerId: "1",
                        requiredAuthorities: ["ROLE_ADMIN"], tools: [], version: 1
                    }) {
                        id
                    }
                }
                """)
            .execute()
            .path("updateMcpComponentWithTools.id")
            .entity(String.class)
            .isEqualTo("1");

        verify(mcpServerFacade).update(any(McpComponent.class), eq(Set.of("ROLE_ADMIN")), any());
    }

    @Test
    void testGetMcpComponentsByServerIdResolvesMcpServerCatalogEntries() {
        McpComponent notionMcpComponent = createMockMcpComponent(1L, "mcpClient", 1);
        McpComponent customMcpComponent = createMockMcpComponent(2L, "mcpClient", 1);

        List<McpComponent> mcpComponents = List.of(notionMcpComponent, customMcpComponent);

        when(mcpServerFacade.getMcpServerMcpComponents(1L)).thenReturn(mcpComponents);
        when(mcpServerFacade.getMcpComponentCatalogEntries(mcpComponents))
            .thenReturn(
                Map.of(
                    1L,
                    new McpServerCatalogEntryDTO(
                        "notion", "Notion", "Notion workspace", "https://mcp.notion.com/mcp", List.of(),
                        "httpStreamable", null, null, null)));

        this.graphQlTester
            .document("""
                query {
                    mcpComponentsByServerId(mcpServerId: "1") {
                        id
                        mcpServerCatalogEntry {
                            slug
                            title
                        }
                    }
                }
                """)
            .execute()
            .path("mcpComponentsByServerId[0].mcpServerCatalogEntry.slug")
            .entity(String.class)
            .isEqualTo("notion")
            .path("mcpComponentsByServerId[0].mcpServerCatalogEntry.title")
            .entity(String.class)
            .isEqualTo("Notion")
            .path("mcpComponentsByServerId[1].mcpServerCatalogEntry")
            .valueIsNull();

        verify(mcpServerFacade).getMcpComponentCatalogEntries(mcpComponents);
    }

    private McpComponent createMockMcpComponent(Long id, String componentName, int componentVersion) {
        McpComponent component = new McpComponent(componentName, componentVersion, 1L, 1L);

        component.setId(id);
        component.setVersion(1);

        return component;
    }
}
