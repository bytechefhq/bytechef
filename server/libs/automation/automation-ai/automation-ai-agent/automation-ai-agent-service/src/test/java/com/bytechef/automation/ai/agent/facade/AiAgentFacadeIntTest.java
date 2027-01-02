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

package com.bytechef.automation.ai.agent.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.repository.WorkflowCrudRepository;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.config.AutomationAiAgentIntTestConfiguration;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.dto.AiAgentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentDeploymentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentRespondentDTO;
import com.bytechef.automation.ai.agent.dto.AiAgentRespondentsProblem;
import com.bytechef.automation.ai.agent.dto.AiAgentVersionDTO;
import com.bytechef.automation.ai.agent.dto.ChatAgentDTO;
import com.bytechef.automation.ai.agent.event.AiAgentProjectPublishPreListener;
import com.bytechef.automation.ai.agent.exception.AiAgentErrorType;
import com.bytechef.automation.ai.agent.repository.AiAgentChannelRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentElementRepository;
import com.bytechef.automation.ai.agent.repository.AiAgentRepository;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.ai.agent.util.AiAgentSettingsUtils;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.listener.ProjectDeleteEventListener;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.repository.ProjectDeploymentRepository;
import com.bytechef.automation.configuration.repository.ProjectDeploymentWorkflowRepository;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.repository.ProjectWorkflowRepository;
import com.bytechef.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfiguration;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.dto.McpClientToolDTO;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = AutomationAiAgentIntTestConfiguration.class,
    properties = "bytechef.workflow.repository.jdbc.enabled=true")
@Import(PostgreSQLContainerConfiguration.class)
class AiAgentFacadeIntTest {

    private static final String CHAT_TRIGGER_NAME = "chat_1";

    private static final long MCP_CONNECTION_ID = 110L;

    private static final String SLACK_CHANNEL_TYPE = "slack";

    private static final Map<String, Object> MULTIPLICATION_TOOL = Map.of(
        "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "modelFilledInputs",
        List.of("firstNumber", "secondNumber"));

    private static final Respondent ANA = new Respondent(Place.BYTECHEF, "ana@example.com", "Ana");

    private static final Respondent MARKO = new Respondent(Place.BYTECHEF, "marko@example.com", null);

    @Autowired
    private AiAgentFacade agentFacade;

    @Autowired
    private AiAgentProjectPublishPreListener aiAgentProjectPublishPreListener;

    @Autowired
    private ClusterElementDefinitionFacade clusterElementDefinitionFacade;

    @Autowired
    private ProjectOwnershipService projectOwnershipService;

    @Autowired
    private ProjectService projectService;

    @MockitoSpyBean
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @MockitoSpyBean
    private ProjectWorkflowService projectWorkflowService;

    @Autowired
    private WorkflowService workflowService;

    @Autowired
    private AiAgentRepository agentRepository;

    @MockitoSpyBean
    private AiAgentService agentService;

    @Autowired
    private AiAgentChannelRepository agentChannelRepository;

    @Autowired
    private AiAgentElementRepository agentElementRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private ProjectWorkflowRepository projectWorkflowRepository;

    @Autowired
    private ProjectDeploymentRepository projectDeploymentRepository;

    @Autowired
    private WorkflowCrudRepository workflowCrudRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Autowired
    private ProjectDeploymentWorkflowRepository projectDeploymentWorkflowRepository;

    @Autowired
    private TriggerDefinitionService triggerDefinitionService;

    @Autowired
    private UserService userService;

    @Autowired
    private WorkflowTestConfigurationService workflowTestConfigurationService;

    @Autowired
    private List<ProjectDeleteEventListener> projectDeleteEventListeners;

    private Long workspaceId;

    @BeforeEach
    void beforeEach() {
        Workspace workspace = workspaceRepository.save(new Workspace("test-workspace"));

        workspaceId = workspace.getId();
    }

    @AfterEach
    void afterEach() {
        Mockito.reset(clusterElementDefinitionFacade, triggerDefinitionService, userService);

        agentElementRepository.deleteAll();
        agentChannelRepository.deleteAll();
        agentRepository.deleteAll();
        projectDeploymentWorkflowRepository.deleteAll();
        projectDeploymentRepository.deleteAll();
        projectWorkflowRepository.deleteAll();

        for (Workflow workflow : workflowCrudRepository.findAll()) {
            workflowCrudRepository.deleteById(workflow.getId());
        }

        projectRepository.deleteAll();
        workspaceRepository.deleteAll();
    }

    @Test
    void testCreateAgentWithoutProjectProvisionsVisibleProjectNamedAfterAgent() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", "Handles support questions", workspaceId, null);

        AiAgent agent = agentDTO.agent();
        Project project = projectService.getProject(agentService.getProjectId(agent));

        assertThat(project.getName()).isEqualTo("Support Bot");
        assertThat(
            projectOwnershipService.getOwnedProjectIds(List.of(project.getId()), EnumSet.allOf(ProjectOwner.class)))
                .isEmpty();

        ProjectWorkflow projectWorkflow = projectWorkflowService
            .fetchProjectWorkflow(
                project.getId(), project.getLastProjectVersion(), String.valueOf(agent.getProjectWorkflowUuid()))
            .orElseThrow();

        assertThat(projectWorkflow.getType()).isEqualTo(ProjectWorkflowType.AI_AGENT);

        String definition = draftDefinition(agent);

        assertThat(definition).contains("\"name\":\"chat_1\"");
        assertThat(definition).contains("\"name\":\"workflowCall_1\"");

        assertThat(agentDTO.channels()).extracting(AiAgentChannel::getChannelType)
            .containsExactlyInAnyOrder("chat", "workflowCall");
        assertThat(agentDTO.elements()).extracting(AiAgentElement::getKind)
            .containsExactly(AiAgentElement.KIND_CHAT_MEMORY);
        assertThat(agentDTO.unpublishedChanges()).isTrue();
        assertThat(agentDTO.lastPublishedVersion()).isZero();
    }

    @Test
    void testCreateAgentSuffixesProjectNameOnCollision() {
        agentFacade.createAgent("Support Bot", null, workspaceId, null);

        AiAgentDTO secondAgentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);

        Project secondProject = projectService.getProject(secondAgentDTO.projectId());

        assertThat(secondProject.getName()).isEqualTo("Support Bot (2)");
    }

    @Test
    void testGetAgentsReportsEachAgentsOwnProject() {
        AiAgentDTO firstAgentDTO = agentFacade.createAgent("First", null, workspaceId, null);

        long projectId = firstAgentDTO.projectId();

        AiAgentDTO secondAgentDTO = agentFacade.createAgent("Second", null, workspaceId, projectId);
        AiAgentDTO otherAgentDTO = agentFacade.createAgent("Other", null, workspaceId, null);

        long otherProjectId = otherAgentDTO.projectId();

        assertThat(otherProjectId).isNotEqualTo(projectId);

        Map<Long, Long> listedProjectIds = agentFacade.getAgents(workspaceId)
            .stream()
            .collect(Collectors.toMap(agentDTO -> agentDTO.agent()
                .getId(), AiAgentDTO::projectId));

        assertThat(listedProjectIds).isEqualTo(
            Map.of(
                firstAgentDTO.agent()
                    .getId(),
                projectId,
                secondAgentDTO.agent()
                    .getId(),
                projectId,
                otherAgentDTO.agent()
                    .getId(),
                otherProjectId));

        assertThat(agentFacade.getAgent(secondAgentDTO.agent()
            .getId())
            .projectId()).isEqualTo(projectId);
        assertThat(agentService.getProjectAgents(projectId))
            .extracting(AiAgent::getId)
            .containsExactlyInAnyOrder(firstAgentDTO.agent()
                .getId(),
                secondAgentDTO.agent()
                    .getId());
    }

    @Test
    void testTwoAgentsAndAWorkflowShareOneProject() {
        AiAgentDTO firstAgentDTO = agentFacade.createAgent("First", null, workspaceId, null);

        long projectId = firstAgentDTO.projectId();

        AiAgentDTO secondAgentDTO = agentFacade.createAgent("Second", null, workspaceId, projectId);

        Project project = projectService.getProject(projectId);

        Workflow userWorkflow = workflowService.create(
            "{\"label\":\"User workflow\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), userWorkflow.getId());

        assertThat(secondAgentDTO.projectId()).isEqualTo(projectId);
        assertThat(agentFacade.getDraftWorkflowId(firstAgentDTO.agent()
            .getId()))
                .isNotEqualTo(agentFacade.getDraftWorkflowId(secondAgentDTO.agent()
                    .getId()));

        agentFacade.updateAgent(
            firstAgentDTO.agent()
                .getId(),
            "First", null, "You are the first agent");

        assertThat(draftDefinition(firstAgentDTO.agent())).contains("You are the first agent");
        assertThat(draftDefinition(secondAgentDTO.agent())).doesNotContain("You are the first agent");
    }

    @Test
    void testCreateAgentRejectsProjectOfAnotherWorkspace() {
        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-workspace"));

        AiAgentDTO otherAgentDTO = agentFacade.createAgent("Other", null, otherWorkspace.getId(), null);

        long otherProjectId = otherAgentDTO.projectId();

        assertThatThrownBy(() -> agentFacade.createAgent("Intruder", null, workspaceId, otherProjectId))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testAgentAddedAfterProjectPublishReportsNeverPublished() {
        AiAgentDTO firstAgentDTO = createPublishableAgent("First");

        publishProject(firstAgentDTO.agent(), "v1");

        AiAgentDTO lateAgentDTO = agentFacade.createAgent(
            "Late", null, workspaceId, firstAgentDTO.projectId());

        assertThat(lateAgentDTO.lastPublishedVersion()).isZero();
        assertThat(lateAgentDTO.unpublishedChanges()).isTrue();
    }

    @Test
    void testAddModelElementRegeneratesDefinitionWithModelClusterElement() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        String definition = draftDefinition(agent);

        assertThat(definition).contains("\"openAi/v1/model\"");
    }

    @Test
    void testAddMcpToolWithoutAFilterStartsWithPermissions() {
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), MCP_CONNECTION_ID))
            .thenReturn(
                List.of(
                    createMcpRemoteTool("search", true), createMcpRemoteTool("create", false),
                    createMcpRemoteTool("fetch", null)));

        assertThat(addMcpTool(Map.of(), MCP_CONNECTION_ID)).isEqualTo(
            Map.of(
                "toolFilterType", "permissions", "readOnlyToolsPermission", "allow", "writeToolsPermission", "ask",
                "knownReadOnlyTools", List.of("search")));
    }

    @Test
    void testAddMcpToolStoresAnEmptyReadOnlyListWhenTheServerIsUnreachable() {
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), MCP_CONNECTION_ID))
            .thenThrow(new IllegalStateException("The server did not answer"));

        assertThat(addMcpTool(Map.of(), MCP_CONNECTION_ID))
            .containsEntry("toolFilterType", "permissions")
            .containsEntry("knownReadOnlyTools", List.of());
    }

    @Test
    void testAddMcpToolSurvivesAFailedTransactionWhileListing() {
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), MCP_CONNECTION_ID))
            .thenAnswer(invocation -> {
                assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();

                return List.of(createMcpRemoteTool("search", true));
            });

        assertThat(addMcpTool(Map.of(), MCP_CONNECTION_ID))
            .containsEntry("knownReadOnlyTools", List.of("search"));
    }

    @Test
    void testAddMcpToolWithoutAConnectionDoesNotCallTheServer() {
        assertThat(addMcpTool(Map.of(), null))
            .containsEntry("toolFilterType", "permissions")
            .containsEntry("knownReadOnlyTools", List.of());

        verifyNoInteractions(clusterElementDefinitionFacade);
    }

    @Test
    void testAddMcpToolKeepsTheGivenPermissions() {
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), MCP_CONNECTION_ID))
            .thenReturn(List.of(createMcpRemoteTool("search", true)));

        assertThat(
            addMcpTool(
                Map.of(
                    "toolFilterType", "permissions", "writeToolsPermission", "block", "toolPermissions",
                    Map.of("create", "ask")),
                MCP_CONNECTION_ID)).isEqualTo(
                    Map.of(
                        "toolFilterType", "permissions", "readOnlyToolsPermission", "allow", "writeToolsPermission",
                        "block", "toolPermissions", Map.of("create", "ask"), "knownReadOnlyTools",
                        List.of("search")));
    }

    @Test
    void testAddMcpToolKeepsAnExplicitFilter() {
        assertThat(
            addMcpTool(Map.of("toolFilterType", "include", "toolsToInclude", List.of("search")), MCP_CONNECTION_ID))
                .isEqualTo(Map.of("toolFilterType", "include", "toolsToInclude", List.of("search")));

        verifyNoInteractions(clusterElementDefinitionFacade);
    }

    @Test
    void testUpdateDoesNotChangeAnOlderElement() {
        AiAgent agent = createSupportAgent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, createMcpToolParameters(Map.of("toolFilterType", "all")),
            MCP_CONNECTION_ID);

        Map<String, Object> parameters = new HashMap<>(createMcpToolParameters(Map.of("toolFilterType", "all")));

        parameters.put("requiresApproval", true);

        agentFacade.updateAgentElement(tool.getId(), parameters, null);

        assertThat(getMcpToolParameters(tool.getId())).isEqualTo(Map.of("toolFilterType", "all"));

        verifyNoInteractions(clusterElementDefinitionFacade);
    }

    @Test
    void testImportDoesNotChangeAnElementWithoutAFilter() {
        AiAgent agent = createSupportAgent();

        AiAgentElement element = new AiAgentElement(agent.getId(), AiAgentElement.KIND_TOOL);

        element.setParameters(createMcpToolParameters(Map.of()));
        element.setPosition(1);

        agentElementRepository.save(element);

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, agentFacade.exportAgent(agent.getId()), null);

        AiAgentElement importedTool = importedDTO.elements()
            .stream()
            .filter(importedElement -> AiAgentElement.KIND_TOOL.equals(importedElement.getKind()))
            .findFirst()
            .orElseThrow();

        assertThat(getMcpToolParameters(importedTool.getId())).doesNotContainKey("toolFilterType");

        verifyNoInteractions(clusterElementDefinitionFacade);
    }

    @Test
    void testRequiresApprovalWithPermissionsIsRejected() {
        AiAgent agent = createSupportAgent();

        Map<String, Object> parameters = new HashMap<>(createMcpToolParameters(Map.of()));

        parameters.put("requiresApproval", true);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null, parameters, MCP_CONNECTION_ID))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("Set Ask first in the tool permissions instead of requiresApproval.");

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, createMcpToolParameters(Map.of()), null);

        parameters.put("parameters", Map.of("toolFilterType", "permissions"));

        assertThatThrownBy(() -> agentFacade.updateAgentElement(tool.getId(), parameters, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Set Ask first in the tool permissions instead of requiresApproval.");
    }

    @Test
    void testGetAgentMcpClientToolsListsTheServersTools() {
        when(clusterElementDefinitionFacade.listMcpTools("mcpClient", 1, "mcpTools", Map.of(), MCP_CONNECTION_ID))
            .thenReturn(List.of(createMcpRemoteTool("search", true), createMcpRemoteTool("fetch", null)));

        AiAgent agent = createSupportAgent();

        assertThat(agentFacade.getAgentMcpClientTools(agent.getId(), MCP_CONNECTION_ID)).containsExactly(
            new McpClientToolDTO("search", null, "search description", true),
            new McpClientToolDTO("fetch", null, "fetch description", false));
    }

    @Test
    void testGetAgentMcpClientToolsRejectsAnotherConnection() {
        AiAgent agent = createSupportAgent();

        long agentId = agent.getId();

        assertThatThrownBy(() -> agentFacade.getAgentMcpClientTools(agentId, 999L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("does not belong to the workspace");
        assertThatThrownBy(() -> agentFacade.getAgentMcpClientTools(agentId, 55L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("is a 'slack' connection");

        verifyNoInteractions(clusterElementDefinitionFacade);
    }

    private Map<String, Object> addMcpTool(Map<String, Object> toolParameters, Long connectionId) {
        AiAgent agent = createSupportAgent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, createMcpToolParameters(toolParameters), connectionId);

        return getMcpToolParameters(tool.getId());
    }

    private AiAgent createSupportAgent() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);

        return agentDTO.agent();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMcpToolParameters(long elementId) {
        AiAgentElement element = agentFacade.getAgentElement(elementId);

        Map<String, ?> parameters = element.getParameters();

        return (Map<String, Object>) parameters.get("parameters");
    }

    private static Map<String, Object> createMcpToolParameters(Map<String, Object> toolParameters) {
        return Map.of(
            "componentName", "mcpClient", "componentVersion", 1, "actionName", "mcpTools", "parameters",
            toolParameters);
    }

    private static McpRemoteTool createMcpRemoteTool(String name, Boolean readOnlyHint) {
        return new McpRemoteTool(
            name, null, name + " description", Map.of(), null,
            readOnlyHint == null ? null : Map.of("readOnlyHint", readOnlyHint));
    }

    @Test
    void testToolInputsLeftEmptyAreSuppliedByTheModel() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "parameters",
                Map.of("firstNumber", 2), "modelFilledInputs", List.of("secondNumber")),
            null);

        assertThat(draftDefinition(agent))
            .contains("\"firstNumber\":2,\"secondNumber\":\"=fromAi('secondNumber', 'NUMBER', {");
    }

    @Test
    void testInputsFilledByTheModelAreStoredAsExpressions() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "parameters",
                Map.of("firstNumber", 2), "modelFilledInputs", List.of("secondNumber")),
            null);

        AiAgentElement storedTool = agentFacade.getAgentElement(tool.getId());

        Map<String, ?> storedParameters = storedTool.getParameters();

        assertThat(storedParameters).containsOnlyKeys("componentName", "componentVersion", "actionName", "parameters");
        assertThat(storedParameters.get("parameters")).isEqualTo(
            Map.of(
                "firstNumber", 2, "secondNumber",
                "=fromAi('secondNumber', 'NUMBER', {'description': 'SecondNumber', 'required': true})"));
    }

    @Test
    void testAToolWithModelFilledInputsCanBeSavedFromTheEditor() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, MULTIPLICATION_TOOL, null);

        long toolId = tool.getId();

        AiAgentElement storedTool = agentFacade.getAgentElement(toolId);

        Map<String, Object> editedParameters = new HashMap<>(storedTool.getParameters());

        editedParameters.put(
            "parameters", Map.of("firstNumber", 2, "secondNumber", "=fromAi('secondNumber', 'NUMBER')"));

        agentFacade.updateAgentElement(toolId, editedParameters, null);

        assertThat(draftDefinition(agent))
            .contains("\"firstNumber\":2", "\"secondNumber\":\"=fromAi('secondNumber', 'NUMBER')\"");
    }

    @Test
    void testAnExpressionForAnInputFilledByTheModelIsKept() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "parameters",
                Map.of("firstNumber", 2, "secondNumber", "=fromAi('factor', 'NUMBER')"), "modelFilledInputs",
                List.of("secondNumber")),
            null);

        AiAgentElement storedTool = agentFacade.getAgentElement(tool.getId());

        Map<String, ?> storedParameters = storedTool.getParameters();

        assertThat(storedParameters.get("parameters")).isEqualTo(
            Map.of("firstNumber", 2, "secondNumber", "=fromAi('factor', 'NUMBER')"));
    }

    @Test
    void testAddToolWithAnUndecidedRequiredInputThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "parameters", Map.of("firstNumber", 2)),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' needs a value or a decision for these " +
                            "required inputs: secondNumber (SecondNumber). Put the value the user gave in " +
                            "parameters.parameters; list an input in parameters.modelFilledInputs when the agent's " +
                            "model should choose it on every call, such as the message text; ask the user for any " +
                            "other value, such as where the tool posts or whom it emails, instead of guessing it.")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.TOOL_INPUT_NOT_DECIDED.getErrorKey()));
        assertThat(agentElementRepository.findAllByAgentIdOrderByPositionAsc(agent.getId()))
            .extracting(AiAgentElement::getKind)
            .doesNotContain(AiAgentElement.KIND_TOOL);
    }

    @Test
    void testCallerIsRefusedOutsideTheInputsOfATool() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "parameters",
                Map.of("firstNumber", "${__caller.id}", "secondNumber", 2)),
            null);

        assertThat(draftDefinition(agent)).contains("${__caller.id}", "callerRequired");

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication", "parameters",
                    Map.of("firstNumber", "1${__caller.id}", "secondNumber", 2)),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.CALLER_NOT_ALLOWED.getErrorKey()));
    }

    @Test
    void testAddToolWithInputsNextToTheComponentNameNamesThem() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "firstNumber", 2, "modelFilledInputs", List.of("secondNumber")),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' got unknown parameters next to " +
                            "componentName: firstNumber. Put the tool's own inputs inside parameters.parameters. " +
                            "The parameters of a TOOL element are: componentName, componentVersion, actionName, " +
                            "parameters, modelFilledInputs, requiresApproval")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_TOOL_INPUT.getErrorKey()));
    }

    @Test
    void testToolInputsOutsideTheRequiredOnesAreStoredAsTheyRun() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "weather", "componentVersion", 1, "actionName", "getForecast", "parameters",
                Map.of("city", "Zagreb")),
            null);

        AiAgentElement storedTool = agentFacade.getAgentElement(tool.getId());

        Map<String, ?> storedParameters = storedTool.getParameters();

        assertThat(storedParameters.get("parameters")).isEqualTo(
            Map.of(
                "city", "Zagreb", "unit", "C", "hour",
                "=fromAi('hour', 'STRING', {'description': 'Hour', 'required': false})"));
        assertThat(draftDefinition(agent)).contains("\"unit\":\"C\"", "=fromAi('hour', 'STRING'");
    }

    @Test
    void testAToolProviderTakesNoInputsFromTheModel() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "a2a", "componentVersion", 1, "actionName", "agentTool", "modelFilledInputs",
                    List.of("agentUrl")),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'agentTool' tool of component 'a2a' has no input the model can fill named agentUrl. The " +
                            "model can fill none of its inputs.");
        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of("componentName", "a2a", "componentVersion", 1, "actionName", "agentTool"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageEndingWith("The agent's model cannot choose agentUrl; only a fixed value works.");

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "a2a", "componentVersion", 1, "actionName", "agentTool", "parameters",
                Map.of("agentUrl", "https://example.com/agent")),
            null);

        assertThat(draftDefinition(agent)).contains("\"agentUrl\":\"https://example.com/agent\"");
    }

    @Test
    void testAddToolOfAnUnknownComponentVersionThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of("componentName", "mathHelper", "componentVersion", 2, "actionName", "multiplication"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("There is no component 'mathHelper' version 2.");
    }

    @Test
    void testUpdateToolToAComponentWithoutAConnectionRemovesItsConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = addSlackTool(agent, 77L);

        long toolId = tool.getId();

        agentFacade.updateAgentElement(toolId, MULTIPLICATION_TOOL, null);

        assertThat(agentElementRepository.findById(toolId))
            .hasValueSatisfying(element -> assertThat(element.getConnectionId()).isNull());
        assertThat(draftDefinition(agent)).contains("mathHelper/v1/multiplication");
    }

    @Test
    void testAddToolListingAnInputTheToolDoesNotHaveThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "modelFilledInputs", List.of("firstNumber", "secondNumber", "thirdNumber")),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' has no input the model can fill named " +
                            "thirdNumber. The inputs the model can fill are: firstNumber, secondNumber")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_TOOL_INPUT.getErrorKey()));
    }

    @Test
    void testAddToolWithAFixedValueForAnInputTheToolDoesNotHaveThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "parameters", Map.of("firstNumber", 2, "secondNumber", 3, "precision", 2)),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' has no input named precision. Its " +
                            "inputs are: firstNumber, secondNumber")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_TOOL_INPUT.getErrorKey()));
    }

    @Test
    void testToolKeepsTheNameAndDescriptionGivenInTheEditor() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        Map<String, Object> inputs = Map.of(
            "firstNumber", 2, "secondNumber", 3, "toolName", "double_it", "toolDescription", "Doubles a number.");

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                "parameters", inputs),
            null);

        Map<String, ?> toolParameters = tool.getParameters();

        assertThat(toolParameters.get("parameters")).isEqualTo(inputs);
    }

    @Test
    void testAToolProviderTakesNoToolName() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "a2a", "componentVersion", 1, "actionName", "agentTool",
                    "parameters", Map.of("agentUrl", "https://agent.example.com", "toolName", "helper")),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_TOOL_INPUT.getErrorKey()));
    }

    @Test
    void testAddToolWithAnInputBothFixedAndFilledByTheModelThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "parameters", Map.of("firstNumber", 2), "modelFilledInputs",
                    List.of("firstNumber", "secondNumber")),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' has both a fixed value and a model " +
                            "decision for firstNumber. Keep only one: the fixed value in parameters.parameters " +
                            "when it must stay the same on every call, or the name in " +
                            "parameters.modelFilledInputs when the agent's model should choose it on every call.")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.TOOL_INPUT_DECIDED_TWICE.getErrorKey()));
    }

    @Test
    void testUpdateToolWithoutDecidingItsInputsThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, MULTIPLICATION_TOOL, null);

        long toolId = tool.getId();

        assertThatThrownBy(
            () -> agentFacade.updateAgentElement(
                toolId,
                Map.of(
                    "componentName", "mathHelper", "componentVersion", 1, "actionName", "multiplication",
                    "requiresApproval", true),
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageStartingWith(
                        "The 'multiplication' tool of component 'mathHelper' needs a value or a decision for these " +
                            "required inputs: firstNumber (FirstNumber); secondNumber (SecondNumber).");
    }

    @Test
    void testToolOfAComponentWithoutAConnectionAsksForNoConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            MULTIPLICATION_TOOL, null);
        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of("componentName", "slack", "componentVersion", 1, "actionName", "sendMessage"), null);

        String definition = draftDefinition(agent);

        assertThat(definition).doesNotContain("\"mathHelper_1\":{\"componentName\"");
        assertThat(definition).contains("\"slack_1\":{\"componentName\":\"slack\"");
    }

    @Test
    void testAddModelThatTheProviderDoesNotListThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_MODEL, null,
                Map.of("provider", "anthropic", "model", "claude-sonnet-5.5"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The model provider 'anthropic' has no model 'claude-sonnet-5.5'. Its models are: " +
                            "claude-sonnet-4-5, claude-sonnet-5-5")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_MODEL.getErrorKey()));
    }

    @Test
    void testAddModelAcceptsAnyModelOfAProviderThatTakesCustomModelNames() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement element = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null,
            Map.of("provider", "liteLlm", "model", "my-proxy-alias"), null);

        assertThat(element.getId()).isNotNull();
    }

    @Test
    void testAddModelAcceptsAnyModelOfAProviderWithoutAModelList() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement element = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null,
            Map.of("provider", "groq", "model", "llama-4-maverick"), null);

        assertThat(element.getId()).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "antropic", "slack"
    })
    void testAddModelOfAnUnknownProviderThrows(String provider) {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_MODEL, null,
                Map.of("provider", provider, "model", "claude-sonnet-5-5"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("Unknown model provider '%s'".formatted(provider));
    }

    @ParameterizedTest
    @CsvSource({
        "anthropic, ''", "'', claude-sonnet-5-5", "anthropic,", ", claude-sonnet-5-5"
    })
    void testAddModelWithoutAProviderOrModelThrows(String provider, String model) {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        Map<String, Object> parameters = new HashMap<>();

        parameters.put("provider", provider);
        parameters.put("model", model);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_MODEL, null, parameters, null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage("A MODEL element requires the provider and model parameters");
    }

    @Test
    void testUpdateModelChecksOnlyAChangedModel() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement retiredModelElement = new AiAgentElement(agent.getId(), AiAgentElement.KIND_MODEL);

        retiredModelElement.setParameters(Map.of("provider", "anthropic", "model", "claude-retired"));

        retiredModelElement.setNodeName("anthropic_1");

        AiAgentElement element = agentElementRepository.save(retiredModelElement);

        agentFacade.updateAgentElement(
            element.getId(),
            Map.of("provider", "anthropic", "model", "claude-retired", "parameters", Map.of("maxTokens", 100)), null);

        assertThatThrownBy(
            () -> agentFacade.updateAgentElement(
                element.getId(), Map.of("provider", "anthropic", "model", "claude-sonnet-5.5"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("has no model 'claude-sonnet-5.5'");
    }

    @Test
    void testAddToolThatTheComponentDoesNotHaveThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of("componentName", "mathHelper", "componentVersion", 1, "actionName", "division"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("Component 'mathHelper' has no tool 'division'. Its tools are: multiplication")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.UNKNOWN_TOOL.getErrorKey()));
    }

    @Test
    void testAddToolOfAComponentWithoutToolsThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of("componentName", "schedule", "componentVersion", 1, "actionName", "cron"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("Component 'schedule' has no tool 'cron'. It has no tools.");
    }

    @Test
    void testAddToolOfAnUnknownComponentThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                Map.of("componentName", "nope", "componentVersion", 1, "actionName", "chat"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage("There is no component 'nope' version 1.");
    }

    @Test
    void testAddToolWithAConnectionItsComponentDoesNotNeedThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_TOOL, null,
                MULTIPLICATION_TOOL, 42L))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The 'multiplication' tool of component 'mathHelper' needs no connection; leave connectionId " +
                            "out.")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.TOOL_CONNECTION_NOT_NEEDED.getErrorKey()));
    }

    @Test
    void testUpdateConnectionOfAToolWhoseComponentDoesNotNeedOneThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            MULTIPLICATION_TOOL, null);

        long toolId = tool.getId();

        assertThatThrownBy(() -> agentFacade.updateAgentElement(toolId, null, 42L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageStartingWith("The 'multiplication' tool of component 'mathHelper' needs no connection");
    }

    @Test
    void testAddToolWithAConnectionOfAnotherComponentThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(() -> addSlackTool(agent, 42L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Connection 42 is a 'openAi' connection, but this TOOL element needs a 'slack' connection. Use a " +
                    "connection to 'slack'; find one with listConnections (listConnectionsForComponent in the " +
                    "Copilot) or create it first.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH.getErrorKey()));
        assertThat(agentElementRepository.findAllByAgentIdOrderByPositionAsc(agent.getId()))
            .extracting(AiAgentElement::getKind)
            .doesNotContain(AiAgentElement.KIND_TOOL);
    }

    @Test
    void testAddModelWithAConnectionOfAnotherComponentThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 77L))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageStartingWith(
                        "Connection 77 is a 'slack' connection, but this MODEL element needs a 'openAi' connection.");
    }

    @Test
    void testUpdateToolToAConnectionOfAnotherComponentThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = addSlackTool(agent, 77L);

        long toolId = tool.getId();

        assertThatThrownBy(() -> agentFacade.updateAgentElement(toolId, null, 88L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageStartingWith(
                "Connection 88 is a 'gmail' connection, but this TOOL element needs a 'slack' connection.");
        assertThat(agentElementRepository.findById(toolId))
            .hasValueSatisfying(element -> assertThat(element.getConnectionId()).isEqualTo(77L));
    }

    @Test
    void testUpdateToolToAnotherComponentThatItsConnectionDoesNotFitThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = addSlackTool(agent, 77L);

        long toolId = tool.getId();

        Map<String, Object> gmailTool = Map.of(
            "componentName", "gmail", "componentVersion", 1, "actionName", "sendEmail");

        assertThatThrownBy(() -> agentFacade.updateAgentElement(toolId, gmailTool, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageStartingWith(
                "Connection 77 is a 'slack' connection, but this TOOL element needs a 'gmail' connection.");

        agentFacade.updateAgentElement(toolId, gmailTool, 88L);

        assertThat(agentElementRepository.findById(toolId))
            .hasValueSatisfying(element -> assertThat(element.getConnectionId()).isEqualTo(88L));
    }

    @Test
    void testUpdateToolToOneTheComponentDoesNotHaveThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement tool = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            MULTIPLICATION_TOOL, null);

        long toolId = tool.getId();

        assertThatThrownBy(
            () -> agentFacade.updateAgentElement(
                toolId, Map.of("componentName", "mathHelper", "componentVersion", 1, "actionName", "division"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageStartingWith("Component 'mathHelper' has no tool 'division'.");
    }

    @Test
    void testAddModelElementWithConnectionIdSyncsWorkflowTestConfigurationConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        String workflowId = draftWorkflowId(agent);

        WorkflowTestConfiguration workflowTestConfiguration = workflowTestConfigurationService
            .fetchWorkflowTestConfiguration(workflowId, Environment.DEVELOPMENT.ordinal())
            .orElseThrow();

        assertThat(workflowTestConfiguration.getConnections())
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "openAi_1", 42L));
    }

    @Test
    void testApprovalDeliveryReusesTheAgentChannelConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, Map.of(), 77L);

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendChannelMessage", "parameters",
                Map.of()),
            null);

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, Map.of(), null);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "slack_1_approvalTool", 77L));
    }

    @Test
    void testApprovalDeliveryKeepsTheModelConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);
        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, Map.of(), 77L);
        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, Map.of(), null);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(
                org.assertj.core.groups.Tuple.tuple("aiAgent_1", "openAi_1", 42L),
                org.assertj.core.groups.Tuple.tuple("aiAgent_1", "slack_1_approvalTool", 77L));
    }

    @Test
    void testClearedModelConnectionIsRemovedFromTheTestConnections() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement modelElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        assertThat(draftTestConnections(agent)).extracting(WorkflowTestConfigurationConnection::getConnectionId)
            .contains(42L);

        agentFacade.deleteAgentElement(modelElement.getId());
        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        assertThat(draftTestConnections(agent)).extracting(WorkflowTestConfigurationConnection::getConnectionId)
            .doesNotContain(42L);
    }

    @Test
    void testChannelReplyTaskGetsTheChannelConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 77L);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(
                org.assertj.core.groups.Tuple.tuple("telegram_1", "telegram", 77L),
                org.assertj.core.groups.Tuple.tuple("reply_telegram_1", "telegram", 77L));
    }

    @Test
    void testDeletingAChannelKeepsTheNodeNamesOfTheOthers() {
        AiAgent agent = createAgent();

        AiAgentChannel firstChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 42L);
        AiAgentChannel secondChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 77L);

        agentFacade.deleteAgentChannel(firstChannel.getId());

        AiAgentChannel thirdChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 99L);

        assertThat(secondChannel.getNodeName()).isEqualTo("telegram_2");
        assertThat(thirdChannel.getNodeName()).isEqualTo("telegram_3");

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getConnectionId)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("telegram_2", 77L),
                org.assertj.core.groups.Tuple.tuple("reply_telegram_2", 77L),
                org.assertj.core.groups.Tuple.tuple("telegram_3", 99L),
                org.assertj.core.groups.Tuple.tuple("reply_telegram_3", 99L));
    }

    @Test
    void testDeletingAToolKeepsTheNodeNamesOfTheOthers() {
        AiAgent agent = createAgent();

        AiAgentElement firstTool = addSlackTool(agent, 55L);

        addSlackTool(agent, 77L);

        agentFacade.deleteAgentElement(firstTool.getId());

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("slack_2", 77L));
    }

    @Test
    void testReplacingAToolsComponentRenamesItsNode() {
        AiAgent agent = createAgent();

        AiAgentElement tool = addSlackTool(agent, null);

        agentFacade.updateAgentElement(
            tool.getId(), Map.of("componentName", "gmail", "componentVersion", 1, "actionName", "sendEmail"), null);

        assertThat(agentElementRepository.findById(tool.getId())).get()
            .extracting(AiAgentElement::getNodeName)
            .isEqualTo("gmail_1");
    }

    @Test
    void testExportAndImportKeepTheNodeNames() {
        AiAgent agent = createAgent();

        AiAgentChannel firstChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), null);

        agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), null);
        agentFacade.deleteAgentChannel(firstChannel.getId());

        AiAgentElement firstTool = addSlackTool(agent, null);

        addSlackTool(agent, null);

        agentFacade.deleteAgentElement(firstTool.getId());

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, agentFacade.exportAgent(agent.getId()), null);

        assertThat(importedDTO.channels()).extracting(AiAgentChannel::getNodeName)
            .containsExactly("chat_1", "workflowCall_1", "telegram_2");
        assertThat(importedDTO.elements()).extracting(AiAgentElement::getNodeName)
            .containsExactly(null, "slack_2");
    }

    @Test
    void testUpdateAgentFromExportMatchesSameTypeChannelsByNodeName() {
        AiAgent agent = createAgent();

        AiAgentChannel firstChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 42L);
        AiAgentChannel secondChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 77L);

        String json = JsonUtils.write(
            Map.of(
                "title", "Support Bot",
                "channels", List.of(Map.of("channelType", "telegram", "nodeName", "telegram_2"))));

        agentFacade.updateAgentFromExport(agent.getId(), json);

        assertThat(agentChannelRepository.findById(firstChannel.getId())).isEmpty();
        assertThat(agentChannelRepository.findById(secondChannel.getId())).get()
            .extracting(AiAgentChannel::getNodeName, AiAgentChannel::getConnectionId)
            .containsExactly("telegram_2", 77L);
    }

    @Test
    void testRestoreKeepsTheNodeNamesOfThePublishedVersion() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");
        AiAgent agent = agentDTO.agent();

        AiAgentChannel firstChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 42L);

        agentFacade.addAgentChannel(agent.getId(), "telegram", Map.of(), 77L);
        agentFacade.deleteAgentChannel(firstChannel.getId());

        AiAgentElement firstTool = addSlackTool(agent, 55L);
        AiAgentElement secondTool = addSlackTool(agent, 77L);

        agentFacade.deleteAgentElement(firstTool.getId());

        String publishedDefinition = draftDefinition(agent);

        publishProject(agent, "v1");

        agentFacade.deleteAgentElement(secondTool.getId());

        addSlackTool(agent, 56L);

        agentFacade.restoreProjectAgents(agentDTO.projectId(), 1);

        assertThat(draftDefinition(agent)).isEqualTo(publishedDefinition);
        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("slack_2", 77L))
            .doesNotContain(org.assertj.core.groups.Tuple.tuple("slack_1", 56L));
    }

    @Test
    void testAddAgentElementRejectsAnUnknownKind() {
        AiAgent agent = agentFacade.createAgent("Support Bot", null, workspaceId, null)
            .agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), "APPROVAL_CHANNEL", null, Map.of(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("APPROVAL_CHANNEL");

        assertThat(agentElementRepository.findAll())
            .noneMatch(element -> "APPROVAL_CHANNEL".equals(element.getKind()));
    }

    @Test
    void testConnectionsOutsideTheAgentWorkspaceAreRejected() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(() -> agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 1234L))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Connection 1234");

        assertThatThrownBy(() -> agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, Map.of(), 1234L))
            .isInstanceOf(ConfigurationException.class);

        assertThatThrownBy(() -> agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 1234))))
                .isInstanceOf(ConfigurationException.class);

        assertThat(agentElementRepository.findAll())
            .noneMatch(element -> AiAgentElement.KIND_MODEL.equals(element.getKind()));
    }

    @Test
    void testReferencesOutsideTheAgentWorkspaceAreRejected() {
        AiAgent agent = agentFacade.createAgent("Support Bot", null, workspaceId, null)
            .agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_KNOWLEDGE_BASE, 999L, Map.of(), null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("Knowledge base 999")
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(AiAgentErrorType.REFERENCE_NOT_IN_WORKSPACE.getErrorKey()));

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_KNOWLEDGE_BASE, 300L, Map.of(), null);

        Workspace otherWorkspace = workspaceRepository.save(new Workspace("other-workspace"));

        AiAgent otherWorkspaceAgent = agentFacade.createAgent("Other Bot", null, otherWorkspace.getId(), null)
            .agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_SUB_AGENT, otherWorkspaceAgent.getId(), Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.REFERENCE_NOT_IN_WORKSPACE.getErrorKey()));

        assertThat(agentFacade.getAgent(agent.getId())
            .elements()).extracting(AiAgentElement::getReferenceId)
                .contains(300L)
                .doesNotContain(999L, otherWorkspaceAgent.getId());
    }

    @Test
    void testAddSecondModelElementThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(
                agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.ELEMENT_KIND_ALREADY_PRESENT.getErrorKey()));
    }

    @Test
    void testDeleteChatChannelThrowsChannelNotDeletable() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);

        AiAgentChannel chatChannel = agentDTO.channels()
            .stream()
            .filter(channel -> "chat".equals(channel.getChannelType()))
            .findFirst()
            .orElseThrow();

        assertThatThrownBy(() -> agentFacade.deleteAgentChannel(chatChannel.getId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_NOT_DELETABLE.getErrorKey()));
    }

    @Test
    void testDeleteAgentWithSubAgentReferenceThrows() {
        AiAgentDTO parentAgentDTO = agentFacade.createAgent("Parent Bot", null, workspaceId, null);
        AiAgentDTO subAgentDTO = agentFacade.createAgent("Sub Bot", null, workspaceId, null);

        AiAgent parentAgent = parentAgentDTO.agent();
        AiAgent subAgent = subAgentDTO.agent();

        agentFacade.addAgentElement(
            parentAgent.getId(), AiAgentElement.KIND_SUB_AGENT, subAgent.getId(), null, null);

        assertThatThrownBy(() -> agentFacade.deleteAgent(subAgent.getId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.AGENT_REFERENCED_AS_SUB_AGENT.getErrorKey()));
    }

    @Test
    void testAddAgentElementRejectsAnUnknownKindListingTheKnownKinds() {
        AiAgent agent = createAgent();

        assertThatThrownBy(() -> agentFacade.addAgentElement(agent.getId(), "APPROVAL_CHANNEL", null, null, null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("APPROVAL_CHANNEL")
            .hasMessageContaining(AiAgentElement.KIND_APPROVAL_GATE);
    }

    @Test
    void testGetAgentElementReturnsTheElement() {
        AiAgent agent = createAgent();

        AiAgentElement modelElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        AiAgentElement element = agentFacade.getAgentElement(modelElement.getId());

        assertThat(element.getAgentId()).isEqualTo(agent.getId());
        assertThat(element.getKind()).isEqualTo(AiAgentElement.KIND_MODEL);
    }

    @Test
    void testDeleteAgentEnabledInDeploymentThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        deploy(agentService.getProjectId(agent), draftWorkflowId(agent), true, true);

        assertThatThrownBy(() -> agentFacade.deleteAgent(agent.getId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.AGENT_HAS_DEPLOYMENTS.getErrorKey()));
    }

    @Test
    void testDeleteAgentWhoseProjectIsDeployedWithoutItSucceeds() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        long projectId = agentService.getProjectId(agent);

        Project project = projectService.getProject(projectId);

        Workflow userWorkflow = workflowService.create(
            "{\"label\":\"Deployed\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), userWorkflow.getId());

        long projectDeploymentId = deploy(projectId, userWorkflow.getId(), true, true);

        String agentWorkflowId = draftWorkflowId(agent);

        ProjectDeploymentWorkflow disabledAgentDeploymentWorkflow = new ProjectDeploymentWorkflow();

        disabledAgentDeploymentWorkflow.setProjectDeploymentId(projectDeploymentId);
        disabledAgentDeploymentWorkflow.setWorkflowId(agentWorkflowId);
        disabledAgentDeploymentWorkflow.setEnabled(false);

        projectDeploymentWorkflowRepository.save(disabledAgentDeploymentWorkflow);

        assertThat(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
            agentWorkflowId, Environment.DEVELOPMENT.ordinal())).isPresent();

        agentFacade.deleteAgent(agent.getId());

        assertThat(agentRepository.findById(agent.getId())).isEmpty();
        assertThat(projectService.getProject(projectId)).isNotNull();
        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId)).containsExactly(userWorkflow.getId());
        assertThat(projectDeploymentWorkflowRepository.findAllByWorkflowId(agentWorkflowId)).isEmpty();
        assertThat(workflowTestConfigurationService.fetchWorkflowTestConfiguration(
            agentWorkflowId, Environment.DEVELOPMENT.ordinal())).isEmpty();
    }

    @Test
    void testDeleteAgentKeepsProjectAndSiblingWorkflow() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Doomed", null, workspaceId, null);

        long projectId = agentDTO.projectId();

        Project project = projectService.getProject(projectId);

        Workflow userWorkflow = workflowService.create(
            "{\"label\":\"Survivor\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), userWorkflow.getId());

        agentFacade.deleteAgent(agentDTO.agent()
            .getId());

        assertThat(projectService.getProject(projectId)).isNotNull();
        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId)).containsExactly(userWorkflow.getId());
    }

    @Test
    void testDeleteAgentKeepsSiblingAgent() {
        AiAgentDTO doomedAgentDTO = agentFacade.createAgent("Doomed", null, workspaceId, null);

        long projectId = doomedAgentDTO.projectId();

        AiAgentDTO siblingAgentDTO = agentFacade.createAgent("Sibling", null, workspaceId, projectId);

        String siblingWorkflowId = draftWorkflowId(siblingAgentDTO.agent());

        agentFacade.deleteAgent(doomedAgentDTO.agent()
            .getId());

        assertThat(agentRepository.findById(siblingAgentDTO.agent()
            .getId())).isPresent();
        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId)).containsExactly(siblingWorkflowId);
        assertThat(draftDefinition(siblingAgentDTO.agent())).contains("\"name\":\"chat_1\"");
    }

    @Test
    void testPrepareProjectPublishRejectsProjectWithAgentMissingModel() {
        AiAgentDTO agentDTO = agentFacade.createAgent("No Model", null, workspaceId, null);

        assertThatThrownBy(() -> agentFacade.prepareProjectPublish(agentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Agent 'No Model' has no model selected.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.MODEL_MISSING.getErrorKey()));
    }

    @Test
    void testProjectPublishPreListenerPreparesAProjectWithAgents() {
        AiAgentDTO agentDTO = agentFacade.createAgent("No Model", null, workspaceId, null);

        assertThatThrownBy(() -> aiAgentProjectPublishPreListener.onBeforePublishProject(agentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.MODEL_MISSING.getErrorKey()));
    }

    @Test
    void testProjectPublishPreListenerSkipsAProjectWithoutAgents() {
        AiAgentDTO agentDTO = agentFacade.createAgent("No Model", null, workspaceId, null);

        agentFacade.deleteAgent(agentDTO.agent()
            .getId());

        assertThatCode(() -> aiAgentProjectPublishPreListener.onBeforePublishProject(agentDTO.projectId()))
            .doesNotThrowAnyException();
    }

    @Test
    void testPublishAgentRejectsWhenAnySiblingAgentIsInvalid() {
        AiAgentDTO publishableAgentDTO = createPublishableAgent("Ready");

        long projectId = publishableAgentDTO.projectId();

        agentFacade.createAgent("Not Ready", null, workspaceId, projectId);

        assertThatThrownBy(() -> publishProject(publishableAgentDTO.agent(), "v1"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Agent 'Not Ready'")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.MODEL_MISSING.getErrorKey()));
    }

    @Test
    void testProjectPublishRegeneratesAgentWorkflowThroughListener() {
        AiAgentDTO agentDTO = createPublishableAgent("Listener Bot");

        long projectId = agentDTO.projectId();

        AiAgent agent = agentRepository.findById(agentDTO.agent()
            .getId())
            .orElseThrow();

        agent.setInstructions("fresh instructions");

        agentRepository.save(agent);

        String workflowId = draftWorkflowId(agent);

        assertThat(draftDefinition(agent)).doesNotContain("fresh instructions");

        projectService.publishProject(projectId, "v1", false);

        Workflow publishedWorkflow = workflowService.getWorkflow(workflowId);

        assertThat(publishedWorkflow.getDefinition()).contains("fresh instructions");
    }

    @Test
    void testProjectPublishRejectsProjectWithAgentMissingModelThroughListener() {
        AiAgentDTO agentDTO = agentFacade.createAgent("No Model", null, workspaceId, null);

        long projectId = agentDTO.projectId();

        assertThatThrownBy(() -> projectService.publishProject(projectId, "v1", false))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.MODEL_MISSING.getErrorKey()));

        Project project = projectService.getProject(projectId);

        assertThat(project.getLastPublishedProjectVersion()).isNull();
    }

    @Test
    void testDeleteProjectAgentsRemovesEveryAgentOfTheProject() {
        AiAgentDTO firstAgentDTO = agentFacade.createAgent("First", null, workspaceId, null);

        long projectId = firstAgentDTO.projectId();

        AiAgentDTO secondAgentDTO = agentFacade.createAgent("Second", null, workspaceId, projectId);
        AiAgentDTO otherProjectAgentDTO = agentFacade.createAgent("Elsewhere", null, workspaceId, null);

        agentFacade.addAgentElement(
            firstAgentDTO.agent()
                .getId(),
            AiAgentElement.KIND_SUB_AGENT, secondAgentDTO.agent()
                .getId(),
            null, null);

        agentFacade.deleteProjectAgents(projectId);

        assertThat(agentRepository.findById(firstAgentDTO.agent()
            .getId())).isEmpty();
        assertThat(agentRepository.findById(secondAgentDTO.agent()
            .getId())).isEmpty();
        assertThat(agentRepository.findById(otherProjectAgentDTO.agent()
            .getId())).isPresent();
    }

    @Test
    void testProjectDeleteListenerRemovesTheProjectAgents() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Listener Bot", null, workspaceId, null);

        long projectId = agentDTO.projectId();

        assertThat(projectDeleteEventListeners).hasSize(1);

        for (ProjectDeleteEventListener projectDeleteEventListener : projectDeleteEventListeners) {
            projectDeleteEventListener.onBeforeDeleteProject(projectId);
        }

        assertThat(agentRepository.findById(agentDTO.agent()
            .getId())).isEmpty();
    }

    @Test
    void testDeleteProjectAgentsRefusesWhileReferencedFromAnotherProject() {
        AiAgentDTO subAgentDTO = createPublishableAgent("Sub");
        AiAgentDTO parentAgentDTO = agentFacade.createAgent("Parent", null, workspaceId, null);

        publishProject(subAgentDTO.agent(), "v1");

        agentFacade.addAgentElement(
            parentAgentDTO.agent()
                .getId(),
            AiAgentElement.KIND_SUB_AGENT, subAgentDTO.agent()
                .getId(),
            Map.of(), null);

        assertThatThrownBy(() -> agentFacade.deleteProjectAgents(subAgentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.AGENT_REFERENCED_AS_SUB_AGENT.getErrorKey()));
    }

    @Test
    void testAddSubAgentCycleThrows() {
        AiAgentDTO agentADTO = agentFacade.createAgent("Agent A", null, workspaceId, null);
        AiAgentDTO agentBDTO = agentFacade.createAgent("Agent B", null, workspaceId, null);

        AiAgent agentA = agentADTO.agent();
        AiAgent agentB = agentBDTO.agent();

        agentFacade.addAgentElement(agentA.getId(), AiAgentElement.KIND_SUB_AGENT, agentB.getId(), null, null);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agentB.getId(), AiAgentElement.KIND_SUB_AGENT, agentA.getId(), null,
                null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.SUB_AGENT_CYCLE.getErrorKey()));
    }

    @Test
    void testAddSubAgentSelfReferenceThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Agent A", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_SUB_AGENT, agent.getId(), null, null))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(AiAgentErrorType.SUB_AGENT_CYCLE.getErrorKey()));
    }

    @Test
    void testCreateAgentSlugUniquenessSuffixing() {
        AiAgentDTO first = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgentDTO second = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgentDTO third = agentFacade.createAgent("Support Bot", null, workspaceId, null);

        assertThat(first.agent()
            .getName()).isEqualTo("support-bot");
        assertThat(second.agent()
            .getName()).isEqualTo("support-bot-2");
        assertThat(third.agent()
            .getName()).isEqualTo("support-bot-3");
    }

    @Test
    void testCreateAgentWithoutAsciiLettersOrDigitsFallsBackToADefaultName() {
        AiAgentDTO firstAgentDTO = agentFacade.createAgent("\u0410\u0433\u0435\u043d\u0442", null, workspaceId, null);
        AiAgentDTO secondAgentDTO = agentFacade.createAgent("!!!", null, workspaceId, null);

        assertThat(firstAgentDTO.agent()
            .getName()).isEqualTo("agent");
        assertThat(secondAgentDTO.agent()
            .getName()).isEqualTo("agent-2");
    }

    @Test
    void testAddUnknownChannelTypeThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(() -> agentFacade.addAgentChannel(agent.getId(), "not-a-channel", null, null))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.UNKNOWN_CHANNEL_TYPE.getErrorKey()));
    }

    @Test
    void testAddDuplicateChatChannelThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(() -> agentFacade.addAgentChannel(agent.getId(), "chat", null, null))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_ALREADY_PRESENT.getErrorKey()));
    }

    @Test
    void testAddSecondApprovalGateElementThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_GATE, null, null, null);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_GATE, null, null, null))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(AiAgentErrorType.ELEMENT_KIND_ALREADY_PRESENT.getErrorKey()));
    }

    @Test
    void testPublishAgentWithLeftoverRequiresApprovalFlagAndNoGatePublishesUngated() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage", "requiresApproval",
                true),
            null);

        assertThatCode(() -> publishProject(agent, "First release")).doesNotThrowAnyException();
    }

    @Test
    void testExportAgentCarriesConfigurationButNoConnections() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", "Answers questions", workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgent(agent.getId(), "Support Bot", "Answers questions", "Be concise.");
        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, Map.of(), 77L);
        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        String exported = agentFacade.exportAgent(agent.getId());

        assertThat(exported).contains("Support Bot")
            .contains("Be concise.")
            .contains(SLACK_CHANNEL_TYPE)
            .contains("gpt-4")
            .doesNotContain("77")
            .doesNotContain("42");
    }

    @Test
    void testImportAgentRecreatesChannelsAndElements() {
        AiAgentDTO sourceDTO = agentFacade.createAgent("Support Bot", "Answers questions", workspaceId, null);
        AiAgent source = sourceDTO.agent();

        agentFacade.updateAgent(source.getId(), "Support Bot", "Answers questions", "Be concise.");
        agentFacade.addAgentChannel(source.getId(), SLACK_CHANNEL_TYPE, Map.of(), 77L);
        agentFacade.addAgentElement(
            source.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, agentFacade.exportAgent(source.getId()), null);

        AiAgent imported = importedDTO.agent();

        assertThat(imported.getId()).isNotEqualTo(source.getId());
        assertThat(imported.getInstructions()).isEqualTo("Be concise.");

        assertThat(importedDTO.channels()).extracting(AiAgentChannel::getChannelType)
            .containsExactlyInAnyOrder(
                AiAgentChannelType.CHAT, AiAgentChannelType.WORKFLOW_CALL, SLACK_CHANNEL_TYPE);

        assertThat(importedDTO.elements()).extracting(AiAgentElement::getKind)
            .containsExactlyInAnyOrder(AiAgentElement.KIND_CHAT_MEMORY, AiAgentElement.KIND_MODEL);

        assertThat(importedDTO.elements()).allSatisfy(element -> assertThat(element.getConnectionId()).isNull());
    }

    @Test
    void testImportAgentSkipsReferenceCarryingElements() {
        AiAgentDTO sourceDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent source = sourceDTO.agent();

        agentFacade.addAgentElement(source.getId(), AiAgentElement.KIND_SKILL, 12345L, Map.of(), null);

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, agentFacade.exportAgent(source.getId()), null);

        assertThat(importedDTO.elements()).extracting(AiAgentElement::getKind)
            .doesNotContain(AiAgentElement.KIND_SKILL);
    }

    @Test
    void testExportAgentOmitsWebSearchConnectionId() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 42)));

        Map<String, ?> exportedAgent = JsonUtils.readMap(agentFacade.exportAgent(agent.getId()));

        assertThat(exportedAgent.get("settings")).isEqualTo(Map.of("builtInTools", Map.of("webSearch", true)));
    }

    @Test
    void testImportAgentDropsWebSearchConnectionId() {
        String json = JsonUtils.write(
            Map.of(
                "title", "Imported Bot",
                "settings", Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 1234))));

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, json, null);

        AiAgent imported = importedDTO.agent();

        assertThat(AiAgentSettingsUtils.getWebSearchConnectionId(imported.getSettings())).isNull();
        assertThat(AiAgentSettingsUtils.isWebSearchEnabled(imported.getSettings())).isTrue();
    }

    @Test
    void testUpdateAgentFromExportKeepsTheAgentsWebSearchConnectionId() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 42)));

        String json = JsonUtils.write(
            Map.of(
                "title", "Support Bot",
                "settings", Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 1234))));

        AiAgentDTO updatedDTO = agentFacade.updateAgentFromExport(agent.getId(), json);

        AiAgent updated = updatedDTO.agent();

        assertThat(AiAgentSettingsUtils.getWebSearchConnectionId(updated.getSettings())).isEqualTo(42L);
    }

    @Test
    void testUpdateAgentFromExportMatchesToolsByComponentAndAction() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        Map<String, Object> slackTool = Map.of(
            "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage");
        Map<String, Object> gmailTool = Map.of(
            "componentName", "gmail", "componentVersion", 1, "actionName", "sendEmail");

        AiAgentElement slackElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, slackTool, 55L);
        AiAgentElement gmailElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null, gmailTool, 88L);

        String json = JsonUtils.write(
            Map.of(
                "title", "Support Bot",
                "elements", List.of(
                    Map.of("kind", AiAgentElement.KIND_TOOL, "parameters", gmailTool),
                    Map.of("kind", AiAgentElement.KIND_TOOL, "parameters", slackTool))));

        agentFacade.updateAgentFromExport(agent.getId(), json);

        assertThat(agentElementRepository.findById(slackElement.getId()))
            .hasValueSatisfying(element -> assertThat(element.getConnectionId()).isEqualTo(55L));
        assertThat(agentElementRepository.findById(gmailElement.getId()))
            .hasValueSatisfying(element -> assertThat(element.getConnectionId()).isEqualTo(88L));
    }

    @Test
    void testUpdateAgentFromExportClearsTheConnectionOfAToolReplacedByAnotherComponent() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement slackElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of("componentName", "slack", "componentVersion", 1, "actionName", "sendMessage"), 55L);

        String json = JsonUtils.write(
            Map.of(
                "title", "Support Bot",
                "elements", List.of(
                    Map.of(
                        "kind", AiAgentElement.KIND_TOOL,
                        "parameters", Map.of(
                            "componentName", "gmail", "componentVersion", 1, "actionName", "sendEmail")))));

        agentFacade.updateAgentFromExport(agent.getId(), json);

        assertThat(agentElementRepository.findById(slackElement.getId()))
            .hasValueSatisfying(element -> {
                assertThat(element.getConnectionId()).isNull();
                Map<String, ?> parameters = element.getParameters();

                assertThat(parameters.get("componentName")).isEqualTo("gmail");
            });
    }

    @Test
    void testImportAgentRegeneratesTheWorkflowAndKeepsPermanentRowParameters() {
        String json = JsonUtils.write(
            Map.of(
                "title", "Imported Bot",
                "instructions", "Answer in French.",
                "channels", List.of(
                    Map.of("channelType", AiAgentChannelType.CHAT, "parameters", Map.of("greeting", "Bonjour"))),
                "elements", List.of(
                    Map.of("kind", AiAgentElement.KIND_CHAT_MEMORY, "parameters", Map.of("maxMessages", 20)))));

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, json, null);

        AiAgent imported = importedDTO.agent();

        assertThat(draftDefinition(imported)).contains("Answer in French.");

        assertThat(importedDTO.channels())
            .filteredOn(channel -> AiAgentChannelType.CHAT.equals(channel.getChannelType()))
            .singleElement()
            .satisfies(channel -> {
                Map<String, ?> parameters = channel.getParameters();

                assertThat(parameters.get("greeting")).isEqualTo("Bonjour");
            });

        assertThat(importedDTO.elements())
            .filteredOn(element -> AiAgentElement.KIND_CHAT_MEMORY.equals(element.getKind()))
            .singleElement()
            .satisfies(element -> {
                Map<String, ?> parameters = element.getParameters();

                assertThat(parameters.get("maxMessages")).isEqualTo(20);
            });
    }

    @Test
    void testImportAgentWithAScheduleThatCannotRunThrowsAndLeavesNoAgent() {
        assertImportFails(
            exportedSchedule("0 0 9 ? * MON-FRI"), AiAgentErrorType.SCHEDULE_EXPRESSION_INVALID,
            "Agent 'Imported Bot' cannot be scheduled");
    }

    @Test
    void testImportAgentWithAnUnknownModelThrowsAndLeavesNoAgent() {
        assertImportFails(
            exportedModel("claude-sonnet-5.5"), AiAgentErrorType.UNKNOWN_MODEL,
            "The model provider 'anthropic' has no model 'claude-sonnet-5.5'");
    }

    @Test
    void testImportAgentWithAModelElementWithoutAModelThrowsAndLeavesNoAgent() {
        String json = JsonUtils.write(
            Map.of("title", "Imported Bot", "elements", List.of(Map.of("kind", AiAgentElement.KIND_MODEL))));

        assertImportFails(
            json, AiAgentErrorType.UNKNOWN_MODEL, "A MODEL element requires the provider and model parameters");
    }

    @Test
    void testUpdateAgentFromExportWithAScheduleThatCannotRunThrowsAndChangesNothing() {
        assertUpdateFromExportFails(exportedSchedule("0 0 9 ? * MON-FRI"),
            AiAgentErrorType.SCHEDULE_EXPRESSION_INVALID);
    }

    @Test
    void testUpdateAgentFromExportWithAnUnknownModelThrowsAndChangesNothing() {
        assertUpdateFromExportFails(exportedModel("claude-sonnet-5.5"), AiAgentErrorType.UNKNOWN_MODEL);
    }

    @Test
    void testUpdateAgentFromExportKeepsAModelTheProviderNoLongerLists() {
        AiAgent agent = createAgent();

        AiAgentElement retiredModelElement = new AiAgentElement(agent.getId(), AiAgentElement.KIND_MODEL);

        retiredModelElement.setParameters(Map.of("provider", "anthropic", "model", "claude-retired"));
        retiredModelElement.setPosition(0);

        agentElementRepository.save(retiredModelElement);

        AiAgentDTO updatedDTO = agentFacade.updateAgentFromExport(agent.getId(), exportedModel("claude-retired"));

        AiAgent updatedAgent = updatedDTO.agent();

        assertThat(updatedAgent.getTitle()).isEqualTo("Imported Bot");
    }

    private void assertImportFails(String json, AiAgentErrorType errorType, String message) {
        assertThatThrownBy(() -> agentFacade.importAgent(workspaceId, json, null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(message)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));

        assertThat(agentRepository.count()).isZero();
    }

    private void assertUpdateFromExportFails(String json, AiAgentErrorType errorType) {
        AiAgent agent = createAgent();

        assertThatThrownBy(() -> agentFacade.updateAgentFromExport(agent.getId(), json))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));

        assertThat(agentRepository.findById(agent.getId())).get()
            .extracting(AiAgent::getTitle)
            .isEqualTo("Support Bot");
    }

    private static String exportedModel(String model) {
        return JsonUtils.write(
            Map.of(
                "title", "Imported Bot",
                "elements", List.of(
                    Map.of(
                        "kind", AiAgentElement.KIND_MODEL,
                        "parameters", Map.of("provider", "anthropic", "model", model)))));
    }

    private static String exportedSchedule(String expression) {
        return JsonUtils.write(
            Map.of(
                "title", "Imported Bot",
                "channels", List.of(
                    Map.of(
                        "channelType", AiAgentChannelType.SCHEDULE,
                        "parameters", Map.of("expression", expression, "timezone", "UTC")))));
    }

    @Test
    void testImportAgentWithInvalidJsonThrows() {
        assertThatThrownBy(() -> agentFacade.importAgent(workspaceId, "not json", null))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.INVALID_AGENT_IMPORT.getErrorKey()));
    }

    @Test
    void testGetAgentVersionsReturnsNewestFirst() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        publishProject(agent, "First release");

        assertThat(agentFacade.getAgentVersions(agent.getId())).extracting(AiAgentVersionDTO::version)
            .containsExactly(2, 1);

        assertThat(agentFacade.getAgentVersions(agent.getId()))
            .first()
            .satisfies(agentVersion -> assertThat(agentVersion.status()).isEqualTo("DRAFT"));
    }

    @Test
    void testPublishAgentWithGatedToolPublishesApprovalGateDeliveringOverChat() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_GATE, null, null, null);

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of(
                "componentName", "slack", "componentVersion", 1, "actionName", "sendMessage", "requiresApproval",
                true),
            null);

        int newVersion = publishProject(agent, "First release");

        assertThat(newVersion).isEqualTo(2);

        Project project = projectService.getProject(agentService.getProjectId(agent));
        ProjectVersion publishedVersion = project.getLastPublishedProjectVersion();

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            agentService.getProjectId(agent), publishedVersion.getVersion());

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedWorkflowIds.get(0));

        assertThat(publishedWorkflow.getDefinition()).contains("\"aiAgentUtils/v1/approvalToolGate\"");
        assertThat(publishedWorkflow.getDefinition()).contains("\"chat/v1/chat\"");
    }

    @Test
    void testAddSecondApprovalToolElementThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);

        assertThatThrownBy(
            () -> agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                    .isEqualTo(AiAgentErrorType.ELEMENT_KIND_ALREADY_PRESENT.getErrorKey()));
    }

    @Test
    void testAddApprovalToolElementRegeneratesDefinitionWithRequestApprovalTool() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);

        assertThat(draftDefinition(agent)).contains("\"approval/v1/requestApproval\"");
    }

    @Test
    void testPublishAgentWithApprovalToolPublishesRequestApprovalTool() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);

        int newVersion = publishProject(agent, "First release");

        assertThat(newVersion).isEqualTo(2);

        Project project = projectService.getProject(agentService.getProjectId(agent));
        ProjectVersion publishedVersion = project.getLastPublishedProjectVersion();

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            agentService.getProjectId(agent), publishedVersion.getVersion());

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedWorkflowIds.get(0));

        assertThat(publishedWorkflow.getDefinition()).contains("\"approval/v1/requestApproval\"");
    }

    @Test
    void testUpdateAgentSettingsRegeneratesDefinitionWithWebSearchTool() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThat(draftDefinition(agent)).doesNotContain("brave/v1/webSearch");

        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 42)));

        assertThat(draftDefinition(agent)).contains("\"brave/v1/webSearch\"");
    }

    @Test
    void testUpdateAgentSettingsWithConnectionIdSyncsWorkflowTestConfigurationConnection() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 42)));

        String workflowId = draftWorkflowId(agent);

        WorkflowTestConfiguration workflowTestConfiguration = workflowTestConfigurationService
            .fetchWorkflowTestConfiguration(workflowId, Environment.DEVELOPMENT.ordinal())
            .orElseThrow();

        assertThat(workflowTestConfiguration.getConnections())
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "brave_webSearch", 42L));
    }

    @Test
    void testPublishAgentWithWebSearchEnabledAndNoConnectionThrowsBuiltInToolConnectionMissing() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.updateAgentSettings(agent.getId(), Map.of("builtInTools", Map.of("webSearch", true)));

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("has web search enabled but no web search connection selected.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.BUILT_IN_TOOL_CONNECTION_MISSING.getErrorKey()));
    }

    @Test
    void testPublishAgentWithWebSearchEnabledAndConnectionPublishes() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchConnectionId", 42)));

        assertThatCode(() -> publishProject(agent, "First release")).doesNotThrowAnyException();
    }

    @Test
    void testUpdateAgentSettingsWithFirecrawlProviderRegeneratesDefinitionWithFirecrawlSearchTool() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgentSettings(
            agent.getId(),
            Map.of(
                "builtInTools",
                Map.of("webSearch", true, "webSearchProvider", "FIRECRAWL", "webSearchConnectionId", 42)));

        String definition = draftDefinition(agent);

        assertThat(definition).contains("\"firecrawl/v1/search\"");
        assertThat(definition).doesNotContain("brave/v1/webSearch");
    }

    @Test
    void testPublishAgentWithNativeWebSearchAndNoConnectionPublishesOnASupportedModelProvider() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null,
            Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"), null);
        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "NATIVE")));

        assertThatCode(() -> publishProject(agent, "First release")).doesNotThrowAnyException();
    }

    @Test
    void testPublishAgentWithNativeWebSearchOnAnUnsupportedModelProviderThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.updateAgentSettings(
            agent.getId(), Map.of("builtInTools", Map.of("webSearch", true, "webSearchProvider", "NATIVE")));

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.NATIVE_WEB_SEARCH_UNSUPPORTED.getErrorKey()));
    }

    @Test
    void testPublishAgentWithThinkingPublishesOnASupportedModelProvider() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null,
            Map.of("provider", "anthropic", "model", "claude-sonnet-4-5"), null);
        agentFacade.updateAgentSettings(agent.getId(), Map.of("thinking", true, "reasoningEffort", "HIGH"));

        assertThatCode(() -> publishProject(agent, "First release")).doesNotThrowAnyException();
    }

    @Test
    void testPublishAgentWithThinkingOnAnUnsupportedModelProviderThrows() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openRouter", "model", "gpt-4"), null);
        agentFacade.updateAgentSettings(agent.getId(), Map.of("thinking", true));

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.THINKING_UNSUPPORTED.getErrorKey()));
    }

    @Test
    void testPublishAgentWithThinkingOffIsNotProviderChecked() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openRouter", "model", "gpt-4"), null);
        agentFacade.updateAgentSettings(agent.getId(), Map.of("thinking", false));

        assertThatCode(() -> publishProject(agent, "First release")).doesNotThrowAnyException();
    }

    @Test
    void testUpdateAgentSettingsWithMaxToolCallsRegeneratesDefinitionWithIt() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 30));

        assertThat(draftDefinition(agent)).contains("\"maxToolCalls\":30");
    }

    @Test
    void testScheduleChannelRefusesAnExpressionTheSchedulerCannotRun() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertScheduleRefused(
            () -> agentFacade.addAgentChannel(
                agent.getId(), "schedule", Map.of("expression", "* * * * *", "prompt", "Summarize"), null),
            "Agent 'Support Bot' cannot be scheduled (cron expression '* * * * *')");

        assertThat(draftDefinition(agent)).doesNotContain("\"name\":\"schedule_1\"");

        AiAgentChannel scheduleChannel = agentFacade.addAgentChannel(
            agent.getId(), "schedule", Map.of("expression", "* * * * ?", "prompt", "Summarize"), null);

        assertScheduleRefused(
            () -> agentFacade.updateAgentChannel(
                scheduleChannel.getId(), Map.of("expression", "0 9 * * 1-5", "prompt", "Summarize"), null),
            "cron expression '0 9 * * 1-5'");
        assertScheduleRefused(
            () -> agentFacade.updateAgentChannel(
                scheduleChannel.getId(),
                Map.of("expression", "0 9 * * ?", "prompt", "Summarize", "timezone", "Zagreb"), null),
            "Unknown timezone 'Zagreb'");

        AiAgentChannel reloaded = agentChannelRepository.findById(scheduleChannel.getId())
            .orElseThrow();

        assertThat(reloaded.getParameters()
            .get("expression")).isEqualTo("* * * * ?");
    }

    private static void assertScheduleRefused(ThrowingCallable throwingCallable, String message) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining(message)
            .hasNoCause()
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.SCHEDULE_EXPRESSION_INVALID.getErrorKey()));
    }

    @Test
    void testDeleteScheduleChannelRegeneratesDefinitionWithoutIt() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentChannel scheduleChannel = agentFacade.addAgentChannel(
            agent.getId(), "schedule", Map.of("expression", "0 * * * ?", "prompt", "Summarize"), null);

        assertThat(draftDefinition(agent)).contains("\"name\":\"schedule_1\"");

        agentFacade.deleteAgentChannel(scheduleChannel.getId());

        assertThat(draftDefinition(agent)).doesNotContain("\"name\":\"schedule_1\"");
    }

    @Test
    void testDeleteAgentRemovesAgentAndWorkflowRowsButKeepsProject() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();
        long projectId = agentService.getProjectId(agent);

        List<String> workflowIds = projectWorkflowService.getProjectWorkflowIds(projectId, 1);

        assertThat(workflowIds).hasSize(1);

        agentFacade.deleteAgent(agent.getId());

        assertThat(agentRepository.findById(agent.getId())).isEmpty();
        assertThat(projectRepository.findById(projectId)).isPresent();
        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId, 1)).isEmpty();

        for (String workflowId : workflowIds) {
            assertThat(workflowCrudRepository.findById(workflowId)).isEmpty();
        }
    }

    @Test
    void testUpdateAgentUpdatesTitleDescriptionAndInstructions() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", "Old description", workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentDTO updated = agentFacade.updateAgent(agent.getId(), "Updated Title", "Updated description", "Be nice");

        assertThat(updated.agent()
            .getTitle()).isEqualTo("Updated Title");
        assertThat(updated.agent()
            .getDescription()).isEqualTo("Updated description");
        assertThat(updated.agent()
            .getInstructions()).isEqualTo("Be nice");
    }

    @Test
    void testUpdateAgentNullDescriptionLeavesExistingDescriptionUnchanged() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", "Original description", workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentDTO updated = agentFacade.updateAgent(agent.getId(), null, null, "Be nice");

        assertThat(updated.agent()
            .getDescription()).isEqualTo("Original description");
        assertThat(updated.agent()
            .getInstructions()).isEqualTo("Be nice");
    }

    @Test
    void testUpdateAgentNullInstructionsLeavesExistingInstructionsUnchanged() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.updateAgent(agent.getId(), null, null, "Be nice");

        AiAgentDTO updated = agentFacade.updateAgent(agent.getId(), null, "New description", null);

        assertThat(updated.agent()
            .getDescription()).isEqualTo("New description");
        assertThat(updated.agent()
            .getInstructions()).isEqualTo("Be nice");
    }

    @Test
    void testDeleteAgentElementRemovesElement() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement modelElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        agentFacade.deleteAgentElement(modelElement.getId());

        assertThat(agentElementRepository.findById(modelElement.getId())).isEmpty();
        assertThat(draftDefinition(agent)).doesNotContain("openAi/v1/model");
    }

    @Test
    void testGetAgentAndGetAgentsReturnPersistedAgent() {
        AiAgentDTO created = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = created.agent();

        AiAgentDTO fetched = agentFacade.getAgent(agent.getId());

        assertThat(fetched.agent()
            .getId()).isEqualTo(agent.getId());

        assertThat(agentFacade.getAgents(workspaceId))
            .extracting(dto -> dto.agent()
                .getId())
            .containsExactly(agent.getId());
    }

    @Test
    void testUpdateAgentChannelNullConnectionIdLeavesExistingConnectionIdUnchanged() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentChannel slackChannel = agentFacade.addAgentChannel(
            agent.getId(), SLACK_CHANNEL_TYPE, Map.of("channel", "C1"), 77L);

        agentFacade.updateAgentChannel(slackChannel.getId(), Map.of("channel", "C2"), null);

        AiAgentChannel reloaded = agentChannelRepository.findById(slackChannel.getId())
            .orElseThrow();

        assertThat(reloaded.getConnectionId()).isEqualTo(77L);
        assertThat(reloaded.getParameters()
            .get("channel")).isEqualTo("C2");
    }

    @Test
    void testUpdateAgentChannelNonNullConnectionIdReplacesExistingValue() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentChannel slackChannel = agentFacade.addAgentChannel(
            agent.getId(), SLACK_CHANNEL_TYPE, Map.of("channel", "C1"), 77L);

        agentFacade.updateAgentChannel(slackChannel.getId(), null, 55L);

        AiAgentChannel reloaded = agentChannelRepository.findById(slackChannel.getId())
            .orElseThrow();

        assertThat(reloaded.getConnectionId()).isEqualTo(55L);
        assertThat(reloaded.getParameters()
            .get("channel")).isEqualTo("C1");
    }

    @Test
    void testUnknownQuestionChannelIsRefused() {
        AiAgent agent = createAgent();

        assertConfigurationError(
            () -> addSchedule(agent, questionChannel("pager", "pager", Map.of()), null),
            AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        assertConfigurationError(
            () -> addSchedule(agent, questionChannel("slack", "sendMessage", Map.of()), null),
            AiAgentErrorType.QUESTION_CHANNEL_INVALID);
        assertConfigurationError(
            () -> addSchedule(agent, Map.of("componentName", "slack"), null),
            AiAgentErrorType.QUESTION_CHANNEL_INVALID);

        assertThat(scheduleChannels(agent)).isEmpty();
    }

    @Test
    void testChatQuestionChannelIsRefused() {
        AiAgent agent = createAgent();

        assertThatThrownBy(() -> addSchedule(agent, questionChannel("chat", "chat", Map.of()), null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("chat")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.QUESTION_CHANNEL_INVALID.getErrorKey()));

        assertThat(scheduleChannels(agent)).isEmpty();
    }

    @Test
    void testConnectionOfAnotherComponentIsRefused() {
        AiAgent agent = createAgent();

        assertConfigurationError(
            () -> addSchedule(agent, slackQuestionChannel(), 42L), AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH);
        assertConfigurationError(
            () -> addSchedule(agent, null, 77L), AiAgentErrorType.QUESTION_CHANNEL_INVALID);

        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        assertConfigurationError(
            () -> agentFacade.updateAgentChannel(scheduleChannel.getId(), null, 88L),
            AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH);
        assertConfigurationError(
            () -> agentFacade.updateAgentChannel(
                scheduleChannel.getId(), scheduleParameters("Summarize", emailQuestionChannel()), 77L),
            AiAgentErrorType.CONNECTION_COMPONENT_MISMATCH);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isEqualTo(77L));
    }

    @Test
    void testPublishWithoutTheNeededConnectionIsRefused() {
        AiAgentDTO agentDTO = createPublishableAgent("Scheduled Bot");

        addSchedule(agentDTO.agent(), slackQuestionChannel(), null);

        assertThatThrownBy(() -> agentFacade.prepareProjectPublish(agentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("slack")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_CONNECTION_MISSING.getErrorKey()));
    }

    @Test
    void testPublishDoesNotCheckTheQuestionChannelWhenTheToolIsOff() {
        AiAgentDTO agentDTO = createPublishableAgent("Scheduled Bot");
        AiAgent agent = agentDTO.agent();

        addSchedule(agent, questionChannel("slack", "slack", Map.of()), null);

        agentFacade.updateAgentSettings(agent.getId(), Map.of("builtInTools", Map.of("askUserQuestion", false)));

        publishProject(agent, "First release");

        Project project = projectService.getProject(agentDTO.projectId());

        assertThat(project.getLastPublishedProjectVersion()).isNotNull();
    }

    @Test
    void testPublishWithoutARequiredQuestionChannelParameterIsRefused() {
        AiAgentDTO agentDTO = createPublishableAgent("Scheduled Bot");

        AiAgentChannel scheduleChannel = addSchedule(
            agentDTO.agent(), questionChannel("slack", "slack", Map.of()), 77L);

        assertThatThrownBy(() -> agentFacade.prepareProjectPublish(agentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Agent 'Scheduled Bot' has a schedule that asks its questions in 'slack' without parameter " +
                    "'channel' set, which the channel requires.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_PARAMETER_MISSING.getErrorKey()));

        agentFacade.updateAgentChannel(
            scheduleChannel.getId(),
            scheduleParameters("Summarize", questionChannel("slack", "slack", Map.of("channel", ""))), null);

        assertConfigurationError(
            () -> agentFacade.prepareProjectPublish(agentDTO.projectId()), AiAgentErrorType.CHANNEL_PARAMETER_MISSING);

        agentFacade.updateAgentChannel(
            scheduleChannel.getId(),
            scheduleParameters("Summarize", questionChannel("email", "email", Map.of("to", "ops@example.com"))), 120L);

        assertThatThrownBy(() -> agentFacade.prepareProjectPublish(agentDTO.projectId()))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'port'");
    }

    @Test
    void testPublishAcceptsAnExpressionAsQuestionChannelParameter() {
        AiAgentDTO agentDTO = createPublishableAgent("Scheduled Bot");

        addSchedule(
            agentDTO.agent(), questionChannel("slack", "slack", Map.of("channel", "${schedule_1.channel}")), 77L);

        assertThatCode(() -> agentFacade.prepareProjectPublish(agentDTO.projectId())).doesNotThrowAnyException();
    }

    @Test
    void testTwoSchedulesKeepTheirOwnQuestionConnections() {
        AiAgent agent = createAgent();

        addSchedule(agent, slackQuestionChannel(), 77L);
        addSchedule(agent, questionChannel("slack", "slack", Map.of("channel", "C2")), 55L);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(
                org.assertj.core.groups.Tuple.tuple("aiAgent_1", "schedule_1_question", 77L),
                org.assertj.core.groups.Tuple.tuple("aiAgent_1", "schedule_2_question", 55L));
    }

    @Test
    void testSwitchingTheQuestionChannelClearsADeletedConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addScheduleWithDeletedConnection(agent);

        agentFacade.updateAgentChannel(
            scheduleChannel.getId(), scheduleParameters("Summarize", emailQuestionChannel()), null);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isNull());
    }

    @Test
    void testUpdateFromExportClearsADeletedConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addScheduleWithDeletedConnection(agent);

        agentFacade.updateAgentFromExport(agent.getId(), agentFacade.exportAgent(agent.getId()));

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isNull());
    }

    @Test
    void testRemovingTheQuestionChannelClearsTheConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        agentFacade.updateAgentChannel(scheduleChannel.getId(), scheduleParameters("Summarize", null), null);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isNull());
        assertThat(draftDefinition(agent)).doesNotContain("schedule_1_question");
        assertThat(draftTestConnections(agent)).extracting(WorkflowTestConfigurationConnection::getConnectionId)
            .doesNotContain(77L);
    }

    @Test
    void testSwitchingFromSlackToEmailClearsTheSlackConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        agentFacade.updateAgentChannel(
            scheduleChannel.getId(), scheduleParameters("Summarize", emailQuestionChannel()), null);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isNull());
        assertThat(draftDefinition(agent)).contains("\"email/v1/email\"");
        assertThat(draftTestConnections(agent)).extracting(WorkflowTestConfigurationConnection::getConnectionId)
            .doesNotContain(77L);

        agentFacade.updateAgentChannel(scheduleChannel.getId(), null, 120L);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isEqualTo(120L));
    }

    @Test
    void testChangingOnlyThePromptKeepsTheConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        agentFacade.updateAgentChannel(
            scheduleChannel.getId(), scheduleParameters("Summarize the week", slackQuestionChannel()), null);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isEqualTo(77L));
        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "schedule_1_question", 77L));
    }

    @Test
    void testPublishedAgentGetsTheQuestionConnection() {
        AiAgentDTO agentDTO = createPublishableAgent("Scheduled Bot");
        AiAgent agent = agentDTO.agent();

        addSchedule(agent, slackQuestionChannel(), 77L);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "schedule_1_question", 77L));

        publishProject(agent, "First release");

        Project project = projectService.getProject(agentDTO.projectId());
        ProjectVersion publishedVersion = project.getLastPublishedProjectVersion();

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            agentDTO.projectId(), publishedVersion.getVersion());

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedWorkflowIds.get(0));

        Map<String, Object> questionChannelElement = findNode(
            JsonUtils.readMap(publishedWorkflow.getDefinition()), "schedule_1_question");

        assertThat(questionChannelElement)
            .containsEntry("type", "slack/v1/slack")
            .containsEntry(
                "connections", Map.of("schedule_1_question", Map.of("componentName", "slack", "componentVersion", 1)));
    }

    @Test
    void testPublishedSlackAgentAsksInItsConversation() {
        AiAgentDTO agentDTO = createPublishableAgent("Slack Bot");
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, Map.of(), 77L);

        assertThat(draftTestConnections(agent))
            .extracting(
                WorkflowTestConfigurationConnection::getWorkflowNodeName,
                WorkflowTestConfigurationConnection::getWorkflowConnectionKey,
                WorkflowTestConfigurationConnection::getConnectionId)
            .contains(org.assertj.core.groups.Tuple.tuple("aiAgent_1", "slack_1_question", 77L));

        publishProject(agent, "First release");

        Project project = projectService.getProject(agentDTO.projectId());
        ProjectVersion publishedVersion = project.getLastPublishedProjectVersion();

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            agentDTO.projectId(), publishedVersion.getVersion());

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedWorkflowIds.getFirst());

        Map<String, Object> questionChannelElement = findNode(
            JsonUtils.readMap(publishedWorkflow.getDefinition()), "slack_1_question");

        assertThat(questionChannelElement)
            .containsEntry("type", "slack/v1/slack")
            .containsEntry(
                "parameters",
                Map.of(
                    "channel", "${slack_1.conversationId}", "questionConversationId", "${slack_1.conversationId}",
                    "questionTriggerName", "slack_1", "questionThreadId", "${slack_1.threadId}", "questionPersonId",
                    "${slack_1.userId}"))
            .containsEntry(
                "connections", Map.of("slack_1_question", Map.of("componentName", "slack", "componentVersion", 1)));
    }

    @Test
    void testExportAndImportKeepTheQuestionChannel() {
        AiAgent agent = createAgent();

        addSchedule(agent, slackQuestionChannel(), 77L);

        String exported = agentFacade.exportAgent(agent.getId());

        assertThat(exported).contains("questionChannel")
            .doesNotContain("77");

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, exported, null);

        AiAgentChannel importedScheduleChannel = importedDTO.channels()
            .stream()
            .filter(channel -> AiAgentChannelType.SCHEDULE.equals(channel.getChannelType()))
            .findFirst()
            .orElseThrow();

        Map<String, ?> importedParameters = importedScheduleChannel.getParameters();

        assertThat(importedParameters.get("questionChannel")).isEqualTo(slackQuestionChannel());
        assertThat(importedScheduleChannel.getConnectionId()).isNull();
        assertThat(draftDefinition(importedDTO.agent())).contains("schedule_1_question");

        String exportedWithChat = exported.replace("\"slack\"", "\"chat\"");

        assertConfigurationError(
            () -> agentFacade.importAgent(workspaceId, exportedWithChat, null),
            AiAgentErrorType.QUESTION_CHANNEL_INVALID);
    }

    @Test
    void testUpdateFromExportWithAnotherQuestionChannelClearsTheConnection() {
        AiAgent agent = createAgent();

        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        String exported = agentFacade.exportAgent(agent.getId());

        agentFacade.updateAgentFromExport(agent.getId(), exported);

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isEqualTo(77L));

        Map<String, Object> exportedAgent = new HashMap<>(JsonUtils.readMap(exported));

        exportedAgent.put(
            "channels",
            List.of(
                Map.of(
                    "channelType", AiAgentChannelType.SCHEDULE, "nodeName", "schedule_1", "parameters",
                    scheduleParameters("Summarize", emailQuestionChannel()))));

        agentFacade.updateAgentFromExport(agent.getId(), JsonUtils.write(exportedAgent));

        assertThat(agentChannelRepository.findById(scheduleChannel.getId()))
            .hasValueSatisfying(channel -> assertThat(channel.getConnectionId()).isNull());
    }

    @Test
    void testUpdateAgentRespondentsSavesTheListAndCompilesIt() {
        AiAgent agent = createAgent();

        agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 7));
        updateAgentRespondents(agent.getId(), List.of(ANA));

        verify(agentService).updateRespondents(any(), eq(0), eq(1));
        assertThat(savedSettings(agent)).isEqualTo(
            Map.of(
                "maxToolCalls", 7,
                "respondents", List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana"))));

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);

        assertThat(compiledRespondents(draftDefinition(agent)))
            .isEqualTo(List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana")));

        updateAgentRespondents(agent.getId(), List.of(MARKO));

        assertThat(compiledRespondents(draftDefinition(agent)))
            .isEqualTo(List.of(Map.of("place", "BYTECHEF", "id", "marko@example.com")));
    }

    @Test
    void testThePublishedWorkflowHoldsTheList() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");

        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);
        stubAccount("ana@example.com", true);

        updateAgentRespondents(agent.getId(), List.of(ANA));

        publishProject(agent, "v1");

        ProjectWorkflow publishedProjectWorkflow = projectWorkflowService.getProjectWorkflows(agentDTO.projectId(), 1)
            .getFirst();

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedProjectWorkflow.getWorkflowId());

        assertThat(compiledRespondents(publishedWorkflow.getDefinition()))
            .isEqualTo(List.of(Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana")));
    }

    @Test
    void testAStalePageCannotPutARemovedPersonBack() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA, MARKO));

        List<Respondent> openedRespondents = List.of(ANA, MARKO);

        agentFacade.updateAgentRespondents(agent.getId(), openedRespondents, List.of(ANA));

        Respondent petra = new Respondent(Place.BYTECHEF, "petra@example.com", null);

        assertThatThrownBy(
            () -> agentFacade.updateAgentRespondents(
                agent.getId(), openedRespondents, List.of(ANA, MARKO, petra)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessage(
                        "The Who Can Answer list was changed in the meantime. Check the current list and make your " +
                            "change again.")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.RESPONDENTS_CHANGED.getErrorKey()));

        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(ANA));

        agentFacade.updateAgentRespondents(agent.getId(), List.of(ANA), List.of(ANA, petra));

        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(ANA, petra));
    }

    @Test
    void testAChangeThatIsSavedDuringAnotherChangeIsRefused() {
        AiAgent agent = createAgent();

        long agentId = agent.getId();

        updateAgentRespondents(agentId, List.of(ANA));

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Mockito.doAnswer(invocation -> {
                Object readAgent = invocation.callRealMethod();

                runAndWait(
                    executorService,
                    () -> agentFacade.updateAgentRespondents(agentId, List.of(ANA), List.of(MARKO)));

                return readAgent;
            })
                .doCallRealMethod()
                .when(agentService)
                .getAgent(agentId);

            assertThatThrownBy(
                () -> agentFacade.updateAgentRespondents(agentId, List.of(ANA), List.of(ANA, MARKO)))
                    .isInstanceOf(ConfigurationException.class)
                    .hasMessageContaining("changed in the meantime")
                    .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                        .isEqualTo(AiAgentErrorType.RESPONDENTS_CHANGED.getErrorKey()));
        }

        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(MARKO));
    }

    @Test
    void testAStalePageCannotAddThePersonOfAnEmptiedList() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));
        updateAgentRespondents(agent.getId(), List.of());

        assertConfigurationError(
            () -> agentFacade.updateAgentRespondents(agent.getId(), List.of(ANA), List.of(ANA, MARKO)),
            AiAgentErrorType.RESPONDENTS_CHANGED);

        assertThat(savedSettings(agent)).doesNotContainKey("respondents");
    }

    @Test
    void testARespondentOfByteChefNeedsAnEmail() {
        AiAgent agent = createAgent();

        assertConfigurationError(
            () -> updateAgentRespondents(agent.getId(), List.of(new Respondent(Place.BYTECHEF, "ana", null))),
            AiAgentErrorType.RESPONDENTS_INVALID);

        assertThat(savedSettings(agent)).doesNotContainKey("respondents");
    }

    @Test
    void testUpdateAgentRespondentsWithAnEmptyListRemovesTheKey() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));
        updateAgentRespondents(agent.getId(), List.of());

        verify(agentService).updateRespondents(any(), eq(1), eq(0));
        assertThat(savedSettings(agent)).doesNotContainKey("respondents");
    }

    @Test
    void testUpdateAgentRespondentsKeepsASavedEntryOfAnotherPlace() {
        AiAgent agent = importAgentWithRespondents(List.of(Map.of("place", "SLACK", "id", "U1", "name", "Marko")));

        Respondent slackRespondent = new Respondent(Place.SLACK, "U1", "Marko");

        updateAgentRespondents(agent.getId(), List.of(slackRespondent, ANA));

        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent)))
            .contains(List.of(slackRespondent, ANA));
    }

    @Test
    void testUpdateAgentRespondentsRefusesANewEntryOfAnotherPlace() {
        AiAgent agent = importAgentWithRespondents(List.of(Map.of("place", "SLACK", "id", "U1")));

        Map<String, ?> settings = savedSettings(agent);

        for (Respondent respondent : List.of(
            new Respondent(Place.SLACK, "U2", null), new Respondent(Place.TELEGRAM, "U1", null))) {

            assertConfigurationError(
                () -> updateAgentRespondents(agent.getId(), List.of(respondent)),
                AiAgentErrorType.RESPONDENTS_INVALID);
        }

        assertThat(savedSettings(agent)).isEqualTo(settings);
    }

    @Test
    void testUpdateAgentSettingsKeepsTheList() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));

        agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 7));

        assertThat((Object) savedSettings(agent).get("maxToolCalls")).isEqualTo(7);
        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(ANA));

        agentFacade.updateAgentSettings(agent.getId(), null);

        assertThat(savedSettings(agent)).doesNotContainKey("maxToolCalls");
        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(ANA));
    }

    @Test
    void testUpdateAgentSettingsRefusesTheKey() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));

        Map<String, ?> settings = savedSettings(agent);
        Map<String, Object> settingsWithoutPeople = new HashMap<>(Map.of("maxToolCalls", 7));

        settingsWithoutPeople.put("respondents", null);

        for (Map<String, Object> changedSettings : List.of(
            settingsWithoutPeople, respondentSettings(List.of()),
            respondentSettings(List.of(Map.of("place", "BYTECHEF", "id", "other@example.com"))))) {

            assertConfigurationError(
                () -> agentFacade.updateAgentSettings(agent.getId(), changedSettings),
                AiAgentErrorType.RESPONDENTS_INVALID);
        }

        assertThat(savedSettings(agent)).isEqualTo(settings);
    }

    @Test
    void testExportAndImportKeepTheRespondents() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));

        String exported = agentFacade.exportAgent(agent.getId());

        clearInvocations(agentService);

        AiAgentDTO importedDTO = agentFacade.importAgent(workspaceId, exported, null);

        verify(agentService).updateRespondents(any(), eq(0), eq(1));
        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(importedDTO.agent()))).contains(List.of(ANA));
        assertThat(importedDTO.hasRespondents()).isTrue();
    }

    @Test
    void testImportWithRespondentsNobodyCanUseCreatesNoAgent() {
        Map<String, Object> settingsWithoutPeople = new HashMap<>();

        settingsWithoutPeople.put("respondents", null);

        for (Map<String, Object> settings : List.of(
            settingsWithoutPeople, respondentSettings(List.of()),
            respondentSettings(List.of(Map.of("place", "BYTECHEF", "id", "${x}"))),
            respondentSettings(List.of(Map.of("place", "BYTECHEF", "id", "=x"))))) {

            String json = JsonUtils.write(Map.of("title", "Imported Bot", "settings", settings));

            assertImportFails(json, AiAgentErrorType.RESPONDENTS_INVALID, "Who Can Answer");
        }

        verify(agentService, never()).create(any());
    }

    @Test
    void testUpdateAgentFromExportWithRespondentsNobodyCanUseThrowsAndChangesNothing() {
        assertUpdateFromExportFails(
            JsonUtils.write(Map.of("title", "Imported Bot", "settings", respondentSettings(List.of()))),
            AiAgentErrorType.RESPONDENTS_INVALID);
    }

    @Test
    void testUpdateAgentFromExportReplacesTheRespondents() {
        AiAgent agent = createAgent();

        updateAgentRespondents(agent.getId(), List.of(ANA));

        agentFacade.updateAgentFromExport(
            agent.getId(),
            JsonUtils.write(
                Map.of(
                    "title", "Support Bot", "settings",
                    respondentSettings(List.of(Map.of("place", "BYTECHEF", "id", "marko@example.com"))))));

        verify(agentService).updateRespondents(any(), eq(1), eq(1));
        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(MARKO));

        agentFacade.updateAgentFromExport(agent.getId(), JsonUtils.write(Map.of("title", "Support Bot")));

        verify(agentService).updateRespondents(any(), eq(1), eq(0));
        assertThat(savedSettings(agent)).doesNotContainKey("respondents");
    }

    @Test
    void testDuplicatedProjectKeepsTheRespondents() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgentDTO targetDTO = agentFacade.createAgent("Target", null, workspaceId, null);

        updateAgentRespondents(agentId(agentDTO), List.of(ANA, MARKO));

        clearInvocations(agentService);

        List<AiAgentDTO> copiedDTOs = agentFacade.copyProjectAgents(
            agentDTO.projectId(), targetDTO.projectId(), workspaceId);

        verify(agentService).updateRespondents(any(), eq(0), eq(2));

        AiAgentDTO copiedDTO = copiedDTOs.getFirst();

        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(copiedDTO.agent())))
            .contains(List.of(ANA, MARKO));
    }

    @Test
    void testRestoreBringsBackTheRespondentsOfTheVersion() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");
        AiAgent agent = agentDTO.agent();

        stubAccount("ana@example.com", true);

        publishProject(agent, "without a list");

        updateAgentRespondents(agent.getId(), List.of(ANA, MARKO));

        publishProject(agent, "with a list");

        clearInvocations(agentService);

        agentFacade.restoreProjectAgents(agentDTO.projectId(), 1);

        verify(agentService).updateRespondents(any(), eq(2), eq(0));
        assertThat(savedSettings(agent)).doesNotContainKey("respondents");

        clearInvocations(agentService);

        agentFacade.restoreProjectAgent(agentDTO.projectId(), 2, agent.getProjectWorkflowUuid());

        verify(agentService).updateRespondents(any(), eq(0), eq(2));
        assertThat(AiAgentSettingsUtils.getRespondents(savedSettings(agent))).contains(List.of(ANA, MARKO));
    }

    @Test
    void testAWriterThatLeavesTheListAloneIsNotAudited() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");
        AiAgentDTO targetDTO = agentFacade.createAgent("Target", null, workspaceId, null);

        AiAgent agent = agentDTO.agent();

        stubAccount("ana@example.com", true);

        updateAgentRespondents(agent.getId(), List.of(ANA));

        String exported = agentFacade.exportAgent(agent.getId());

        publishProject(agent, "v1");

        clearInvocations(agentService);

        assertSavedWithoutRespondentAudit(
            () -> updateAgentRespondents(agent.getId(), List.of(ANA)));
        assertSavedWithoutRespondentAudit(
            () -> agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 7)));
        assertSavedWithoutRespondentAudit(() -> agentFacade.updateAgentFromExport(agent.getId(), exported));
        assertSavedWithoutRespondentAudit(() -> agentFacade.restoreProjectAgents(agentDTO.projectId(), 1));
        assertSavedWithoutRespondentAudit(
            () -> agentFacade.importAgent(workspaceId, JsonUtils.write(Map.of("title", "Imported Bot")), null));
        assertSavedWithoutRespondentAudit(
            () -> agentFacade.copyProjectAgents(targetDTO.projectId(), agentDTO.projectId(), workspaceId));
    }

    @Test
    void testAnUnreadableSavedListCountsAsChanged() {
        AiAgent agent = agentService.getAgent(createAgent().getId());

        agent.setSettings(respondentSettings(List.of(Map.of("place", "BYTECHEF"))));

        agentRepository.save(agent);

        updateAgentRespondents(agent.getId(), List.of());

        verify(agentService).updateRespondents(any(), eq(1), eq(0));
        assertThat(savedSettings(agent)).doesNotContainKey("respondents");
    }

    @Test
    void testAnUnreadableSavedListIsShownWithItsProblem() {
        AiAgent agent = saveRawRespondents(
            List.of("someone", Map.of("place", "BYTECHEF", "id", "ana"), Map.of("place", "SLACK", "id", "U1")));

        assertThat(agentFacade.getAgentRespondents(agent.getId())).containsExactly(
            new AiAgentRespondentDTO(Place.BYTECHEF, "ana", null, false),
            new AiAgentRespondentDTO(Place.SLACK, "U1", null, null));
        assertThat(agentFacade.fetchAgentRespondentsProblem(agent.getId()))
            .contains(AiAgentRespondentsProblem.UNREADABLE);

        AiAgentDTO agentDTO = agentFacade.getAgent(agent.getId());

        assertThat(agentDTO.hasRespondents()).isTrue();

        AiAgent textAgent = saveRawRespondents("anyone");

        assertThat(agentFacade.getAgentRespondents(textAgent.getId())).isEmpty();
        assertThat(agentFacade.fetchAgentRespondentsProblem(textAgent.getId()))
            .contains(AiAgentRespondentsProblem.UNREADABLE);
    }

    @Test
    void testAnUnreadableSavedListLetsNobodyAnswerAndTheAgentCanStillBeChanged() {
        AiAgent agent = saveRawRespondents("anyone");

        clearInvocations(agentService);

        agentFacade.addAgentElement(agent.getId(), AiAgentElement.KIND_APPROVAL_TOOL, null, null, null);
        agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 7));

        assertThat(savedSettings(agent)).isEqualTo(Map.of("maxToolCalls", 7, "respondents", "anyone"));
        assertThat(compiledRespondents(draftDefinition(agent))).isEqualTo(List.of());

        verify(agentService, never()).updateRespondents(any(), Mockito.anyInt(), Mockito.anyInt());
    }

    @Test
    void testAnUnreadableSavedListIsNotPublishedAndCanBeRepaired() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");

        AiAgent agent = saveRawRespondents(agentDTO.agent(), "anyone");

        stubAccount("ana@example.com", true);

        assertConfigurationError(() -> publishProject(agent, "v1"), AiAgentErrorType.RESPONDENTS_INVALID);
        assertThat(agentFacade.isProjectPublishable(agentDTO.projectId())).isFalse();

        agentFacade.updateAgentRespondents(agent.getId(), List.of(), List.of(ANA));

        assertThat(agentFacade.fetchAgentRespondentsProblem(agent.getId())).isEmpty();
        assertThatCode(() -> publishProject(agent, "v1")).doesNotThrowAnyException();
    }

    @Test
    void testTheProblemOfAListNobodyCanAnswer() {
        AiAgent agent = importAgentWithRespondents(
            List.of(
                Map.of("place", "BYTECHEF", "id", "unknown@example.com"), Map.of("place", "SLACK", "id", "U1")));

        assertThat(agentFacade.fetchAgentRespondentsProblem(agent.getId()))
            .contains(AiAgentRespondentsProblem.NOBODY_CAN_ANSWER);

        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, null, 77L);

        assertThat(agentFacade.fetchAgentRespondentsProblem(agent.getId())).isEmpty();
        assertThat(agentFacade.fetchAgentRespondentsProblem(createAgent().getId())).isEmpty();
    }

    @Test
    void testGetAgentRespondentsMarksUnknownAndDeactivatedAccounts() {
        AiAgent agent = importAgentWithRespondents(
            List.of(
                Map.of("place", "BYTECHEF", "id", "ana@example.com", "name", "Ana"),
                Map.of("place", "BYTECHEF", "id", "marko@example.com"),
                Map.of("place", "BYTECHEF", "id", "unknown@example.com"), Map.of("place", "SLACK", "id", "U1")));

        stubAccount("ana@example.com", true);
        stubAccount("marko@example.com", false);

        assertThat(agentFacade.getAgentRespondents(agent.getId())).containsExactly(
            new AiAgentRespondentDTO(Place.BYTECHEF, "ana@example.com", "Ana", true),
            new AiAgentRespondentDTO(Place.BYTECHEF, "marko@example.com", null, false),
            new AiAgentRespondentDTO(Place.BYTECHEF, "unknown@example.com", null, false),
            new AiAgentRespondentDTO(Place.SLACK, "U1", null, null));
    }

    @Test
    void testAgentDTOHidesTheRespondents() {
        AiAgent agent = createAgent();

        agentFacade.updateAgentSettings(agent.getId(), Map.of("maxToolCalls", 7));

        assertThat(agentFacade.getAgent(agent.getId())
            .hasRespondents()).isFalse();

        updateAgentRespondents(agent.getId(), List.of(ANA));

        AiAgentDTO agentDTO = agentFacade.getAgent(agent.getId());

        assertThat(agentDTO.hasRespondents()).isTrue();
        assertThat(agentDTO.settings()).isEqualTo(Map.of("maxToolCalls", 7));
    }

    @Test
    void testPublishWithoutAnActiveRespondentIsRefused() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");

        AiAgent agent = agentDTO.agent();

        updateAgentRespondents(agent.getId(), List.of(ANA, MARKO));

        stubAccount("marko@example.com", false);

        assertThatThrownBy(() -> publishProject(agent, "v1"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Agent 'Support Bot' has nobody on its Who Can Answer list who can answer. Add the email of an " +
                    "active ByteChef account.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.NO_RESPONDENT_CAN_ANSWER.getErrorKey()));
    }

    @Test
    void testPublishWithOneActiveRespondentIsAllowed() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");

        AiAgent agent = agentDTO.agent();

        updateAgentRespondents(
            agent.getId(), List.of(MARKO, new Respondent(Place.BYTECHEF, "Ana@Example.com", null)));

        stubAccount("Ana@Example.com", true);

        assertThatCode(() -> publishProject(agent, "v1")).doesNotThrowAnyException();
    }

    @Test
    void testPublishWithARespondentOfAnotherPlaceNeedsItsChannel() {
        AiAgent agent = importAgentWithRespondents(
            List.of(
                Map.of("place", "BYTECHEF", "id", "unknown@example.com"), Map.of("place", "SLACK", "id", "U1")));

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentChannel(agent.getId(), "telegram", null, 77L);

        assertConfigurationError(() -> publishProject(agent, "v1"), AiAgentErrorType.NO_RESPONDENT_CAN_ANSWER);

        agentFacade.addAgentChannel(agent.getId(), SLACK_CHANNEL_TYPE, null, 77L);

        assertThatCode(() -> publishProject(agent, "v1")).doesNotThrowAnyException();
    }

    @Test
    void testProjectWithoutAnActiveRespondentIsNotPublishable() {
        AiAgentDTO agentDTO = createPublishableAgent("Support Bot");

        AiAgent agent = agentDTO.agent();

        long projectId = agentService.getProjectId(agent);

        updateAgentRespondents(agent.getId(), List.of(ANA));

        assertThat(agentFacade.isProjectPublishable(projectId)).isFalse();

        stubAccount("ana@example.com", true);

        assertThat(agentFacade.isProjectPublishable(projectId)).isTrue();
    }

    private void assertSavedWithoutRespondentAudit(Runnable runnable) {
        runnable.run();

        verify(agentService).update(any());
        verify(agentService, never()).updateRespondents(any(), Mockito.anyInt(), Mockito.anyInt());

        clearInvocations(agentService);
    }

    private AiAgent importAgentWithRespondents(List<Map<String, String>> respondents) {
        AiAgentDTO importedDTO = agentFacade.importAgent(
            workspaceId,
            JsonUtils.write(Map.of("title", "Support Bot", "settings", respondentSettings(respondents))), null);

        return importedDTO.agent();
    }

    private AiAgent saveRawRespondents(Object respondents) {
        return saveRawRespondents(createAgent(), respondents);
    }

    private AiAgent saveRawRespondents(AiAgent createdAgent, Object respondents) {
        AiAgent agent = agentService.getAgent(createdAgent.getId());

        agent.setSettings(Map.of("respondents", respondents));

        return agentRepository.save(agent);
    }

    private static Object compiledRespondents(String definition) {
        Map<String, ?> definitionMap = JsonUtils.readMap(definition);

        return findApprovalToolRespondents(definitionMap.get("tasks"));
    }

    private static @Nullable Object findApprovalToolRespondents(@Nullable Object node) {
        if (node instanceof Collection<?> nodes) {
            return nodes.stream()
                .map(AiAgentFacadeIntTest::findApprovalToolRespondents)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
        }

        if (!(node instanceof Map<?, ?> nodeMap)) {
            return null;
        }

        if ("approval/v1/requestApproval".equals(nodeMap.get("type")) &&
            nodeMap.get("parameters") instanceof Map<?, ?> parameters) {

            return parameters.get("respondents");
        }

        return findApprovalToolRespondents(nodeMap.values());
    }

    private void updateAgentRespondents(long agentId, List<Respondent> respondents) {
        List<Respondent> baseRespondents = agentFacade.getAgentRespondents(agentId)
            .stream()
            .map(respondent -> new Respondent(respondent.place(), respondent.id(), respondent.name()))
            .toList();

        agentFacade.updateAgentRespondents(agentId, baseRespondents, respondents);
    }

    private static Map<String, Object> respondentSettings(List<Map<String, String>> respondents) {
        return Map.of("respondents", respondents);
    }

    private Map<String, ?> savedSettings(AiAgent agent) {
        AiAgent savedAgent = agentService.getAgent(agent.getId());

        return savedAgent.getSettings();
    }

    private void stubAccount(String email, boolean activated) {
        User user = new User();

        user.setActivated(activated);
        user.setEmail(email);

        when(userService.fetchUserByEmail(email)).thenReturn(Optional.of(user));
    }

    private AiAgentChannel addSchedule(AiAgent agent, Map<String, Object> questionChannel, Long connectionId) {
        return agentFacade.addAgentChannel(
            agent.getId(), AiAgentChannelType.SCHEDULE, scheduleParameters("Summarize", questionChannel),
            connectionId);
    }

    private AiAgentChannel addScheduleWithDeletedConnection(AiAgent agent) {
        AiAgentChannel scheduleChannel = addSchedule(agent, slackQuestionChannel(), 77L);

        AiAgentChannel storedChannel = agentChannelRepository.findById(scheduleChannel.getId())
            .orElseThrow();

        storedChannel.setConnectionId(AutomationAiAgentIntTestConfiguration.DELETED_CONNECTION_ID);

        return agentChannelRepository.save(storedChannel);
    }

    private List<AiAgentChannel> scheduleChannels(AiAgent agent) {
        return agentChannelRepository.findAllByAgentIdOrderByPositionAsc(agent.getId())
            .stream()
            .filter(channel -> AiAgentChannelType.SCHEDULE.equals(channel.getChannelType()))
            .toList();
    }

    private static void assertConfigurationError(ThrowingCallable throwingCallable, AiAgentErrorType errorType) {
        assertThatThrownBy(throwingCallable)
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(errorType.getErrorKey()));
    }

    private static Map<String, Object> scheduleParameters(String prompt, Map<String, Object> questionChannel) {
        Map<String, Object> parameters = new HashMap<>(Map.of("expression", "0 9 * * ?", "prompt", prompt));

        if (questionChannel != null) {
            parameters.put("questionChannel", questionChannel);
        }

        return parameters;
    }

    private static Map<String, Object> slackQuestionChannel() {
        return questionChannel("slack", "slack", Map.of("channel", "C1"));
    }

    private static Map<String, Object> emailQuestionChannel() {
        return questionChannel("email", "email", Map.of("to", "ops@example.com"));
    }

    private static Map<String, Object> questionChannel(
        String componentName, String clusterElementName, Map<String, Object> parameters) {

        return Map.of(
            "componentName", componentName, "componentVersion", 1, "clusterElementName", clusterElementName,
            "parameters", parameters);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> findNode(Object value, String name) {
        if (value instanceof Map<?, ?> map) {
            if (name.equals(map.get("name"))) {
                return (Map<String, Object>) map;
            }

            for (Object child : map.values()) {
                Map<String, Object> node = findNode(child, name);

                if (node != null) {
                    return node;
                }
            }
        } else if (value instanceof List<?> list) {
            for (Object child : list) {
                Map<String, Object> node = findNode(child, name);

                if (node != null) {
                    return node;
                }
            }
        }

        return null;
    }

    @Test
    void testUpdateAgentElementNullConnectionIdLeavesExistingConnectionIdUnchanged() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement modelElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        agentFacade.updateAgentElement(
            modelElement.getId(), Map.of("provider", "openAi", "model", "gpt-4o"), null);

        AiAgentElement reloaded = agentElementRepository.findById(modelElement.getId())
            .orElseThrow();

        assertThat(reloaded.getConnectionId()).isEqualTo(42L);
        assertThat(reloaded.getParameters()
            .get("model")).isEqualTo("gpt-4o");
    }

    @Test
    void testUpdateAgentElementNonNullConnectionIdReplacesExistingValue() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        AiAgentElement modelElement = agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), 42L);

        agentFacade.updateAgentElement(modelElement.getId(), null, 99L);

        AiAgentElement reloaded = agentElementRepository.findById(modelElement.getId())
            .orElseThrow();

        assertThat(reloaded.getConnectionId()).isEqualTo(99L);
        assertThat(reloaded.getParameters()
            .get("model")).isEqualTo("gpt-4");
    }

    @Test
    void testPublishAgentWithoutModelThrowsModelMissing() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.MODEL_MISSING.getErrorKey()));
    }

    @Test
    void testProjectWithAnUnconnectedChannelIsNotPublishable() {
        AiAgent agent = agentFacade.createAgent("Support Bot", null, workspaceId, null)
            .agent();
        long projectId = agentService.getProjectId(agent);

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        assertThat(agentFacade.isProjectPublishable(projectId)).isTrue();

        AiAgentChannel telegramChannel = agentFacade.addAgentChannel(agent.getId(), "telegram", null, null);

        assertThat(agentFacade.isProjectPublishable(projectId)).isFalse();

        agentFacade.updateAgentChannel(telegramChannel.getId(), Map.of(), 77L);

        assertThat(agentFacade.isProjectPublishable(projectId)).isTrue();
    }

    @Test
    void testPublishAgentWithUnconnectedTelegramChannelThrowsChannelConnectionMissing() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentChannel(agent.getId(), "telegram", null, null);

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Agent 'Support Bot' has a 'telegram' channel with no connection selected.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_CONNECTION_MISSING.getErrorKey()));
    }

    @Test
    void testPublishAgentWithMissingRequiredChannelParameterThrowsChannelParameterMissing() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentChannel(agent.getId(), "twilio", null, null);

        assertThatThrownBy(() -> publishProject(agent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageStartingWith("Agent 'Support Bot' has a 'twilio' channel without parameter")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.CHANNEL_PARAMETER_MISSING.getErrorKey()));
    }

    @Test
    void testPublishAgentWithStoredInvalidScheduleIsRefused() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        AiAgentChannel scheduleChannel = agentFacade.addAgentChannel(
            agent.getId(), "schedule", Map.of("expression", "0 9 * * ?", "prompt", "Summarize"), null);

        AiAgentChannel storedChannel = agentChannelRepository.findById(scheduleChannel.getId())
            .orElseThrow();

        storedChannel.setParameters(Map.of("expression", "0 9 * * *", "prompt", "Summarize"));

        agentChannelRepository.save(storedChannel);

        assertScheduleRefused(
            () -> publishProject(agent, "First release"),
            "Agent 'Support Bot' cannot be scheduled (cron expression '0 9 * * *')");
        assertThat(agentFacade.isProjectPublishable(agentService.getProjectId(agent))).isFalse();
    }

    @Test
    void testPublishAgentWithSuppliedRequiredChannelParameterPublishes() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentChannel(agent.getId(), "twilio", Map.of("number", "+15550000000"), null);

        assertThat(publishProject(agent, "First release")).isPositive();
    }

    @Test
    void testPublishAgentWithUnpublishedSubAgentThrowsSubAgentNotPublished() {
        AiAgentDTO parentAgentDTO = agentFacade.createAgent("Parent Bot", null, workspaceId, null);
        AiAgentDTO subAgentDTO = agentFacade.createAgent("Sub Bot", null, workspaceId, null);

        AiAgent parentAgent = parentAgentDTO.agent();
        AiAgent subAgent = subAgentDTO.agent();

        agentFacade.addAgentElement(
            parentAgent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentElement(parentAgent.getId(), AiAgentElement.KIND_SUB_AGENT, subAgent.getId(), null, null);

        assertThatThrownBy(() -> publishProject(parentAgent, "First release"))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("Agent 'Parent Bot' uses sub-agent 'Sub Bot', whose project has no published version.")
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.SUB_AGENT_NOT_PUBLISHED.getErrorKey()));
    }

    @Test
    void testPublishAgentWithSubAgentOfTheSameUnpublishedProjectSucceeds() {
        AiAgentDTO parentAgentDTO = agentFacade.createAgent("Parent Bot", null, workspaceId, null);
        AiAgent parentAgent = parentAgentDTO.agent();

        AiAgent subAgent = agentFacade.createAgent(
            "Sub Bot", null, workspaceId, agentService.getProjectId(parentAgent))
            .agent();

        agentFacade.addAgentElement(
            parentAgent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentElement(
            subAgent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);
        agentFacade.addAgentElement(parentAgent.getId(), AiAgentElement.KIND_SUB_AGENT, subAgent.getId(), null, null);

        assertThat(publishProject(parentAgent, "First release")).isPositive();
    }

    @Test
    void testPublishAgentHappyPathReturnsVersionAndPublishesWorkflowWithTriggers() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        int newVersion = publishProject(agent, "First release");

        assertThat(newVersion).isEqualTo(2);

        Project project = projectService.getProject(agentService.getProjectId(agent));
        ProjectVersion publishedVersion = project.getLastPublishedProjectVersion();

        assertThat(publishedVersion).isNotNull();
        assertThat(publishedVersion.getVersion()).isEqualTo(1);

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            agentService.getProjectId(agent), publishedVersion.getVersion());

        assertThat(publishedWorkflowIds).hasSize(1);

        Workflow publishedWorkflow = workflowService.getWorkflow(publishedWorkflowIds.get(0));

        assertThat(publishedWorkflow.getDefinition()).contains("\"name\":\"chat_1\"");
        assertThat(publishedWorkflow.getDefinition()).contains("\"name\":\"workflowCall_1\"");
    }

    @Test
    void testPublishAgentFlipsUnpublishedChangesThenSubsequentMutationFlipsItBack() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        assertThat(agentFacade.getAgent(agent.getId())
            .unpublishedChanges()).isTrue();

        publishProject(agent, "First release");

        assertThat(agentFacade.getAgent(agent.getId())
            .unpublishedChanges()).isFalse();

        agentFacade.updateAgent(agent.getId(), "Support Bot", null, "Be nice");

        assertThat(agentFacade.getAgent(agent.getId())
            .unpublishedChanges()).isTrue();
    }

    @Test
    void testDeleteAgentAfterPublishRemovesWorkflowsAcrossAllVersions() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();
        long projectId = agentService.getProjectId(agent);

        agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        publishProject(agent, "First release");

        Project project = projectService.getProject(projectId);
        List<String> allWorkflowIds = new ArrayList<>();

        for (ProjectVersion projectVersion : project.getProjectVersions()) {
            allWorkflowIds.addAll(
                projectWorkflowService.getProjectWorkflowIds(projectId, projectVersion.getVersion()));
        }

        assertThat(allWorkflowIds).hasSize(2);

        agentFacade.deleteAgent(agent.getId());

        assertThat(projectRepository.findById(projectId)).isPresent();
        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId)).isEmpty();

        for (String workflowId : allWorkflowIds) {
            assertThat(workflowCrudRepository.findById(workflowId)).isEmpty();
        }
    }

    @Test
    void testRestoreProjectAgentsRemovesOnlyTheDraftOfAnAgentMissingFromTheVersion() {
        AiAgentDTO firstAgentDTO = createPublishableAgent("First");

        long projectId = firstAgentDTO.projectId();

        publishProject(firstAgentDTO.agent(), "v1");

        AiAgentDTO secondAgentDTO = agentFacade.createAgent("Second", null, workspaceId, projectId);
        AiAgent secondAgent = secondAgentDTO.agent();

        agentFacade.addAgentElement(
            secondAgent.getId(), AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"),
            null);

        int draftProjectVersion = publishProject(secondAgent, "v2");

        String secondAgentDraftWorkflowId = draftWorkflowId(secondAgent);

        int publishedProjectVersion = draftProjectVersion - 1;

        List<String> publishedWorkflowIds = projectWorkflowService.getProjectWorkflowIds(
            projectId, publishedProjectVersion);

        long projectDeploymentId = deployProjectVersion(projectId, publishedProjectVersion);

        agentFacade.restoreProjectAgents(projectId, 1);

        assertThat(agentRepository.findById(secondAgent.getId())).isEmpty();
        assertThat(agentRepository.findById(firstAgentDTO.agent()
            .getId())).isPresent();

        assertThat(workflowCrudRepository.findById(secondAgentDraftWorkflowId)).isEmpty();
        assertThat(projectWorkflowService.getProjectWorkflows(projectId, draftProjectVersion))
            .extracting(ProjectWorkflow::getUuid)
            .doesNotContain(secondAgent.getProjectWorkflowUuid());

        assertThat(projectWorkflowService.getProjectWorkflowIds(projectId, publishedProjectVersion))
            .containsExactlyInAnyOrderElementsOf(publishedWorkflowIds);

        for (String publishedWorkflowId : publishedWorkflowIds) {
            assertThat(workflowCrudRepository.findById(publishedWorkflowId)).isPresent();
        }

        assertThat(projectDeploymentWorkflowRepository.findAllByProjectDeploymentId(projectDeploymentId))
            .hasSize(publishedWorkflowIds.size());
    }

    @Test
    void testGetAgentChannelDefinitionsIncludesSynthesizedScheduleEntry() {
        List<ResolvedAgentChannel> channelDefinitions = agentFacade.getAgentChannelDefinitions();

        assertThat(channelDefinitions)
            .extracting(ResolvedAgentChannel::name)
            .contains(
                AiAgentChannelType.CHAT, AiAgentChannelType.WORKFLOW_CALL, AiAgentChannelType.SCHEDULE, "slack",
                "telegram", "twilio");

        assertThat(channelDefinitions)
            .allSatisfy(channelDefinition -> assertThat(channelDefinition.title()).isNotBlank());

        ResolvedAgentChannel scheduleChannelDefinition = channelDefinitions.stream()
            .filter(channelDefinition -> AiAgentChannelType.SCHEDULE.equals(channelDefinition.name()))
            .findFirst()
            .orElseThrow();

        assertThat(scheduleChannelDefinition.title()).isEqualTo("Schedule");
        assertThat(scheduleChannelDefinition.triggerType()).isEqualTo("schedule/v1/cron");
        assertThat(scheduleChannelDefinition.replyActionType()).isNull();
        assertThat(scheduleChannelDefinition.connectionRequired()).isFalse();
        assertThat(scheduleChannelDefinition.approvalDelivery()).isNull();
    }

    @Test
    void testGetWorkspaceChatAgentsReturnsDeployedChatAgent() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        String workflowId = draftWorkflowId(agent);

        long projectDeploymentId = deploy(agentService.getProjectId(agent), workflowId, true, true);

        stubStaticWebhookChatTriggerDefinition();

        List<ChatAgentDTO> chatAgents = agentFacade.getWorkspaceChatAgents(
            workspaceId, Environment.DEVELOPMENT.ordinal());

        ProjectWorkflow projectWorkflow = projectWorkflowService.getWorkflowProjectWorkflow(workflowId);

        WorkflowExecutionId expectedWorkflowExecutionId = WorkflowExecutionId.of(
            PlatformType.AUTOMATION, projectDeploymentId, projectWorkflow.getUuidAsString(), CHAT_TRIGGER_NAME);

        assertThat(chatAgents).containsExactly(
            new ChatAgentDTO(
                agent.getId(), "support-bot", "Support Bot", projectDeploymentId,
                expectedWorkflowExecutionId.toString(), workflowService.getWorkflow(workflowId)
                    .getLabel()));
    }

    @Test
    void testGetWorkspaceChatAgentsSkipsDisabledDeployment() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        deploy(agentService.getProjectId(agent), draftWorkflowId(agent), false, true);

        stubStaticWebhookChatTriggerDefinition();

        assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.DEVELOPMENT.ordinal())).isEmpty();
    }

    @Test
    void testGetWorkspaceChatAgentsSkipsDisabledDeploymentWorkflow() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        deploy(agentService.getProjectId(agent), draftWorkflowId(agent), true, false);

        stubStaticWebhookChatTriggerDefinition();

        assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.DEVELOPMENT.ordinal())).isEmpty();
    }

    @Test
    void testGetWorkspaceChatAgentsSkipsWorkflowWithoutChatTrigger() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        String workflowId = draftWorkflowId(agent);

        Workflow workflow = workflowService.getWorkflow(workflowId);

        workflowService.update(
            workflowId, """
                {
                    "label": "Scheduled Bot",
                    "triggers": [
                        {"name": "trigger_1", "label": "Cron", "type": "schedule/v1/cron", "parameters": {}}
                    ],
                    "tasks": []
                }
                """, workflow.getVersion());

        deploy(agentService.getProjectId(agent), workflowId, true, true);

        assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.DEVELOPMENT.ordinal())).isEmpty();
    }

    @Test
    void testGetWorkspaceChatAgentsSkipsOtherEnvironment() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);
        AiAgent agent = agentDTO.agent();

        deploy(agentService.getProjectId(agent), draftWorkflowId(agent), true, true);

        stubStaticWebhookChatTriggerDefinition();

        assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.PRODUCTION.ordinal())).isEmpty();
    }

    @Test
    void testAgentDeploymentListsOnlyTheAgentsOwnWorkflow() {
        AiAgentDTO agentDTO = createPublishableAgent("Deployed Bot");

        long projectId = agentDTO.projectId();

        Project project = projectService.getProject(projectId);

        Workflow userWorkflow = workflowService.create(
            "{\"label\":\"Sibling\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), userWorkflow.getId());

        int nextDraftVersion = publishProject(agentDTO.agent(), "v1");

        deployProjectVersion(projectId, nextDraftVersion - 1);

        stubNonWebhookTriggerDefinitions();

        assertThat(agentFacade.getAgentDeployments(workspaceId))
            .singleElement()
            .satisfies(agentDeploymentDTO -> assertThat(agentDeploymentDTO.workflows()).hasSize(1));
    }

    @Test
    void testGetAgentDeploymentsListsEveryDeploymentInOneEnvironmentThatContainsTheAgent() {
        AiAgent agent = createAgent();

        long projectId = agentService.getProjectId(agent);

        Project project = projectService.getProject(projectId);

        Workflow userWorkflow = workflowService.create(
            "{\"label\":\"Unrelated\",\"tasks\":[]}", Workflow.Format.JSON, Workflow.SourceType.JDBC);

        projectWorkflowService.addWorkflow(projectId, project.getLastProjectVersion(), userWorkflow.getId());

        String agentWorkflowId = draftWorkflowId(agent);

        long disabledAgentDeploymentId = deploy(projectId, agentWorkflowId, true, false);
        long enabledAgentDeploymentId = deploy(projectId, agentWorkflowId, true, true);

        deploy(projectId, userWorkflow.getId(), true, true);

        stubNonWebhookTriggerDefinitions();

        assertThat(agentFacade.getAgentDeployments(workspaceId))
            .extracting(AiAgentDeploymentDTO::id)
            .containsExactly(disabledAgentDeploymentId, enabledAgentDeploymentId);
    }

    @Test
    void testDeleteAgentIsRefusedWhenEnabledInASecondDeploymentOfTheSameEnvironment() {
        AiAgent agent = createAgent();

        long projectId = agentService.getProjectId(agent);

        String agentWorkflowId = draftWorkflowId(agent);

        deploy(projectId, agentWorkflowId, true, false);
        deploy(projectId, agentWorkflowId, true, true);

        assertThatThrownBy(() -> agentFacade.deleteAgent(agent.getId()))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(exception -> assertThat(((ConfigurationException) exception).getErrorKey())
                .isEqualTo(AiAgentErrorType.AGENT_HAS_DEPLOYMENTS.getErrorKey()));

        assertThat(agentRepository.findById(agent.getId())).isPresent();
    }

    @Test
    void testGetAgentsWhileAnAgentIsBeingDeleted() {
        AiAgentDTO deletedAgentDTO = createPublishableAgent("Deleted Bot");

        long deletedId = agentId(deletedAgentDTO);

        publishProject(deletedAgentDTO.agent(), "v1");

        long id = agentId(createPublishableAgent("Kept Bot"));

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            Mockito.doAnswer(invocation -> {
                Object projectWorkflow = invocation.callRealMethod();

                runAndWait(executorService, () -> agentFacade.deleteAgent(deletedId));

                return projectWorkflow;
            })
                .doCallRealMethod()
                .when(projectWorkflowService)
                .fetchProjectWorkflow(Mockito.anyLong(), Mockito.anyInt(), Mockito.anyString());

            assertThat(agentFacade.getAgents(workspaceId)).extracting(this::agentId)
                .containsExactlyInAnyOrder(id, deletedId);
        }

        assertThat(agentFacade.getAgents(workspaceId)).extracting(this::agentId)
            .containsExactly(id);
    }

    @Test
    void testGetAgentDeploymentsWhileAnAgentIsBeingDeleted() {
        AiAgent agent = createAgent();

        long projectDeploymentId = deploy(agentService.getProjectId(agent), draftWorkflowId(agent), true, false);

        stubNonWebhookTriggerDefinitions();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            runAfterDeploymentWorkflowsAreRead(executorService, () -> agentFacade.deleteAgent(agent.getId()));

            assertThat(agentFacade.getAgentDeployments(workspaceId)).extracting(AiAgentDeploymentDTO::id)
                .containsExactly(projectDeploymentId);
        }

        assertThat(agentFacade.getAgentDeployments(workspaceId)).isEmpty();
    }

    @Test
    void testGetWorkspaceChatAgentsWhileAnAgentIsBeingDisabledAndDeleted() {
        AiAgent agent = createAgent();

        String workflowId = draftWorkflowId(agent);

        long projectDeploymentId = deploy(agentService.getProjectId(agent), workflowId, true, true);

        stubStaticWebhookChatTriggerDefinition();

        try (ExecutorService executorService = Executors.newSingleThreadExecutor()) {
            runAfterDeploymentWorkflowsAreRead(executorService, () -> {
                for (ProjectDeploymentWorkflow projectDeploymentWorkflow : projectDeploymentWorkflowRepository
                    .findAllByWorkflowId(workflowId)) {

                    projectDeploymentWorkflow.setEnabled(false);

                    projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);
                }

                agentFacade.deleteAgent(agent.getId());
            });

            assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.DEVELOPMENT.ordinal()))
                .extracting(ChatAgentDTO::projectDeploymentId)
                .containsExactly(projectDeploymentId);
        }

        assertThat(agentFacade.getWorkspaceChatAgents(workspaceId, Environment.DEVELOPMENT.ordinal())).isEmpty();
    }

    private void runAfterDeploymentWorkflowsAreRead(ExecutorService executorService, Runnable runnable) {
        Mockito.doAnswer(invocation -> {
            Object projectDeploymentWorkflows = invocation.callRealMethod();

            runAndWait(executorService, runnable);

            return projectDeploymentWorkflows;
        })
            .doCallRealMethod()
            .when(projectDeploymentWorkflowService)
            .getProjectDeploymentWorkflows(Mockito.anyLong());
    }

    private void runAndWait(ExecutorService executorService, Runnable runnable) throws Exception {
        Future<?> future = executorService.submit(runnable);

        future.get(30, TimeUnit.SECONDS);
    }

    private long agentId(AiAgentDTO agentDTO) {
        AiAgent agent = agentDTO.agent();

        return agent.getId();
    }

    private void stubNonWebhookTriggerDefinitions() {
        TriggerDefinition triggerDefinition = Mockito.mock(TriggerDefinition.class);

        when(triggerDefinition.getType())
            .thenReturn(TriggerType.DYNAMIC_WEBHOOK);

        when(
            triggerDefinitionService.getTriggerDefinition(
                Mockito.anyString(), Mockito.anyInt(), Mockito.anyString()))
                    .thenReturn(triggerDefinition);
    }

    private long deployProjectVersion(long projectId, int projectVersion) {
        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setName("test-deployment");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(projectVersion);
        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setEnabled(true);

        ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

        for (String workflowId : projectWorkflowService.getProjectWorkflowIds(projectId, projectVersion)) {
            ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

            projectDeploymentWorkflow.setProjectDeploymentId(savedProjectDeployment.getId());
            projectDeploymentWorkflow.setWorkflowId(workflowId);
            projectDeploymentWorkflow.setEnabled(true);

            projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);
        }

        return savedProjectDeployment.getId();
    }

    private long deploy(
        long projectId, String workflowId, boolean deploymentEnabled, boolean deploymentWorkflowEnabled) {

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setName("test-deployment");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);
        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setEnabled(deploymentEnabled);

        ProjectDeployment savedProjectDeployment = projectDeploymentRepository.save(projectDeployment);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setProjectDeploymentId(savedProjectDeployment.getId());
        projectDeploymentWorkflow.setWorkflowId(workflowId);
        projectDeploymentWorkflow.setEnabled(deploymentWorkflowEnabled);

        projectDeploymentWorkflowRepository.save(projectDeploymentWorkflow);

        return savedProjectDeployment.getId();
    }

    private void stubStaticWebhookChatTriggerDefinition() {
        TriggerDefinition triggerDefinition = Mockito.mock(TriggerDefinition.class);

        when(triggerDefinition.getType())
            .thenReturn(TriggerType.STATIC_WEBHOOK);
        when(triggerDefinition.getName())
            .thenReturn("newChatRequest");

        when(triggerDefinitionService.getTriggerDefinition("chat", 1, "newChatRequest"))
            .thenReturn(triggerDefinition);
    }

    private AiAgent createAgent() {
        AiAgentDTO agentDTO = agentFacade.createAgent("Support Bot", null, workspaceId, null);

        return agentDTO.agent();
    }

    private AiAgentElement addSlackTool(AiAgent agent, Long connectionId) {
        return agentFacade.addAgentElement(
            agent.getId(), AiAgentElement.KIND_TOOL, null,
            Map.of("componentName", "slack", "componentVersion", 1, "actionName", "sendMessage"), connectionId);
    }

    private AiAgentDTO createPublishableAgent(String title) {
        AiAgentDTO agentDTO = agentFacade.createAgent(title, null, workspaceId, null);

        agentFacade.addAgentElement(
            agentDTO.agent()
                .getId(),
            AiAgentElement.KIND_MODEL, null, Map.of("provider", "openAi", "model", "gpt-4"), null);

        return agentDTO;
    }

    private String draftDefinition(AiAgent agent) {
        Workflow workflow = workflowService.getWorkflow(draftWorkflowId(agent));

        return workflow.getDefinition();
    }

    private List<WorkflowTestConfigurationConnection> draftTestConnections(AiAgent agent) {
        WorkflowTestConfiguration workflowTestConfiguration = workflowTestConfigurationService
            .fetchWorkflowTestConfiguration(draftWorkflowId(agent), Environment.DEVELOPMENT.ordinal())
            .orElseThrow();

        return workflowTestConfiguration.getConnections();
    }

    private String draftWorkflowId(AiAgent agent) {
        return agentFacade.getDraftWorkflowId(agent.getId());
    }

    private int publishProject(AiAgent agent, String description) {
        long projectId = agentService.getProjectId(agent);

        int oldProjectVersion = projectService.getProject(projectId)
            .getLastProjectVersion();

        List<ProjectWorkflow> oldProjectWorkflows = projectWorkflowService.getProjectWorkflows(
            projectId, oldProjectVersion);

        int newProjectVersion = projectService.publishProject(projectId, description, false);

        for (ProjectWorkflow oldProjectWorkflow : oldProjectWorkflows) {
            String oldWorkflowId = oldProjectWorkflow.getWorkflowId();

            Workflow duplicatedWorkflow = workflowService.duplicateWorkflow(oldWorkflowId);

            oldProjectWorkflow.setProjectVersion(newProjectVersion);
            oldProjectWorkflow.setWorkflowId(duplicatedWorkflow.getId());

            projectWorkflowService.publishWorkflow(
                projectId, oldProjectVersion, oldWorkflowId, oldProjectWorkflow);
        }

        return newProjectVersion;
    }
}
