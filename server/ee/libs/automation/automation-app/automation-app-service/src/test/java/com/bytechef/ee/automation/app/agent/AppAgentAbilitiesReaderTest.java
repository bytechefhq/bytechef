/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.ai.agent.domain.AiAgent;
import com.bytechef.automation.ai.agent.service.AiAgentService;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Approval;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Block;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Kind;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Source;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.State;
import com.bytechef.ee.automation.app.dto.AppAgentAbilitiesDTO.Tool;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RuleAction;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule.RulePhase;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleService;
import com.bytechef.ee.platform.component.rule.service.ComponentRuleSettingsService;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppAgentAbilitiesReaderTest {

    private static final UUID HELPER_AGENT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000021");
    private static final UUID HELPER_WORKFLOW_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000022");
    private static final long HELPER_PROJECT_ID = 8L;
    private static final String MCP_PERMISSIONS =
        "\"toolFilterType\": \"permissions\", \"readOnlyToolsPermission\": \"allow\", ";
    private static final UUID MAIN_AGENT_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000011");
    private static final UUID MAIN_WORKFLOW_UUID = UUID.fromString("0b0f3a3e-0000-4000-8000-000000000012");
    private static final long MAIN_PROJECT_ID = 7L;
    private static final String MEMORY = "\"chatMemory\": " + element("chatMemory_1", "chatMemory/v2/chatMemory", "");
    private static final String SLACK = element("slack_1", "slack/v1/sendMessage", "");
    private static final String STRIPE = element("stripe_1", "stripe/v1/createRefund", "");
    private static final String WORKFLOW_ID = "workflow-1";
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
    private KnowledgeBaseService knowledgeBaseService;

    @Mock
    private ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private WorkflowService workflowService;

    private AppAgentAbilitiesReader appAgentAbilitiesReader;

    @BeforeEach
    void beforeEach() {
        appAgentAbilitiesReader = new AppAgentAbilitiesReader(
            aiAgentService, aiSkillService, clusterElementDefinitionService, componentDefinitionService,
            componentRuleService, componentRuleSettingsService, knowledgeBaseServiceProvider, projectService,
            projectWorkflowService, workflowService);

        lenient()
            .when(knowledgeBaseServiceProvider.getIfAvailable())
            .thenReturn(knowledgeBaseService);
        lenient()
            .when(componentRuleSettingsService.getSettings(any()))
            .thenReturn(ComponentRuleSettings.DEFAULT);

        ProjectWorkflow projectWorkflow = new ProjectWorkflow(1L);

        projectWorkflow.setUuid(MAIN_WORKFLOW_UUID);

        lenient()
            .when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(projectWorkflow));
    }

    @Test
    void testToolOutsideOfAGate() {
        stubTitles("slack", "Slack", "sendMessage", "Send Message");
        stubTools(SLACK);

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities).isEqualTo(
            new AppAgentAbilitiesDTO(
                State.AVAILABLE, Source.DRAFT, "Helper", true, false, false, true,
                List.of(
                    new Tool(
                        Kind.TOOL, "Slack: Send Message", "slack", "sendMessage", Approval.NONE, Block.NEVER, null, 0,
                        State.AVAILABLE))));
    }

    @Test
    void testToolsInAGateAskFirst() {
        stubTools(gate(SLACK, STRIPE), element("brave_1", "brave/v1/webSearch", ""));

        assertThat(read().tools())
            .extracting(Tool::name, Tool::approval)
            .containsExactly(
                tuple("sendMessage", Approval.ASKS), tuple("createRefund", Approval.ASKS),
                tuple("webSearch", Approval.NONE));
    }

    @Test
    void testToolOfAComponentThatIsGoneIsListedByItsNames() {
        lenient()
            .when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), anyInt(), anyString()))
            .thenThrow(new IllegalArgumentException("no such component"));
        stubTools(SLACK);

        assertThat(read().tools())
            .extracting(Tool::label)
            .containsExactly("slack: sendMessage");
    }

    @Test
    void testWorkflowToolIsListed() {
        stubTools(element("workflow_1", "workflow/v1/callWorkflow", ""));

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::name)
            .containsExactly(tuple(Kind.TOOL, "callWorkflow"));
    }

    @Test
    void testToolsNestedInAnotherElementAreListed() {
        stubTools(
            """
                {"name": "other_1", "type": "other/v1/container", "parameters": {}, "clusterElements": {"tools": [%s]}} \
                """
                .formatted(SLACK));

        assertThat(read().tools())
            .extracting(Tool::name)
            .containsExactly("container", "sendMessage");
    }

    @ParameterizedTest
    @MethodSource("mcpElements")
    void testMcpServer(boolean gated, String parameters, Approval approval) {
        String mcpElement = element("mcpClient_1", "mcpClient/v1/mcpTools", parameters);

        stubTools(gated ? gate(mcpElement) : mcpElement);

        assertThat(read().tools()).containsExactly(
            new Tool(
                Kind.MCP_SERVER, "mcpClient_1", "mcpClient", "mcpTools", approval, Block.NEVER, null, 0,
                State.AVAILABLE));
    }

    static Stream<Arguments> mcpElements() {
        return Stream.of(
            Arguments.of(false, "", Approval.NONE), Arguments.of(true, "", Approval.ASKS),
            Arguments.of(true, MCP_PERMISSIONS + "\"writeToolsPermission\": \"ask\"", Approval.MAY_ASK),
            Arguments.of(false, MCP_PERMISSIONS + "\"writeToolsPermission\": \"allow\"", Approval.NONE));
    }

    @Test
    void testWebSearchOfTheModelIsListed() {
        stubDefinition(WORKFLOW_ID, "\"model\": " + element("m_1", "anthropic/v1/model", "\"webSearch\": true"));

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label, Tool::approval, Tool::block)
            .containsExactly(tuple(Kind.TOOL, "Web search by the model", Approval.NONE, Block.NEVER));

        verify(componentRuleService, never()).getEnabledComponentRules(anyString(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", "\"webSearch\": false"
    })
    void testModelWithoutWebSearch(String parameters) {
        stubDefinition(WORKFLOW_ID, "\"model\": " + element("m_1", "anthropic/v1/model", parameters));

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.state()).isEqualTo(State.AVAILABLE);
        assertThat(abilities.tools()).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("rules")
    void testRules(boolean gated, List<ComponentRule> componentRules, Approval approval, Block block) {
        stubRules("slack", componentRules);
        stubTools(gated ? gate(SLACK) : SLACK);

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.rulesRead()).isTrue();
        assertThat(abilities.tools())
            .extracting(Tool::approval, Tool::block)
            .containsExactly(tuple(approval, block));
    }

    static Stream<Arguments> rules() {
        ComponentRule approvalRule = rule(RuleAction.REQUIRE_APPROVAL, " True ");
        ComponentRule conditionalApprovalRule = rule(RuleAction.REQUIRE_APPROVAL, "amount > 5");
        ComponentRule strictRule = rule(RuleAction.REQUIRE_APPROVAL, "amount > 5");

        strictRule.setStrict(true);

        ComponentRule blockRule = rule(RuleAction.BLOCK, "true");
        ComponentRule conditionalBlockRule = rule(RuleAction.BLOCK, "amount > 5");
        ComponentRule workspaceRule = rule(RuleAction.REQUIRE_APPROVAL, "true");

        workspaceRule.setWorkspaceId(WORKSPACE_ID);

        ComponentRule afterRule = rule(RuleAction.BLOCK, "true");

        afterRule.setPhase(RulePhase.AFTER);

        ComponentRule otherToolRule = rule(RuleAction.BLOCK, "true");

        otherToolRule.setToolName("deleteMessage");

        ComponentRule everyToolRule = rule(RuleAction.REQUIRE_APPROVAL, "true");

        everyToolRule.setToolName(null);

        return Stream.of(
            Arguments.of(false, List.of(approvalRule), Approval.ASKS, Block.NEVER),
            Arguments.of(false, List.of(conditionalApprovalRule), Approval.MAY_ASK, Block.NEVER),
            Arguments.of(true, List.of(conditionalApprovalRule), Approval.ASKS, Block.NEVER),
            Arguments.of(false, List.of(strictRule), Approval.MAY_ASK, Block.NEVER),
            Arguments.of(false, List.of(blockRule), Approval.NONE, Block.ALWAYS),
            Arguments.of(false, List.of(approvalRule, blockRule), Approval.ASKS, Block.ALWAYS),
            Arguments.of(false, List.of(blockRule, conditionalBlockRule), Approval.NONE, Block.ALWAYS),
            Arguments.of(false, List.of(conditionalBlockRule), Approval.NONE, Block.MAY),
            Arguments.of(false, List.of(workspaceRule), Approval.ASKS, Block.NEVER),
            Arguments.of(false, List.of(afterRule), Approval.NONE, Block.NEVER),
            Arguments.of(false, List.of(rule(RuleAction.TAG, "true")), Approval.NONE, Block.NEVER),
            Arguments.of(false, List.of(otherToolRule), Approval.NONE, Block.NEVER),
            Arguments.of(false, List.of(everyToolRule), Approval.ASKS, Block.NEVER));
    }

    @Test
    void testRulesApplyToAnMcpServerAndToAnAgent() {
        stubRules("mcpClient", List.of(rule(RuleAction.REQUIRE_APPROVAL, "true", "mcpTools")));
        stubRules("workflow", List.of(rule(RuleAction.BLOCK, "true", "callAiAgent")));
        stubHelperAgent(true, WORKSPACE_ID);
        stubTools(element("mcpClient_1", "mcpClient/v1/mcpTools", ""), callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::approval, Tool::block)
            .containsExactly(
                tuple(Kind.MCP_SERVER, Approval.ASKS, Block.NEVER), tuple(Kind.AGENT, Approval.NONE, Block.ALWAYS));
    }

    @Test
    void testRulesDoNotCountInObserveMode() {
        stubRules("slack", List.of(rule(RuleAction.BLOCK, "true")));
        lenient()
            .when(componentRuleSettingsService.getSettings(WORKSPACE_ID))
            .thenReturn(new ComponentRuleSettings(true, 1));
        stubTools(SLACK);

        assertThat(read().tools())
            .extracting(Tool::block)
            .containsExactly(Block.NEVER);
    }

    @Test
    void testRulesThatCannotBeRead() {
        lenient()
            .when(componentRuleService.getEnabledComponentRules("slack", WORKSPACE_ID))
            .thenThrow(new IllegalStateException("no database"));
        stubTools(gate(SLACK), STRIPE);

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.rulesRead()).isFalse();
        assertThat(abilities.tools())
            .extracting(Tool::name, Tool::approval)
            .containsExactly(tuple("sendMessage", Approval.ASKS), tuple("createRefund", Approval.NONE));
    }

    @Test
    void testSkills() {
        AiSkill aiSkill = mock(AiSkill.class);

        lenient()
            .when(aiSkill.getName())
            .thenReturn("Refund policy");
        lenient()
            .when(aiSkillService.fetchAiSkill(10L))
            .thenReturn(Optional.of(aiSkill));
        lenient()
            .when(aiSkillService.fetchAiSkill(20L))
            .thenReturn(Optional.empty());
        stubTools(element("aiAgentUtils_1", "aiAgentUtils/v1/skillsTool", "\"skills\": [10, 20]"));

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label)
            .containsExactly(tuple(Kind.SKILL, "Refund policy"));
    }

    @Test
    void testKnowledgeBases() {
        KnowledgeBase knowledgeBase = mock(KnowledgeBase.class);

        lenient()
            .when(knowledgeBase.getName())
            .thenReturn("Manuals");
        lenient()
            .when(knowledgeBaseService.getKnowledgeBases(List.of(5L)))
            .thenReturn(List.of(knowledgeBase));
        stubDefinition(WORKFLOW_ID, "\"rag\": [" + rag(5) + ", " + rag(6) + "]");

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label)
            .containsExactly(tuple(Kind.KNOWLEDGE_BASE, "Manuals"), tuple(Kind.KNOWLEDGE_BASE, "Knowledge base"));
    }

    @Test
    void testKnowledgeBasesThatAreSwitchedOff() {
        lenient()
            .when(knowledgeBaseServiceProvider.getIfAvailable())
            .thenReturn(null);
        stubDefinition(WORKFLOW_ID, "\"rag\": [" + rag(5) + "]");

        assertThat(read().tools())
            .extracting(Tool::label)
            .containsExactly("Knowledge base");
    }

    @Test
    void testRequestApprovalAndQuestionsAreNotTools() {
        stubTools(
            element("approval_1", "approval/v1/requestApproval", ""),
            element("aiAgentUtils_1", "aiAgentUtils/v1/askUserQuestionTool", ""));

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.mayAskByItself()).isTrue();
        assertThat(abilities.notesAndSkillChangesOff()).isFalse();
        assertThat(abilities.tools()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "autoMemoryTool", "createAiSkill", "updateAiSkill", "deleteAiSkill", "appendFilesToAiSkill",
        "removeFileFromAiSkill"
    })
    void testNotesAndSkillChangesAreOff(String elementName) {
        stubTools(element("aiAgentUtils_1", "aiAgentUtils/v1/" + elementName, ""));

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.notesAndSkillChangesOff()).isTrue();
        assertThat(abilities.mayAskByItself()).isFalse();
        assertThat(abilities.tools()).isEmpty();
    }

    @Test
    void testNoChatMemory() {
        stubDefinition(WORKFLOW_ID, "\"tools\": []");

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.state()).isEqualTo(State.AVAILABLE);
        assertThat(abilities.chatMemory()).isFalse();
    }

    @Test
    void testPublishedDefinitionOfANestedAgentIsRead() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubDefinition("helper-published", "\"tools\": [" + gate(STRIPE) + "], " + MEMORY);
        stubTools(callAgent(HELPER_AGENT_UUID), SLACK);

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label, Tool::approval, Tool::viaAgent, Tool::depth, Tool::state)
            .containsExactly(
                tuple(Kind.AGENT, "Second", Approval.NONE, null, 0, State.AVAILABLE),
                tuple(Kind.TOOL, "stripe: createRefund", Approval.ASKS, "Second", 1, State.AVAILABLE),
                tuple(Kind.TOOL, "slack: sendMessage", Approval.NONE, null, 0, State.AVAILABLE));
    }

    @Test
    void testNestedAgentWithoutAPublishedVersion() {
        stubHelperAgent(false, WORKSPACE_ID);
        stubTools(callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::label, Tool::state)
            .containsExactly(tuple("Second", State.UNAVAILABLE));

        verify(projectWorkflowService, never()).getLastPublishedWorkflowId(anyString());
    }

    @Test
    void testNestedAgentOfAnotherWorkspace() {
        stubHelperAgent(true, 2L);
        stubTools(callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::label, Tool::state)
            .containsExactly(tuple("Agent", State.UNAVAILABLE));
    }

    @Test
    void testNestedAgentThatIsGone() {
        stubTools(callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label, Tool::state)
            .containsExactly(tuple(Kind.AGENT, "Agent", State.UNAVAILABLE));
    }

    @Test
    void testNestedAgentThatTheCallerCannotSee() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubDefinition("helper-published", "\"tools\": [" + STRIPE + "]");
        stubTools(callAgent(HELPER_AGENT_UUID));

        AppAgentAbilitiesDTO abilities = appAgentAbilitiesReader.read(
            WORKSPACE_ID, WORKFLOW_ID, Source.DRAFT, project -> project.getId() != HELPER_PROJECT_ID);

        assertThat(abilities.tools())
            .extracting(Tool::label, Tool::state)
            .containsExactly(tuple("Second", State.HIDDEN));
    }

    @Test
    void testAgentsThatCallEachOtherEnd() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubAgent(MAIN_AGENT_UUID, MAIN_WORKFLOW_UUID, "Helper", MAIN_PROJECT_ID, WORKSPACE_ID, "main-published");
        stubDefinition("helper-published", "\"tools\": [" + callAgent(MAIN_AGENT_UUID) + ", " + STRIPE + "]");
        stubTools(callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::label, Tool::viaAgent)
            .containsExactly(tuple("Second", null), tuple("Helper", "Second"), tuple("stripe: createRefund", "Second"));
    }

    @Test
    void testToolsOfAnAgentThatIsCalledTwiceAreListedOnce() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubDefinition("helper-published", "\"tools\": [" + STRIPE + "]");
        stubTools(callAgent(HELPER_AGENT_UUID), callAgent(HELPER_AGENT_UUID));

        assertThat(read().tools())
            .extracting(Tool::kind)
            .containsExactly(Kind.AGENT, Kind.TOOL, Kind.AGENT);
    }

    @Test
    void testRequestApprovalOfANestedAgent() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubDefinition(
            "helper-published",
            "\"tools\": [" + element("approval_1", "approval/v1/requestApproval", "") + "]");
        stubTools(callAgent(HELPER_AGENT_UUID));

        AppAgentAbilitiesDTO abilities = read();

        assertThat(abilities.mayAskByItself()).isTrue();
        assertThat(abilities.chatMemory()).isTrue();
    }

    @Test
    void testWorkflowWithoutAnAgent() {
        Workflow workflow = new Workflow(
            WORKFLOW_ID, "{\"label\": \"Helper\", \"tasks\": [{\"name\": \"var_1\", \"type\": \"var/v1/set\"}]}",
            Format.JSON);

        lenient()
            .when(workflowService.fetchWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(workflow));

        assertThat(read()).isEqualTo(AppAgentAbilitiesDTO.unavailable("Helper"));
    }

    @Test
    void testDefinitionThatCannotBeRead() {
        lenient()
            .when(workflowService.fetchWorkflow(WORKFLOW_ID))
            .thenThrow(new IllegalStateException("cannot be parsed"));

        assertThat(read()).isEqualTo(AppAgentAbilitiesDTO.unreadable(null));
    }

    @Test
    void testWorkflowThatIsGone() {
        assertThat(read()).isEqualTo(AppAgentAbilitiesDTO.unavailable(null));
    }

    @Test
    void testDefinitionOfANestedAgentThatCannotBeRead() {
        stubHelperAgent(true, WORKSPACE_ID);
        stubTools(callAgent(HELPER_AGENT_UUID));

        lenient()
            .when(workflowService.fetchWorkflow("helper-published"))
            .thenThrow(new IllegalStateException("cannot be parsed"));

        assertThat(read().tools())
            .extracting(Tool::label, Tool::state)
            .containsExactly(tuple("Second", State.UNREADABLE));
    }

    @Test
    void testUnknownElementsOfAnAgentAreListedByTheirNames() {
        stubDefinition(
            WORKFLOW_ID,
            "\"tools\": [" + SLACK + "], \"futureThings\": [" + element("future_1", "future/v1/act", "") + "], " +
                "\"guardrails\": [" + element("guardrails_1", "guardrails/v1/checkForViolations", "") + "], " +
                "\"typingIndicators\": [" + element("slack_2", "slack/v1/typing", "") + "], " + MEMORY);

        assertThat(read().tools())
            .extracting(Tool::kind, Tool::label)
            .containsExactly(
                tuple(Kind.TOOL, "slack: sendMessage"), tuple(Kind.TOOL, "future: act"));
    }

    @Test
    void testUnknownElementsOfAToolAreListed() {
        String subagents = """
            {"name": "utils_1", "type": "aiAgentUtils/v1/subagentTool", "parameters": {}, "clusterElements": { \
                "model": {"name": "openAi_1", "type": "openAi/v1/model", "parameters": {}}, \
                "subagent": [{"name": "utils_2", "type": "aiAgentUtils/v1/subagent", "parameters": {}, \
                    "clusterElements": {"tools": [%s]}}] \
            }} \
            """.formatted(SLACK);

        stubTools(gate(subagents));

        assertThat(read().tools())
            .extracting(Tool::name, Tool::approval)
            .containsExactly(
                tuple("subagentTool", Approval.ASKS), tuple("subagent", Approval.ASKS),
                tuple("sendMessage", Approval.ASKS));
    }

    private AppAgentAbilitiesDTO read() {
        Predicate<Project> everyProject = project -> true;

        return appAgentAbilitiesReader.read(WORKSPACE_ID, WORKFLOW_ID, Source.DRAFT, everyProject);
    }

    private void stubAgent(
        UUID uuid, UUID workflowUuid, String title, long projectId, long workspaceId,
        @Nullable String publishedWorkflowId) {

        AiAgent aiAgent = new AiAgent(projectId);

        aiAgent.setUuid(uuid);
        aiAgent.setProjectWorkflowUuid(workflowUuid);
        aiAgent.setTitle(title);

        lenient()
            .when(aiAgentService.fetchAgentByUuid(uuid))
            .thenReturn(Optional.of(aiAgent));
        lenient()
            .when(aiAgentService.getProjectId(aiAgent))
            .thenReturn(projectId);

        Project project = mock(Project.class);
        ProjectVersion publishedVersion = new ProjectVersion(1);

        publishedVersion.setStatus(Status.PUBLISHED);

        lenient()
            .when(project.getId())
            .thenReturn(projectId);
        lenient()
            .when(project.getWorkspaceId())
            .thenReturn(workspaceId);
        lenient()
            .when(project.getProjectVersions())
            .thenReturn(List.of(publishedVersion, new ProjectVersion(2)));
        lenient()
            .when(projectService.fetchProject(projectId))
            .thenReturn(Optional.of(project));
        lenient()
            .when(projectWorkflowService.fetchProjectWorkflow(projectId, 2, workflowUuid.toString()))
            .thenReturn(Optional.of(new ProjectWorkflow(2L)));

        if (publishedWorkflowId != null) {
            lenient()
                .when(projectWorkflowService.fetchProjectWorkflow(projectId, 1, workflowUuid.toString()))
                .thenReturn(Optional.of(new ProjectWorkflow(1L)));
            lenient()
                .when(projectWorkflowService.getLastPublishedWorkflowId(workflowUuid.toString()))
                .thenReturn(publishedWorkflowId);
        }
    }

    private void stubDefinition(String workflowId, String clusterElements) {
        String definition =
            """
                { \
                    "label": "Helper", \
                    "tasks": [ \
                        {"name": "branch_in", "type": "branch/v1", "parameters": {}}, \
                        { \
                            "name": "aiAgent_1", \
                            "type": "aiAgent/v1/streamChat", \
                            "parameters": {}, \
                            "clusterElements": {%s} \
                        } \
                    ] \
                } \
                """.formatted(clusterElements);

        Workflow workflow = new Workflow(workflowId, definition, Format.JSON);

        lenient()
            .when(workflowService.fetchWorkflow(workflowId))
            .thenReturn(Optional.of(workflow));
    }

    private void stubHelperAgent(boolean published, long workspaceId) {
        stubAgent(
            HELPER_AGENT_UUID, HELPER_WORKFLOW_UUID, "Second", HELPER_PROJECT_ID, workspaceId,
            published ? "helper-published" : null);
        stubDefinition("helper-published", "\"tools\": []");
    }

    private void stubRules(String componentName, List<ComponentRule> componentRules) {
        lenient()
            .when(componentRuleService.getEnabledComponentRules(eq(componentName), eq(WORKSPACE_ID)))
            .thenReturn(componentRules);
    }

    private void stubTitles(String componentName, String componentTitle, String name, String title) {
        ComponentDefinition componentDefinition = mock(ComponentDefinition.class);
        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        lenient()
            .when(componentDefinition.getTitle())
            .thenReturn(componentTitle);
        lenient()
            .when(clusterElementDefinition.getTitle())
            .thenReturn(title);
        lenient()
            .when(componentDefinitionService.fetchComponentDefinition(componentName, 1))
            .thenReturn(Optional.of(componentDefinition));
        lenient()
            .when(clusterElementDefinitionService.getClusterElementDefinition(componentName, 1, name))
            .thenReturn(clusterElementDefinition);
    }

    private void stubTools(String... elements) {
        stubDefinition(WORKFLOW_ID, "\"tools\": [" + String.join(", ", elements) + "], " + MEMORY);
    }

    private static String callAgent(UUID agentUuid) {
        return element("workflow_1", "workflow/v1/callAiAgent", "\"agentUuid\": \"" + agentUuid + "\"");
    }

    private static String element(String name, String type, String parameters) {
        return "{\"name\": \"%s\", \"type\": \"%s\", \"parameters\": {%s}}".formatted(name, type, parameters);
    }

    private static String gate(String... elements) {
        return """
            { \
                "name": "aiAgentUtils_9", \
                "type": "aiAgentUtils/v1/approvalToolGate", \
                "parameters": {"name": "Requires approval"}, \
                "clusterElements": { \
                    "tools": [%s], \
                    "approvalChannels": [{"name": "chat_1", "type": "chat/v1/chat", "parameters": {}}] \
                } \
            } \
            """.formatted(String.join(", ", elements));
    }

    private static String rag(long knowledgeBaseId) {
        return """
            { \
                "name": "questionAnswerRag_1", \
                "type": "questionAnswerRag/v1/rag", \
                "parameters": {"topK": 4}, \
                "clusterElements": { \
                    "vectorStore": { \
                        "name": "knowledgeBase_1", \
                        "type": "knowledgeBase/v1/vectorStore", \
                        "parameters": {"knowledgeBaseId": %s} \
                    } \
                } \
            } \
            """.formatted(knowledgeBaseId);
    }

    private static ComponentRule rule(RuleAction ruleAction, String condition) {
        return rule(ruleAction, condition, "sendMessage");
    }

    private static ComponentRule rule(RuleAction ruleAction, String condition, String toolName) {
        ComponentRule componentRule = new ComponentRule();

        componentRule.setComponentName("slack");
        componentRule.setCondition(condition);
        componentRule.setEnabled(true);
        componentRule.setPhase(RulePhase.BEFORE);
        componentRule.setRuleAction(ruleAction);
        componentRule.setToolName(toolName);

        return componentRule;
    }
}
