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

package com.bytechef.ai.mcp.server.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ai.mcp.server.domain.ManagementMcpToolArea;
import com.bytechef.ai.mcp.server.service.ManagementMcpToolServiceImpl;
import com.bytechef.ai.mcp.server.spi.McpServerToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolCallbackContributor;
import com.bytechef.ai.tool.AgentToolScope;
import com.bytechef.ai.tool.ContributedToolCallback;
import com.bytechef.ai.tool.EnvironmentScopedToolCallback;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.tool.config.AssetFileViewerMcpContributorConfiguration;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.facade.WorkspaceFacade;
import com.bytechef.automation.configuration.tool.ProjectTools;
import com.bytechef.automation.configuration.tool.ProjectWorkflowLifecycleTools;
import com.bytechef.automation.configuration.tool.WorkspaceTools;
import com.bytechef.automation.configuration.tool.config.ProjectMcpContributorConfiguration;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.automation.data.table.tool.config.DataTableMcpContributorConfiguration;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.jackson.config.JacksonConfiguration;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.Property;
import com.bytechef.platform.configuration.service.PropertyService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.mcp.server.FilterableMcpAsyncServer;
import com.bytechef.platform.security.domain.ApiKey;
import com.bytechef.platform.security.web.mcp.McpApiKeyEntity;
import com.bytechef.platform.security.web.mcp.TestMcpApiKeyAuthentications;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.modelcontextprotocol.server.McpAsyncServerExchange;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import reactor.core.publisher.Hooks;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.xml.XmlMapper;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class ManagementMcpServerConfigurationIntTest {

    private static final List<String> WORKSPACE_SCOPED_TOOL_NAMES = List.of(
        "listProjects", "createProject", "searchWorkflows");

    private final ApplicationContextRunner noContributorApplicationContextRunner = new ApplicationContextRunner()
        .withBean(ApplicationProperties.class, ApplicationProperties::new)
        .withUserConfiguration(ManagementMcpServerConfiguration.class, JacksonConfiguration.class)
        .withBean(PropertyService.class, () -> mock(PropertyService.class))
        .withBean(ManagementMcpToolServiceImpl.class)
        .withBean(ObjectMapper.class, () -> JsonMapper.builder()
            .build())
        .withBean(XmlMapper.class, () -> XmlMapper.builder()
            .build());

    private final ApplicationContextRunner applicationContextRunner = noContributorApplicationContextRunner
        .withBean(ProjectTools.class, () -> mock(ProjectTools.class))
        .withBean(ProjectWorkflowLifecycleTools.class, () -> mock(ProjectWorkflowLifecycleTools.class))
        .withBean(WorkspaceTools.class, () -> mock(WorkspaceTools.class))
        .withUserConfiguration(ProjectMcpContributorConfiguration.class);

    @Test
    void testToolCallbackProviderIsNotRegisteredAsBean() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ToolCallbackProvider.class);
        });
    }

    @Test
    void testMcpAsyncServersAreRegisteredForTenantAnchoredAndCanonicalEndpoints() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBeansOfType(FilterableMcpAsyncServer.class))
                .containsOnlyKeys("mcpAsyncServer", "canonicalMcpAsyncServer");
            assertThat(context.getBeansOfType(WebMvcStreamableServerTransportProvider.class))
                .containsOnlyKeys(
                    "webMvcStreamableHttpServerTransportProvider",
                    "canonicalWebMvcStreamableHttpServerTransportProvider");
        });
    }

    @Test
    void testIncludesContributedCallbacksAlongsideProjectTools() {
        ToolCallback contributedToolCallback = mock(ToolCallback.class);

        when(contributedToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("buildWorkflow")
                .description("d")
                .inputSchema("{\"type\":\"object\"}")
                .build());

        McpServerToolCallbackContributor contributor = () -> List.of(contributedToolCallback);

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> contributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                ManagementMcpServerConfiguration configuration =
                    context.getBean(ManagementMcpServerConfiguration.class);

                ToolCallbackProvider toolCallbackProvider = configuration.toolCallbackProvider();

                List<String> toolNames = Arrays.stream(toolCallbackProvider.getToolCallbacks())
                    .map(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .toList();

                assertThat(toolNames).contains("buildWorkflow");
            });
    }

    @Test
    void testToolCallbackProviderExposesTheValidatingUpdateWorkflowButNoPartialWrites() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            assertThat(getToolNames(context.getBean(ManagementMcpServerConfiguration.class)))
                .contains("deleteWorkflow", "saveWorkflowTestConnection", "updateWorkflow", "createProjectWorkflow")
                .doesNotContain(
                    "getActionDefinition", "listComponents", "getTaskProperties",
                    "listTaskDispatchers", "updateScriptComponentCode");
        });
    }

    @Test
    void testToolCallbackProviderExposesOneToolPerProjectAndWorkflowRead() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            assertThat(getToolNames(context.getBean(ManagementMcpServerConfiguration.class)))
                .containsExactlyInAnyOrder(
                    "listWorkspaces", "listProjects", "getProject", "createProject", "updateProject",
                    "deleteProject", "publishProject", "getWorkflow", "listWorkflows", "searchWorkflows",
                    "checkWorkflow", "deleteWorkflow", "saveWorkflowNodeSampleOutput", "saveWorkflowTestConnection",
                    "updateWorkflow", "createProjectWorkflow");
        });
    }

    @Test
    void testServesGetWorkflowReadOnlyWithTheWorkflowEditor() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ManagementMcpServerConfiguration configuration = context.getBean(ManagementMcpServerConfiguration.class);

            McpSchema.Tool getWorkflowTool = configuration.toolSpecifications()
                .stream()
                .map(McpServerFeatures.AsyncToolSpecification::tool)
                .filter(tool -> "getWorkflow".equals(tool.name()))
                .findFirst()
                .orElseThrow();

            assertThat(getWorkflowTool.meta()).containsEntry("ui",
                Map.of("resourceUri", "ui://bytechef/workflow-viewer"));
            assertThat(getWorkflowTool.annotations()
                .readOnlyHint()).isTrue();
            assertThat(configuration.instructions()).contains("getWorkflow shows a workflow's canvas");
        });
    }

    @Test
    void testWorkflowScopedWritesAcceptAnEnvironment() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ManagementMcpServerConfiguration configuration = context.getBean(ManagementMcpServerConfiguration.class);

            assertThat(Arrays.stream(configuration.toolCallbackProvider()
                .getToolCallbacks())
                .map(ToolCallback::getToolDefinition)
                .filter(definition -> List.of("updateWorkflow", "saveWorkflowTestConnection")
                    .contains(definition.name())))
                        .hasSize(2)
                        .allSatisfy(definition -> assertThat(definition.inputSchema()).contains("\"environment\""));
        });
    }

    @Test
    void testServesTheInstructionsAContributorSuppliesForItsTools() {
        ToolCallback contributedToolCallback = mock(ToolCallback.class);

        when(contributedToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("getWorkflowBuildInstructions")
                .description("d")
                .inputSchema("{\"type\":\"object\"}")
                .build());

        McpServerToolCallbackContributor contributor = new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(contributedToolCallback);
            }

            @Override
            public List<String> getInstructions(Set<String> toolNames) {
                return toolNames.contains("getWorkflowBuildInstructions")
                    ? List.of("To author a workflow yourself: call getWorkflowBuildInstructions.") : List.of();
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> contributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                ManagementMcpServerConfiguration configuration = context.getBean(
                    ManagementMcpServerConfiguration.class);

                assertThat(configuration.instructions()).contains(
                    "To author a workflow yourself: call getWorkflowBuildInstructions.");
            });
    }

    @Test
    void testInstructionsLeaveOutToolsOfADisabledPart() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ApplicationProperties applicationProperties = new ApplicationProperties();

            ApplicationProperties.Automation automation = applicationProperties.getAutomation();

            automation.setEnabled(false);

            List<McpServerToolCallbackContributor> contributors =
                context.getBeanProvider(McpServerToolCallbackContributor.class)
                    .orderedStream()
                    .toList();
            PropertyService propertyService = context.getBean(PropertyService.class);

            ManagementMcpServerConfiguration configuration = new ManagementMcpServerConfiguration(
                contributors, context.getBeanProvider(AgentToolCallbackContributor.class),
                new ManagementMcpToolServiceImpl(applicationProperties, contributors, propertyService),
                propertyService);

            assertThat(configuration.instructions()).doesNotContain("getWorkflow shows a workflow's canvas");
        });
    }

    @Test
    void testListToolsTakeAnOptionalQuery() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            ManagementMcpServerConfiguration configuration = context.getBean(ManagementMcpServerConfiguration.class);

            assertThat(Arrays.stream(configuration.toolCallbackProvider()
                .getToolCallbacks())
                .map(ToolCallback::getToolDefinition)
                .filter(definition -> List.of("listProjects", "listWorkflows")
                    .contains(definition.name())))
                        .hasSize(2)
                        .allSatisfy(definition -> assertThat(definition.inputSchema()).contains("\"query\""));
        });
    }

    @Test
    void testBuildsTheContributedCallbacksOnlyAfterJsonUtilsIsInitialized() {
        ToolCallback probeToolCallback = mock(ToolCallback.class);

        when(probeToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("probe")
                .description("d")
                .inputSchema("{\"type\":\"object\",\"properties\":{}}")
                .build());

        McpServerToolCallbackContributor contributor = () -> List.of(
            new EnvironmentScopedToolCallback(probeToolCallback));

        JsonUtils.setObjectMapper(null);

        try {
            applicationContextRunner
                .withBean(McpServerToolCallbackContributor.class, () -> contributor)
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    assertThat(getToolNames(context.getBean(ManagementMcpServerConfiguration.class)))
                        .contains("probe");
                });
        } finally {
            JsonUtils.setObjectMapper(
                JsonMapper.builder()
                    .build());
        }
    }

    @Test
    void testWorksWithNoContributors() {
        noContributorApplicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(McpServerToolCallbackContributor.class);

            ManagementMcpServerConfiguration configuration = context.getBean(ManagementMcpServerConfiguration.class);

            ToolCallbackProvider toolCallbackProvider = configuration.toolCallbackProvider();

            assertThat(toolCallbackProvider.getToolCallbacks()).isNotNull();
        });
    }

    @Test
    void testHintsMarkTheToolsTheAiHubGatesAsDestructive() {
        ToolCallback createProjectToolCallback = mock(ToolCallback.class);

        when(createProjectToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("createProject")
                .description("d")
                .inputSchema("{\"type\":\"object\"}")
                .build());

        AgentToolCallbackContributor agentToolCallbackContributor = scope -> scope == AgentToolScope.AI_HUB
            ? List.of(new ContributedToolCallback(createProjectToolCallback, false, true))
            : List.of();

        applicationContextRunner
            .withBean(AgentToolCallbackContributor.class, () -> agentToolCallbackContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                Map<String, McpSchema.ToolAnnotations> annotations = context
                    .getBean(ManagementMcpServerConfiguration.class)
                    .toolSpecifications()
                    .stream()
                    .map(McpServerFeatures.AsyncToolSpecification::tool)
                    .collect(Collectors.toMap(McpSchema.Tool::name, McpSchema.Tool::annotations));

                assertThat(annotations.get("createProject")).satisfies(toolAnnotations -> {
                    assertThat(toolAnnotations.readOnlyHint()).isFalse();
                    assertThat(toolAnnotations.destructiveHint()).isTrue();
                });
                assertThat(annotations.get("listProjects")
                    .readOnlyHint()).isTrue();
                assertThat(annotations.get("updateWorkflow")).satisfies(toolAnnotations -> {
                    assertThat(toolAnnotations.readOnlyHint()).isFalse();
                    assertThat(toolAnnotations.destructiveHint()).isFalse();
                });
            });
    }

    @Test
    void testListsAdminOnlyToolsOnlyToCallersWithTheAdminAuthority() {
        McpServerToolCallbackContributor adminOnlyContributor = new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(createToolCallback("createCodeWorkflow"));
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> adminOnlyContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                    context.getBean(ManagementMcpServerConfiguration.class)
                        .toolSpecificationsResolver();

                assertThat(getToolNames(toolSpecificationsResolver.apply(
                    TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L))))
                        .contains("listProjects")
                        .doesNotContain("createCodeWorkflow");

                TestingAuthenticationToken signedInUser = new TestingAuthenticationToken(
                    "user@localhost.com", null, "ROLE_USER");

                assertThat(getToolNames(toolSpecificationsResolver.apply(signedInUser)))
                    .contains("listProjects")
                    .doesNotContain("createCodeWorkflow");

                TestingAuthenticationToken signedInAdmin = new TestingAuthenticationToken(
                    "admin@localhost.com", null, "ROLE_ADMIN");

                assertThat(getToolNames(toolSpecificationsResolver.apply(signedInAdmin)))
                    .contains("listProjects", "createCodeWorkflow");

                assertThat(getToolNames(toolSpecificationsResolver.apply(createAdminApiKeyAuthentication())))
                    .contains("listProjects", "createCodeWorkflow");
            });
    }

    @Test
    void testListsAdminOnlyEmbeddedToolsToSignedInAdminsOnly() {
        McpServerToolCallbackContributor embeddedContributor = new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(createToolCallback("listIntegrations"));
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return true;
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> embeddedContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                    context.getBean(ManagementMcpServerConfiguration.class)
                        .toolSpecificationsResolver();

                TestingAuthenticationToken signedInUser = new TestingAuthenticationToken(
                    "user@localhost.com", null, "ROLE_USER");

                assertThat(getToolNames(toolSpecificationsResolver.apply(signedInUser)))
                    .contains("listProjects")
                    .doesNotContain("listIntegrations");

                TestingAuthenticationToken signedInAdmin = new TestingAuthenticationToken(
                    "admin@localhost.com", null, "ROLE_ADMIN");

                assertThat(getToolNames(toolSpecificationsResolver.apply(signedInAdmin)))
                    .contains("listProjects", "listIntegrations");
            });
    }

    @Test
    void testListsScopeCheckedEmbeddedToolsToNonAdminsButKeepsAdminOnlyToolsHidden() {
        McpServerToolCallbackContributor embeddedContributor = new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(
                    createToolCallback("listIntegrations"), createToolCallback("createIntegrationCodeWorkflow"));
            }

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return Set.of(PlatformType.EMBEDDED);
            }

            @Override
            public boolean isAdminRequired(String toolName) {
                return toolName.equals("createIntegrationCodeWorkflow");
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> embeddedContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                    context.getBean(ManagementMcpServerConfiguration.class)
                        .toolSpecificationsResolver();

                TestingAuthenticationToken signedInUser = new TestingAuthenticationToken(
                    "user@localhost.com", null, "ROLE_USER");

                assertThat(getToolNames(toolSpecificationsResolver.apply(signedInUser)))
                    .contains("listProjects", "listIntegrations")
                    .doesNotContain("createIntegrationCodeWorkflow");
                assertThat(getToolNames(toolSpecificationsResolver.apply(
                    TestMcpApiKeyAuthentications.getWorkspaceApiKeyAuthentication(Environment.DEVELOPMENT, 3L))))
                        .contains("listProjects")
                        .doesNotContain("listIntegrations", "createIntegrationCodeWorkflow");
            });
    }

    @Test
    void testListsOnlyTheToolsOfTheCallingKeyType() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                context.getBean(ManagementMcpServerConfiguration.class)
                    .toolSpecificationsResolver();

            assertThat(getToolNames(toolSpecificationsResolver.apply(
                TestMcpApiKeyAuthentications.getEmbeddedApiKeyAuthentication(Environment.STAGING))))
                    .doesNotContain("listProjects");
            assertThat(getToolNames(toolSpecificationsResolver.apply(null))).isEmpty();
        });
    }

    @Test
    void testSwitchedOffToolIsMissingFromToolList() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            mockToolSettings(
                context.getBean(PropertyService.class), Map.of("disabledToolNames", List.of("createProject")));

            Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                context.getBean(ManagementMcpServerConfiguration.class)
                    .toolSpecificationsResolver();

            assertThat(getToolNames(toolSpecificationsResolver.apply(createSignedInAdmin())))
                .contains("listProjects", "updateProject")
                .doesNotContain("createProject");
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSwitchedOffToolIsFilteredOnBothServers() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            mockToolSettings(
                context.getBean(PropertyService.class),
                Map.of("disabledToolNames", List.of("deleteProject", "deleteWorkflow")));

            SecurityContextHolder.getContext()
                .setAuthentication(createSignedInAdmin());

            try {
                for (String serverName : List.of("mcpAsyncServer", "canonicalMcpAsyncServer")) {
                    FilterableMcpAsyncServer server = context.getBean(serverName, FilterableMcpAsyncServer.class);

                    Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter =
                        (Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>>) ReflectionTestUtils
                            .getField(server, "toolFilter");

                    assertThat(toolFilter).isNotNull();
                    assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                        .as(serverName)
                        .contains("listProjects")
                        .doesNotContain("deleteProject", "deleteWorkflow");
                }
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSwitchedOffReadToolIsFilteredOnBothServers() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            mockToolSettings(context.getBean(PropertyService.class),
                Map.of("disabledToolNames", List.of("getProject")));

            SecurityContextHolder.getContext()
                .setAuthentication(createSignedInAdmin());

            try {
                for (String serverName : List.of("mcpAsyncServer", "canonicalMcpAsyncServer")) {
                    FilterableMcpAsyncServer server = context.getBean(serverName, FilterableMcpAsyncServer.class);

                    Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter =
                        (Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>>) ReflectionTestUtils
                            .getField(server, "toolFilter");

                    assertThat(toolFilter).isNotNull();
                    assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                        .as(serverName)
                        .contains("listProjects", "deleteProject")
                        .doesNotContain("getProject");
                }
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
    }

    @Test
    void testStoredDisabledGroupsHideNothing() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PropertyService propertyService = context.getBean(PropertyService.class);

            Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                context.getBean(ManagementMcpServerConfiguration.class)
                    .toolSpecificationsResolver();

            mockToolSettings(propertyService, Map.of());

            List<String> allToolNames = getToolNames(toolSpecificationsResolver.apply(createSignedInAdmin()));

            mockToolSettings(propertyService, Map.of("disabledGroups", List.of("VIEW", "EDIT", "DELETE")));

            assertThat(getToolNames(toolSpecificationsResolver.apply(createSignedInAdmin())))
                .containsExactlyInAnyOrderElementsOf(allToolNames)
                .contains("deleteProject", "getProject");
        });
    }

    @Test
    void testSettingsReadOnEveryRequest() {
        applicationContextRunner.run(context -> {
            assertThat(context).hasNotFailed();

            PropertyService propertyService = context.getBean(PropertyService.class);

            Function<Authentication, List<McpServerFeatures.AsyncToolSpecification>> toolSpecificationsResolver =
                context.getBean(ManagementMcpServerConfiguration.class)
                    .toolSpecificationsResolver();

            mockToolSettings(propertyService, Map.of("disabledToolNames", List.of("deleteProject")));

            assertThat(getToolNames(toolSpecificationsResolver.apply(createSignedInAdmin())))
                .doesNotContain("deleteProject");

            mockToolSettings(propertyService, Map.of());

            assertThat(getToolNames(toolSpecificationsResolver.apply(createSignedInAdmin())))
                .contains("deleteProject");
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSwitchedOffAreaIsFilteredOnBothServers() {
        ToolCallback dataTableToolCallback = mock(ToolCallback.class);

        when(dataTableToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("listDataTables")
                .description("d")
                .inputSchema("{\"type\":\"object\"}")
                .build());

        McpServerToolCallbackContributor dataTableContributor = new McpServerToolCallbackContributor() {

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return List.of(dataTableToolCallback);
            }

            @Override
            public ManagementMcpToolArea getToolArea() {
                return ManagementMcpToolArea.DATA_TABLES;
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> dataTableContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                PropertyService propertyService = context.getBean(PropertyService.class);

                SecurityContextHolder.getContext()
                    .setAuthentication(createSignedInAdmin());

                try {
                    for (String serverName : List.of("mcpAsyncServer", "canonicalMcpAsyncServer")) {
                        FilterableMcpAsyncServer server = context.getBean(serverName, FilterableMcpAsyncServer.class);

                        Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter =
                            (Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>>) ReflectionTestUtils
                                .getField(server, "toolFilter");

                        assertThat(toolFilter).isNotNull();

                        mockToolSettings(propertyService, Map.of("disabledAreas", List.of("DATA_TABLES")));

                        assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                            .as(serverName)
                            .contains("listProjects")
                            .doesNotContain("listDataTables");

                        mockToolSettings(propertyService, Map.of());

                        assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                            .as(serverName)
                            .contains("listProjects", "listDataTables");
                    }
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSwitchedOffSectionIsFilteredOnBothServers() {
        Map<String, Set<PlatformType>> platformTypesByToolName = Map.of(
            "getAutomationSectionThing", Set.of(PlatformType.AUTOMATION),
            "getEmbeddedSectionThing", Set.of(PlatformType.EMBEDDED),
            "getPlatformSectionThing", Set.of(PlatformType.AUTOMATION, PlatformType.EMBEDDED));

        McpServerToolCallbackContributor sectionContributor = new McpServerToolCallbackContributor() {

            @Override
            public Set<PlatformType> getPlatformTypes(String toolName) {
                return platformTypesByToolName.get(toolName);
            }

            @Override
            public List<ToolCallback> getToolCallbacks() {
                return platformTypesByToolName.keySet()
                    .stream()
                    .sorted()
                    .map(ManagementMcpServerConfigurationIntTest::createToolCallback)
                    .toList();
            }
        };

        applicationContextRunner
            .withBean(McpServerToolCallbackContributor.class, () -> sectionContributor)
            .run(context -> {
                assertThat(context).hasNotFailed();

                PropertyService propertyService = context.getBean(PropertyService.class);

                try {
                    for (String serverName : List.of("mcpAsyncServer", "canonicalMcpAsyncServer")) {
                        FilterableMcpAsyncServer server = context.getBean(serverName, FilterableMcpAsyncServer.class);

                        Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>> toolFilter =
                            (Function<McpAsyncServerExchange, List<McpServerFeatures.AsyncToolSpecification>>) ReflectionTestUtils
                                .getField(server, "toolFilter");

                        assertThat(toolFilter).isNotNull();

                        SecurityContextHolder.getContext()
                            .setAuthentication(createSignedInAdmin());

                        mockToolSettings(propertyService, Map.of("disabledSections", List.of("AUTOMATION")));

                        assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                            .as(serverName)
                            .contains("getEmbeddedSectionThing", "getPlatformSectionThing")
                            .doesNotContain("getAutomationSectionThing", "listProjects");

                        SecurityContextHolder.getContext()
                            .setAuthentication(
                                TestMcpApiKeyAuthentications.getEmbeddedApiKeyAuthentication(Environment.STAGING));

                        mockToolSettings(propertyService, Map.of("disabledSections", List.of("EMBEDDED")));

                        assertThat(getToolNames(toolFilter.apply(mock(McpAsyncServerExchange.class))))
                            .as(serverName)
                            .containsExactly("getPlatformSectionThing");
                    }
                } finally {
                    SecurityContextHolder.clearContext();
                }
            });
    }

    private static TestingAuthenticationToken createSignedInAdmin() {
        return new TestingAuthenticationToken("admin@localhost.com", null, "ROLE_ADMIN");
    }

    private static void mockToolSettings(PropertyService propertyService, Map<String, ?> value) {
        Property property = new Property();

        property.setValue(value);

        when(propertyService.fetchProperty("mcp.server.tools", Property.Scope.PLATFORM, null))
            .thenReturn(Optional.of(property));
    }

    private static Authentication createAdminApiKeyAuthentication() {
        ApiKey apiKey = new ApiKey();

        apiKey.setId(4L);
        apiKey.setSecretKey(String.valueOf(UUID.randomUUID()));

        List<GrantedAuthority> authorities = List.of(new SimpleGrantedAuthority("ROLE_ADMIN"));

        TestingAuthenticationToken authentication = new TestingAuthenticationToken(
            new McpApiKeyEntity(apiKey, "admin@localhost.com", authorities), null, authorities);

        authentication.setAuthenticated(true);

        return authentication;
    }

    private static ToolCallback createToolCallback(String toolName) {
        ToolCallback toolCallback = mock(ToolCallback.class);

        when(toolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name(toolName)
                .description(toolName)
                .inputSchema("{\"type\":\"object\"}")
                .build());

        return toolCallback;
    }

    private static List<String> getToolNames(List<McpServerFeatures.AsyncToolSpecification> toolSpecifications) {
        return toolSpecifications.stream()
            .map(toolSpecification -> toolSpecification.tool()
                .name())
            .toList();
    }

    private static List<String> getToolNames(ManagementMcpServerConfiguration configuration) {
        return Arrays.stream(configuration.toolCallbackProvider()
            .getToolCallbacks())
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }

    @Nested
    class WorkspaceScopedToolsTest {

        @Test
        void testListWorkspacesIsExposed() {
            applicationContextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                ManagementMcpServerConfiguration configuration =
                    context.getBean(ManagementMcpServerConfiguration.class);

                ToolCallbackProvider toolCallbackProvider = configuration.toolCallbackProvider();

                assertThat(toolCallbackProvider.getToolCallbacks())
                    .extracting(toolCallback -> toolCallback.getToolDefinition()
                        .name())
                    .contains("listWorkspaces");
            });
        }

        @Test
        void testToolsThatWorkWithinAWorkspaceAcceptWorkspaceId() {
            applicationContextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                ManagementMcpServerConfiguration configuration =
                    context.getBean(ManagementMcpServerConfiguration.class);

                ToolCallbackProvider toolCallbackProvider = configuration.toolCallbackProvider();

                List<ToolDefinition> toolDefinitions = Arrays.stream(toolCallbackProvider.getToolCallbacks())
                    .map(ToolCallback::getToolDefinition)
                    .filter(toolDefinition -> WORKSPACE_SCOPED_TOOL_NAMES.contains(toolDefinition.name()))
                    .toList();

                assertThat(toolDefinitions)
                    .extracting(ToolDefinition::name)
                    .containsExactlyInAnyOrderElementsOf(WORKSPACE_SCOPED_TOOL_NAMES);
                assertThat(toolDefinitions)
                    .allSatisfy(toolDefinition -> assertThat(toolDefinition.inputSchema()).contains("workspaceId"));
            });
        }
    }

    @Nested
    class McpAppViewerToolsTest {

        private final WorkspaceDataTableFacade workspaceDataTableFacade = mock(WorkspaceDataTableFacade.class);
        private final WorkspaceFacade workspaceFacade = mock(WorkspaceFacade.class);

        private final ApplicationContextRunner viewerApplicationContextRunner = applicationContextRunner
            .withUserConfiguration(AssetFileViewerMcpContributorConfiguration.class,
                DataTableMcpContributorConfiguration.class)
            .withBean(AssetFileFacade.class, () -> mock(AssetFileFacade.class))
            .withBean(WorkspaceDataTableFacade.class, () -> workspaceDataTableFacade)
            .withBean(WorkspaceFacade.class, () -> workspaceFacade);

        @Test
        void testServesQueryDataTableAndGetAssetFileContentReadOnlyWithTheirViewers() {
            viewerApplicationContextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                Map<String, McpSchema.Tool> tools = getTools(context.getBean(ManagementMcpServerConfiguration.class));

                assertThat(tools.get("queryDataTable")
                    .meta()).containsEntry("ui", Map.of("resourceUri", "ui://bytechef/data-table-viewer"));
                assertThat(tools.get("getAssetFileContent")
                    .meta()).containsEntry("ui", Map.of("resourceUri", "ui://bytechef/file-viewer"));

                assertThat(List.of(tools.get("queryDataTable"), tools.get("getAssetFileContent")))
                    .allSatisfy(tool -> {
                        assertThat(tool.annotations()
                            .readOnlyHint()).isTrue();
                        assertThat(JsonUtils.write(tool.inputSchema())).contains("\"workspaceId\"");
                    });

                assertThat(context.getBean(ManagementMcpServerConfiguration.class)
                    .instructions())
                        .contains("queryDataTable shows the rows", "getAssetFileContent shows the content");
            });
        }

        @Test
        void testQueryDataTableResultCarriesTheRowsForTheViewer() {
            when(workspaceFacade.getMyWorkspaces()).thenReturn(List.of(new Workspace(42L, "Workspace 42")));
            when(workspaceDataTableFacade.listTables(42L, 0L)).thenReturn(
                List.of(new DataTableInfo(7L, "leads", null, null, List.of(), Instant.EPOCH)));
            when(workspaceDataTableFacade.listRows(7L, 50, 0, 0L)).thenReturn(
                List.of(new DataTableRow(1L, Map.of("name", "Ada"))));

            TestingAuthenticationToken authentication = new TestingAuthenticationToken("admin@localhost.com", null);

            authentication.setAuthenticated(true);

            SecurityContextHolder.getContext()
                .setAuthentication(authentication);

            viewerApplicationContextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                McpSchema.CallToolResult callToolResult = callQueryDataTable(
                    context.getBean(ManagementMcpServerConfiguration.class));

                assertThat(callToolResult.isError()).isNotEqualTo(Boolean.TRUE);
                assertThat(callToolResult.structuredContent())
                    .isEqualTo(Map.of("rows", List.of(Map.of("rowId", 1, "values", Map.of("name", "Ada")))));
            });
        }

        @Test
        void testEmbeddedApiKeyIsRefusedAnAutomationToolAcrossTheReactiveDispatch() {
            SecurityContextHolder.getContext()
                .setAuthentication(
                    TestMcpApiKeyAuthentications.getEmbeddedApiKeyAuthentication(Environment.DEVELOPMENT));

            viewerApplicationContextRunner.run(context -> {
                assertThat(context).hasNotFailed();

                McpSchema.CallToolResult callToolResult = callQueryDataTable(
                    context.getBean(ManagementMcpServerConfiguration.class));

                assertThat(callToolResult.isError()).isTrue();
                assertThat(JsonUtils.write(callToolResult.content()))
                    .contains("queryDataTable is not available with an Embedded API key");
                verify(workspaceDataTableFacade, never()).listRows(anyLong(), anyInt(), anyInt(), anyLong());
            });
        }

        private McpSchema.CallToolResult callQueryDataTable(ManagementMcpServerConfiguration configuration) {
            Hooks.enableAutomaticContextPropagation();

            McpServerFeatures.AsyncToolSpecification toolSpecification = configuration.toolSpecifications()
                .stream()
                .filter(specification -> "queryDataTable".equals(specification.tool()
                    .name()))
                .findFirst()
                .orElseThrow();

            return toolSpecification.callHandler()
                .apply(
                    mock(McpAsyncServerExchange.class),
                    McpSchema.CallToolRequest.builder()
                        .name("queryDataTable")
                        .arguments(Map.of("workspaceId", 42, "environment", "DEVELOPMENT", "dataTableId", "7"))
                        .build())
                .block();
        }

        private static Map<String, McpSchema.Tool> getTools(ManagementMcpServerConfiguration configuration) {
            return configuration.toolSpecifications()
                .stream()
                .map(McpServerFeatures.AsyncToolSpecification::tool)
                .collect(Collectors.toMap(McpSchema.Tool::name, Function.identity()));
        }
    }
}
