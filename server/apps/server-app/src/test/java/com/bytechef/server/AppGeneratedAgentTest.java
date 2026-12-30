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

package com.bytechef.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.channel.AiAgentChannelType;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel;
import com.bytechef.automation.ai.agent.channel.ResolvedAgentChannel.Binding;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.domain.AiAgentChannel;
import com.bytechef.automation.ai.agent.domain.AiAgentElement;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.ai.agent.util.AiAgentNodeNameUtils;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.ResolvedTool;
import com.bytechef.automation.ai.agent.util.AiAgentWorkflowUtils.SubAgentRef;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectDeploymentWorkflowService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.agent.AppAgentAbilitiesReader;
import com.bytechef.ee.automation.app.agent.AppAgentResolverImpl;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.workflow.AppCallableWorkflowResolverImpl;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
@MockitoSettings(strictness = Strictness.LENIENT)
class AppGeneratedAgentTest {

    private static final UUID AGENT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000001");
    private static final UUID HELPER_AGENT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000002");
    private static final String HELPER_WORKFLOW_ID = "helper-workflow";
    private static final UUID HELPER_WORKFLOW_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000003");
    private static final long PROJECT_DEPLOYMENT_ID = 11L;
    private static final long PROJECT_ID = 7L;
    private static final UUID PROJECT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000004");
    private static final String WORKFLOW_ID = "agent-workflow";
    private static final UUID WORKFLOW_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000005");
    private static final long WORKSPACE_ID = 1L;

    @Mock
    private AiAgentService aiAgentService;

    @Mock
    private AiSkillService aiSkillService;

    @Mock
    private ClusterElementDefinitionService clusterElementDefinitionService;

    @Mock
    private ComponentDefinitionService componentDefinitionService;

    @Mock
    private ComponentRuleService componentRuleService;

    @Mock
    private ComponentRuleSettingsService componentRuleSettingsService;

    @Mock
    private ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider;

    @Mock
    private ProjectDeploymentService projectDeploymentService;

    @Mock
    private ProjectDeploymentWorkflowService projectDeploymentWorkflowService;

    @Mock
    private ProjectOwnershipService projectOwnershipService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        Project project = new Project();

        project.setId(PROJECT_ID);
        project.setUuid(String.valueOf(PROJECT_UUID));
        project.setWorkspaceId(WORKSPACE_ID);
        project.setProjectVersions(List.of(new ProjectVersion(1, Status.PUBLISHED.ordinal(), null, null)));

        when(projectService.fetchProject(PROJECT_ID)).thenReturn(Optional.of(project));

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnabled(true);
        projectDeployment.setEnvironment(Environment.PRODUCTION);
        projectDeployment.setId(PROJECT_DEPLOYMENT_ID);
        projectDeployment.setProjectId(PROJECT_ID);

        when(projectDeploymentService.fetchProjectDeployment(PROJECT_DEPLOYMENT_ID))
            .thenReturn(Optional.of(projectDeployment));

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setEnabled(true);
        projectDeploymentWorkflow.setWorkflowId(WORKFLOW_ID);

        when(projectDeploymentWorkflowService.fetchProjectDeploymentWorkflow(PROJECT_DEPLOYMENT_ID, WORKFLOW_ID))
            .thenReturn(Optional.of(projectDeploymentWorkflow));
        when(
            projectWorkflowService.fetchProjectWorkflowWorkflowId(PROJECT_DEPLOYMENT_ID, WORKFLOW_UUID.toString()))
                .thenReturn(Optional.of(WORKFLOW_ID));

        stubAgent(
            WORKFLOW_ID, WORKFLOW_UUID, newAgent(1L, AGENT_UUID, "Order agent"),
            List.of(
                newTool(1L, 0, "slack", "sendMessage", false), newTool(2L, 1, "stripe", "createRefund", true),
                newElement(3L, 2, AiAgentElement.KIND_APPROVAL_GATE),
                newElement(4L, 3, AiAgentElement.KIND_SUB_AGENT, 99L),
                newElement(5L, 4, AiAgentElement.KIND_CHAT_MEMORY)));

        AiAgent helperAgent = newAgent(2L, HELPER_AGENT_UUID, "Shipping agent");

        stubAgent(
            HELPER_WORKFLOW_ID, HELPER_WORKFLOW_UUID, helperAgent,
            List.of(newTool(6L, 0, "shippo", "createLabel", false)));

        when(aiAgentService.fetchAgentByUuid(HELPER_AGENT_UUID)).thenReturn(Optional.of(helperAgent));
        when(aiAgentService.getProjectId(helperAgent)).thenReturn(PROJECT_ID);
    }

    @Test
    void testResolveAGeneratedAgent() {
        AppCallableWorkflowResolverImpl appCallableWorkflowResolver = new AppCallableWorkflowResolverImpl(
            projectDeploymentService, projectDeploymentWorkflowService, projectOwnershipService, projectService,
            projectWorkflowService, workflowService);

        AppAgentResolverImpl appAgentResolver = new AppAgentResolverImpl(
            appCallableWorkflowResolver, projectService, projectWorkflowService);

        assertThat(
            appAgentResolver.resolve(
                WORKSPACE_ID, Environment.PRODUCTION, PROJECT_DEPLOYMENT_ID,
                new AgentNeed(PROJECT_UUID, WORKFLOW_UUID.toString(), null))).hasValueSatisfying(resolvedAgent -> {
                    assertThat(resolvedAgent.workflowId()).isEqualTo(WORKFLOW_ID);
                    assertThat(resolvedAgent.triggerName()).isEqualTo("workflowCall_1");
                    assertThat(resolvedAgent.label()).isEqualTo("Order agent");
                });
    }

    @Test
    void testReadAGeneratedAgent() {
        AppAgentAbilitiesReader appAgentAbilitiesReader = new AppAgentAbilitiesReader(
            aiAgentService, aiSkillService, clusterElementDefinitionService, componentDefinitionService,
            componentRuleService, componentRuleSettingsService, knowledgeBaseServiceProvider, projectService,
            projectWorkflowService, workflowService);

        AppAgentAbilitiesDTO abilities = appAgentAbilitiesReader.read(
            WORKSPACE_ID, WORKFLOW_ID, Source.DEPLOYED, project -> true);

        assertThat(abilities.state()).isEqualTo(State.AVAILABLE);
        assertThat(abilities.label()).isEqualTo("Order agent");
        assertThat(abilities.chatMemory()).isTrue();
        assertThat(abilities.notesAndSkillChangesOff()).isTrue();
        assertThat(abilities.tools())
            .extracting(Tool::kind, Tool::label, Tool::approval, Tool::viaAgent)
            .containsExactlyInAnyOrder(
                tuple(Kind.TOOL, "slack: sendMessage", Approval.NONE, null),
                tuple(Kind.TOOL, "stripe: createRefund", Approval.ASKS, null),
                tuple(Kind.AGENT, "Shipping agent", Approval.NONE, null),
                tuple(Kind.TOOL, "shippo: createLabel", Approval.NONE, "Shipping agent"));
    }

    private static List<AiAgentChannel> newChannels() {
        AiAgentChannel aiAgentChannel = new AiAgentChannel(1L, AiAgentChannelType.WORKFLOW_CALL);

        aiAgentChannel.setId(1L);
        aiAgentChannel.setPosition(0);
        aiAgentChannel.setNodeName("workflowCall_1");

        return List.of(aiAgentChannel);
    }

    private static AiAgent newAgent(long id, UUID uuid, String title) {
        AiAgent aiAgent = new AiAgent();

        aiAgent.setId(id);
        aiAgent.setName("agent-" + id);
        aiAgent.setTitle(title);
        aiAgent.setUuid(uuid);

        return aiAgent;
    }

    private static AiAgentElement newElement(long id, int position, String kind) {
        AiAgentElement aiAgentElement = new AiAgentElement(1L, kind);

        aiAgentElement.setId(id);
        aiAgentElement.setPosition(position);

        return aiAgentElement;
    }

    private static AiAgentElement newElement(long id, int position, String kind, long referenceId) {
        AiAgentElement aiAgentElement = newElement(id, position, kind);

        aiAgentElement.setReferenceId(referenceId);

        return aiAgentElement;
    }

    private static AiAgentElement newTool(
        long id, int position, String componentName, String actionName, boolean requiresApproval) {

        AiAgentElement aiAgentElement = newElement(id, position, AiAgentElement.KIND_TOOL);

        aiAgentElement.setParameters(
            Map.of(
                "componentName", componentName, "componentVersion", 1, "actionName", actionName,
                "requiresApproval", requiresApproval));

        return aiAgentElement;
    }

    private void stubAgent(String workflowId, UUID workflowUuid, AiAgent aiAgent, List<AiAgentElement> elements) {
        aiAgent.setProjectWorkflowUuid(workflowUuid);

        List<String> nodeNames = new ArrayList<>();

        for (AiAgentElement element : elements) {
            String prefix = AiAgentNodeNameUtils.getPrefix(element);

            if (prefix != null) {
                element.setNodeName(AiAgentNodeNameUtils.resolve(null, prefix, nodeNames));

                nodeNames.add(element.getNodeName());
            }
        }

        ResolvedAgentChannel resolvedAgentChannel = new ResolvedAgentChannel(
            AiAgentChannelType.WORKFLOW_CALL, "Workflow Call", null, null, "workflow/v1/newWorkflowCall",
            "workflow/v1/responseToWorkflowCall", false, Map.of("inputSchema", "{\"type\":\"object\"}"), Map.of(),
            Set.of("inputSchema"), Set.of("response"),
            new Binding(
                "conversationId", "message", "attachments", "response.message", null, null, Map.of(),
                Map.of("outputSchema", "{\"type\":\"object\"}"), null, null, null, null),
            null, null);

        String definition = AiAgentWorkflowUtils.generate(
            aiAgent, newChannels(), elements,
            referenceId -> new SubAgentRef("Shipping agent", null, HELPER_AGENT_UUID), null,
            channelType -> resolvedAgentChannel,
            (componentName, componentVersion, clusterElementName) -> ResolvedTool.UNRESOLVED);

        when(workflowService.fetchWorkflow(workflowId))
            .thenReturn(Optional.of(new Workflow(workflowId, definition, Format.JSON)));

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(
            PROJECT_ID, 1, workflowId, workflowUuid, ProjectWorkflowType.AI_AGENT);

        when(projectWorkflowService.fetchWorkflowProjectWorkflow(workflowId)).thenReturn(Optional.of(projectWorkflow));
        when(projectWorkflowService.fetchProjectWorkflow(PROJECT_ID, 1, workflowUuid.toString()))
            .thenReturn(Optional.of(projectWorkflow));
        when(projectWorkflowService.getLastPublishedWorkflowId(workflowUuid.toString())).thenReturn(workflowId);
        when(componentRuleService.getEnabledComponentRules(any(), any())).thenReturn(List.of());
    }
}
