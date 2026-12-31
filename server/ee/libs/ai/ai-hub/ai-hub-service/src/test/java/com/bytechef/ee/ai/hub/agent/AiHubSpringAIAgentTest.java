/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.event.BaseEvent;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunStartedEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.tool.ToolApprovalDefaults;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.rule.BuildingRuleContext;
import com.bytechef.ai.tool.rule.BuildingRulePromptProvider;
import com.bytechef.ai.tool.rule.BuildingRuleToolCallbacks;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.progress.SubagentProgressEmitter;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkill;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.memory.AiHubMemoryToolCallbackProvider;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalType;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryService;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiHubSpringAIAgentTest {

    private static final String MEMORY_PROMPT = "## Long-term memory";

    private static final AiHubAppliedSkill PDF_REPORT_SKILL = new AiHubAppliedSkill(1L, "pdf-report", "Do X.", false);

    @Test
    void testToolContextIgnoresClientSuppliedWorkspaceIdWhenVerifiedKeyIsPresent() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = verifiedState();

        state.set("workspaceId", 999L);

        AgentToolInvocationContext invocationContext =
            AgentToolInvocationContext
                .fromToolContext(new ToolContext(aiHubSpringAIAgent.toolContext(createInput(state))));

        assertThat(invocationContext).isNotNull();
        assertThat(invocationContext.workspaceId()).isEqualTo(7L);
    }

    @Test
    void testToolContextCarriesTheGateKeysAndTheAgentMode() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .mode(Mode.BUILD)
            .build();

        State state = verifiedState();

        state.set("mode", "ASK");

        Map<String, Object> toolContext = aiHubSpringAIAgent.toolContext(createInput(state));

        AgentToolInvocationContext invocationContext =
            AgentToolInvocationContext.fromToolContext(new ToolContext(toolContext));

        assertThat(invocationContext).isNotNull();
        assertThat(invocationContext.conversationId()).isEqualTo("thread-1");
        assertThat(invocationContext.workspaceId()).isEqualTo(7L);
        assertThat(invocationContext.userId()).isEqualTo(10L);
        assertThat(invocationContext.tenantId()).isEqualTo("acme");
        assertThat(toolContext).containsEntry(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, "BUILD");
    }

    @Test
    void testToolContextCarriesTheSelectedEffortWithoutAModel() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = verifiedState();

        state.set(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY, "EXTRA");

        Map<String, Object> toolContext = aiHubSpringAIAgent.toolContext(createInput(state));

        assertThat(toolContext)
            .containsEntry(AgentToolInvocationContext.TOOL_CONTEXT_LLM_REASONING_EFFORT_KEY, "EXTRA")
            .doesNotContainKey(AgentToolInvocationContext.TOOL_CONTEXT_LLM_MODEL_KEY);
    }

    @Test
    void testOffersTheWebSearchToolsOfTheVerifiedEnvironmentUnderTheirOwnNames() throws AGUIException {
        WebSearchToolCallbacks webSearchToolCallbackProvider = mock(WebSearchToolCallbacks.class);
        ToolCallback braveWebSearchToolCallback = mock(ToolCallback.class);

        when(braveWebSearchToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("braveWebSearch")
                .description("Search the web")
                .inputSchema("{}")
                .build());
        when(webSearchToolCallbackProvider.getToolCallbacks(2)).thenReturn(List.of(braveWebSearchToolCallback));

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .webSearchToolCallbackProvider(webSearchToolCallbackProvider)
            .build();

        State state = verifiedState();

        state.set(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID, 2L);

        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(state)))
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("braveWebSearch");
        assertThat(aiHubSpringAIAgent.getUnwrappedToolCallbacks())
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .doesNotContain("braveWebSearch");
    }

    @Test
    void testGivesTheBuildingRulesAndTheirToolsToTheVerifiedUser() throws AGUIException {
        BuildingRulePromptProvider buildingRulePromptProvider = mock(BuildingRulePromptProvider.class);
        BuildingRuleToolCallbacks buildingRuleToolCallbacks = mock(BuildingRuleToolCallbacks.class);
        ToolCallback buildingRuleToolCallback = mock(ToolCallback.class);

        when(buildingRuleToolCallback.getToolDefinition()).thenReturn(
            ToolDefinition.builder()
                .name("getBuildingRules")
                .description("Read the rules")
                .inputSchema("{}")
                .build());
        when(buildingRulePromptProvider.fetchChatPrompt(new BuildingRuleContext("acme", 10L, 7L, null), true))
            .thenReturn(Optional.of("RULES 100%s"));
        when(buildingRuleToolCallbacks.getChatToolCallbacks()).thenReturn(List.of(buildingRuleToolCallback));

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .buildingRulePromptProvider(buildingRulePromptProvider)
            .buildingRuleToolCallbacks(buildingRuleToolCallbacks)
            .build();

        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(verifiedState())))
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactly("getBuildingRules");
        assertThat(systemMessage(aiHubSpringAIAgent, verifiedState())).contains("RULES 100%s");
        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(new State()))).isEmpty();
        assertThat(systemMessage(aiHubSpringAIAgent, new State())).doesNotContain("RULES");
    }

    @Test
    void testOffersNoWebSearchToolsWithoutAVerifiedEnvironment() throws AGUIException {
        WebSearchToolCallbacks webSearchToolCallbackProvider = mock(WebSearchToolCallbacks.class);

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .webSearchToolCallbackProvider(webSearchToolCallbackProvider)
            .build();

        State state = verifiedState();

        state.set("environmentId", 2L);

        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(state))).isEmpty();

        verifyNoInteractions(webSearchToolCallbackProvider);
    }

    @Test
    void testOffersTheMemoryToolsOfTheVerifiedUser() throws AGUIException {
        AiAutoMemoryService aiAutoMemoryService = mock(AiAutoMemoryService.class);

        when(aiAutoMemoryService.isAvailable()).thenReturn(true);

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .memoryToolCallbackProvider(new AiHubMemoryToolCallbackProvider(aiAutoMemoryService, MEMORY_PROMPT))
            .build();

        State state = verifiedState();

        state.set(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID, 2L);
        state.set("userId", 99L);

        List<ToolCallback> toolCallbacks = aiHubSpringAIAgent.additionalToolCallbacks(createInput(state));

        assertThat(toolCallbacks)
            .extracting(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .containsExactlyInAnyOrder(
                "MemoryView", "MemoryCreate", "MemoryStrReplace", "MemoryInsert", "MemoryDelete", "MemoryRename")
            .noneMatch(ToolApprovalDefaults::isGatedByPrefix);

        ToolCallback memoryViewToolCallback = toolCallbacks.stream()
            .filter(toolCallback -> "MemoryView".equals(
                toolCallback.getToolDefinition()
                    .name()))
            .findFirst()
            .orElseThrow();

        memoryViewToolCallback.call("{\"path\":\"MEMORY.md\"}", new ToolContext(Map.of()));

        verify(aiAutoMemoryService).list(
            new AiAutoMemoryOwner(7L, AiAutoMemoryPrincipalType.USER, 10L, Environment.PRODUCTION));

        assertThat(systemMessage(aiHubSpringAIAgent, state)).contains(MEMORY_PROMPT);
    }

    @Test
    void testOffersNoMemoryWithoutAVerifiedUserOrStorage() throws AGUIException {
        AiAutoMemoryService aiAutoMemoryService = mock(AiAutoMemoryService.class);

        when(aiAutoMemoryService.isAvailable()).thenReturn(true);

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .memoryToolCallbackProvider(new AiHubMemoryToolCallbackProvider(aiAutoMemoryService, MEMORY_PROMPT))
            .build();

        State state = verifiedState();

        state.set(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID, 2L);
        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, null);

        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(state))).isEmpty();
        assertThat(systemMessage(aiHubSpringAIAgent, state)).doesNotContain(MEMORY_PROMPT);

        when(aiAutoMemoryService.isAvailable()).thenReturn(false);

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 10L);

        assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(state))).isEmpty();
        assertThat(systemMessage(aiHubSpringAIAgent, state)).doesNotContain(MEMORY_PROMPT);
    }

    @Test
    void testAdvisorParamsCarryOnlyTheConversationIdWithoutAUserMessage() throws AGUIException {
        RunAgentInput input = new RunAgentInput(
            "thread", "run", verifiedState(), List.of(), List.of(), List.of(), null);

        assertThat(createAgent().advisorParams(input))
            .containsExactly(Map.entry(ChatMemory.CONVERSATION_ID, "thread"));
    }

    @Test
    void testAdvisorParamsCarryTheIdOfTheLastUserMessage() throws AGUIException {
        UserMessage earlierUserMessage = new UserMessage();

        earlierUserMessage.setId("earlier-message");
        earlierUserMessage.setContent("Bind a Slack connection");

        UserMessage userMessage = new UserMessage();

        userMessage.setId("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed");
        userMessage.setContent("Now rename it");

        RunAgentInput input = new RunAgentInput(
            "thread", "run", verifiedState(), List.<BaseMessage>of(earlierUserMessage, userMessage), List.of(),
            List.of(), null);

        assertThat(createAgent().advisorParams(input)).containsOnly(
            Map.entry(ChatMemory.CONVERSATION_ID, "thread"),
            Map.entry(AiHubSessionMemory.USER_MESSAGE_ID_PARAM, "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed"));
    }

    @Test
    void testAdvisorParamsCarryTheContextResourcesOfTheUserMessage() throws AGUIException {
        UserMessage userMessage = new UserMessage();

        userMessage.setId("1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed");
        userMessage.setContent("Rename this");

        State state = verifiedState();

        state.set(
            "currentTabs",
            List.of(
                Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring"),
                Map.of("id", "wf-2", "kind", "workflow")));

        RunAgentInput input = new RunAgentInput(
            "thread", "run", state, List.<BaseMessage>of(userMessage), List.of(), List.of(), null);

        assertThat(createAgent().advisorParams(input)).containsEntry(
            AiHubSessionMemory.USER_MESSAGE_RESOURCES_PARAM,
            List.of(Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring")));
    }

    @Test
    void testEndsTurnOnAwaitingAnswerAndAwaitingApproval() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        assertThat(
            aiHubSpringAIAgent.endsTurn(toolResponse("{\"kind\":\"ask-user-question\",\"awaitingAnswer\":true}")))
                .isTrue();
        assertThat(
            aiHubSpringAIAgent.endsTurn(toolResponse("{\"kind\":\"tool-approval-request\",\"awaitingApproval\":true}")))
                .isTrue();
        assertThat(aiHubSpringAIAgent.endsTurn(toolResponse("{\"awaitingAnswer\":false,\"awaitingApproval\":false}")))
            .isFalse();
        assertThat(aiHubSpringAIAgent.endsTurn(toolResponse("{\"result\":\"ok\"}"))).isFalse();
        assertThat(aiHubSpringAIAgent.endsTurn(toolResponse("awaitingApproval: true, not json"))).isFalse();
        assertThat(aiHubSpringAIAgent.endsTurn(toolResponse(null))).isFalse();
    }

    @Test
    void testSplitsTextAtToolCallsSoToolEventsStreamDuringTheTurn() throws AGUIException {
        assertThat(createAgent().splitsTextAtToolCalls()).isTrue();
    }

    @Test
    void testCreateSystemMessageIncludesActiveTabContext() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 7L);
        state.set("activeTab", Map.of("kind", "workflow", "id", "42", "name", "Leads Sync"));

        SystemMessage systemMessage = aiHubSpringAIAgent.createSystemMessage(state, new ArrayList<>());

        assertThat(systemMessage.getContent()).contains("Active Tab");
        assertThat(systemMessage.getContent()).contains("kind=workflow");
        assertThat(systemMessage.getContent()).contains("id=42");
        assertThat(systemMessage.getContent()).contains("name=Leads Sync");
    }

    @Test
    void testCreateSystemMessageLeavesServerKeysOutOfTheRenderedState() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 7L);
        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 3L);
        state.set(AiHubStateKeys.WORKSPACE_ID, 7L);

        SystemMessage systemMessage = aiHubSpringAIAgent.createSystemMessage(state, new ArrayList<>());

        assertThat(systemMessage.getContent()).contains("workspaceId: 7");
        assertThat(systemMessage.getContent()).doesNotContain(AiHubStateKeys.SERVER_KEY_PREFIX);
        assertThat(state.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)).isEqualTo(7L);
    }

    @Test
    void testCreateSystemMessageIncludesReferencedResourcesContext() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 7L);
        state.set(
            "referencedResources",
            List.of(
                Map.of("kind", "workflow", "id", "42", "name", "Leads Sync"),
                Map.of("kind", "project", "id", "7", "name", "Sales")));

        SystemMessage systemMessage = aiHubSpringAIAgent.createSystemMessage(state, new ArrayList<>());

        assertThat(systemMessage.getContent()).contains("Referenced Resources");
        assertThat(systemMessage.getContent()).contains("kind=workflow");
        assertThat(systemMessage.getContent()).contains("name=Leads Sync");
        assertThat(systemMessage.getContent()).contains("kind=project");
        assertThat(systemMessage.getContent()).contains("name=Sales");
    }

    @Test
    void testCreateSystemMessageOmitsActiveTabAndReferencedResourcesWhenMissing() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 7L);
        state.set("activeFileId", "42");
        state.set("currentTabs", List.of(Map.of("fileId", "42", "name", "spec.md", "viewMode", "preview")));

        SystemMessage systemMessage = aiHubSpringAIAgent.createSystemMessage(state, new ArrayList<>());

        assertThat(systemMessage.getContent()).doesNotContain("Active Tab");
        assertThat(systemMessage.getContent()).doesNotContain("Referenced Resources");
        assertThat(systemMessage.getContent()).doesNotContain("Active File");
        assertThat(systemMessage.getContent()).doesNotContain("Open Tabs");
    }

    @Test
    void testRunResolvesSelectedSkillsIntoServerState() throws AGUIException {
        AiHubAppliedSkillResolver aiHubAppliedSkillResolver = mock(AiHubAppliedSkillResolver.class);
        List<AiHubAppliedSkill> appliedSkills = List.of(PDF_REPORT_SKILL);

        when(aiHubAppliedSkillResolver.resolve(List.of(1L, 2L), 7L)).thenReturn(appliedSkills);

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .appliedSkillResolver(aiHubAppliedSkillResolver)
            .build();

        State state = verifiedState();

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 7L);
        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1", "x", "2"));

        aiHubSpringAIAgent.run(createInput(state), new AgentSubscriber() {});

        verify(aiHubAppliedSkillResolver).resolve(List.of(1L, 2L), 7L);

        assertThat(state.get(AiHubStateKeys.APPLIED_SKILLS)).isEqualTo(appliedSkills);
    }

    @Test
    void testApplySelectedSkillsEmitsEmptyEventWhenNoResolverIsConfigured() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        State state = verifiedState();

        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 7L);
        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1"));

        CustomEvent customEvent = aiHubSpringAIAgent.applySelectedSkills(state);

        assertThat(customEvent).isNotNull();
        assertThat(customEvent.getName()).isEqualTo("ai-hub-applied-skills");
        assertThat(customEvent.getValue()).isEqualTo(Map.of("skills", List.of()));
    }

    @Test
    void testSystemMessageIncludesAppliedSkillInstructions() throws AGUIException {
        State state = verifiedState();

        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1"));
        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

        String systemMessage = systemMessage(createAgent(), state);

        assertThat(systemMessage)
            .contains("pdf-report")
            .contains("Do X.")
            .doesNotContain(AiHubStateKeys.SELECTED_SKILL_IDS_KEY)
            .doesNotContain("readAppliedSkillFile")
            .doesNotContain("could not be applied");
    }

    @Test
    void testSystemMessagePointsTruncatedSkillAtFileTool() throws AGUIException {
        State state = verifiedState();

        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1"));
        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(new AiHubAppliedSkill(1L, "pdf-report", "Do X.", true)));

        assertThat(systemMessage(createAgent(), state)).contains("readAppliedSkillFile");
    }

    @Test
    void testSystemMessageNamesSkippedSkills() throws AGUIException {
        State state = verifiedState();

        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1", "2"));
        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

        assertThat(systemMessage(createAgent(), state))
            .contains("Skill 2 could not be applied; tell the user.")
            .doesNotContain("Skill 1 could not be applied");
    }

    @Test
    void testReferencedResourcesIncludeAppliedSkills() {
        State state = verifiedState();

        state.set("currentTabs", List.of(Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring")));
        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1", "2"));
        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

        assertThat(AiHubSpringAIAgent.referencedResources(state)).containsExactly(
            Map.of("id", "wf-1", "kind", "workflow", "name", "Lead Scoring"),
            Map.of("id", "1", "kind", "skill", "name", "pdf-report"));
    }

    @Test
    void testToolContextOfARunCarriesAProgressEmitterOnTopOfTheInputKeys() throws AGUIException {
        AiHubSpringAIAgent aiHubSpringAIAgent = createAgent();

        RunAgentInput input = createInput(verifiedState());

        Map<String, Object> toolContext = aiHubSpringAIAgent.toolContext(input, new AgentSubscriber() {});

        assertThat(toolContext).containsAllEntriesOf(aiHubSpringAIAgent.toolContext(input));
        assertThat(SubagentProgressEmitter.fetch(new ToolContext(toolContext))).isNotNull();
        assertThat(SubagentProgressEmitter.fetch(new ToolContext(aiHubSpringAIAgent.toolContext(input)))).isNull();
    }

    @Test
    void testToolContextCarriesAppliedSkillIds() throws AGUIException {
        State state = verifiedState();

        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

        assertThat(createAgent().toolContext(createInput(state)))
            .containsEntry(AiHubSpringAIAgent.TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY, List.of(1L));
    }

    @Test
    void testFileToolOfferedOnlyWithAppliedSkills() throws AGUIException {
        for (Mode mode : List.of(Mode.ASK, Mode.BUILD)) {
            AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
                .appliedSkillResolver(mock(AiHubAppliedSkillResolver.class))
                .mode(mode)
                .build();

            State withSkills = verifiedState();

            withSkills.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

            assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(withSkills)))
                .extracting(toolCallback -> toolCallback.getToolDefinition()
                    .name())
                .containsExactly("readAppliedSkillFile");

            assertThat(aiHubSpringAIAgent.additionalToolCallbacks(createInput(verifiedState()))).isEmpty();
        }
    }

    @Test
    void testFileToolNotOfferedWithoutResolver() throws AGUIException {
        State state = verifiedState();

        state.set(AiHubStateKeys.APPLIED_SKILLS, List.of(PDF_REPORT_SKILL));

        assertThat(createAgent().additionalToolCallbacks(createInput(state))).isEmpty();
    }

    @Test
    void testAppliedSkillsEventFollowsRunStarted() throws AGUIException {
        AiHubAppliedSkillResolver aiHubAppliedSkillResolver = mock(AiHubAppliedSkillResolver.class);

        when(aiHubAppliedSkillResolver.resolve(List.of(1L), 10L)).thenReturn(List.of(PDF_REPORT_SKILL));

        AiHubSpringAIAgent aiHubSpringAIAgent = createAgentBuilder()
            .appliedSkillResolver(aiHubAppliedSkillResolver)
            .build();

        State state = verifiedState();

        state.set(AiHubStateKeys.SELECTED_SKILL_IDS_KEY, List.of("1"));

        List<BaseEvent> events = runAndCaptureEvents(aiHubSpringAIAgent, state);

        assertThat(events.get(0)).isInstanceOf(RunStartedEvent.class);
        assertThat(events.get(1)).isInstanceOfSatisfying(CustomEvent.class, customEvent -> {
            assertThat(customEvent.getName()).isEqualTo(AiHubSpringAIAgent.APPLIED_SKILLS_EVENT_NAME);
            assertThat(customEvent.getValue())
                .isEqualTo(Map.of("skills", List.of(Map.of("id", "1", "name", "pdf-report"))));
        });

        assertThat(runAndCaptureEvents(aiHubSpringAIAgent, verifiedState()))
            .noneMatch(event -> event instanceof CustomEvent);
    }

    private static List<BaseEvent> runAndCaptureEvents(AiHubSpringAIAgent aiHubSpringAIAgent, State state) {
        List<BaseEvent> events = new ArrayList<>();

        aiHubSpringAIAgent.run(createInput(state), new AgentSubscriber() {

            @Override
            public void onEvent(BaseEvent event) {
                events.add(event);
            }
        });

        return events;
    }

    private static String systemMessage(AiHubSpringAIAgent aiHubSpringAIAgent, State state) {
        SystemMessage systemMessage = aiHubSpringAIAgent.createSystemMessage(state, new ArrayList<>());

        return systemMessage.getContent();
    }

    private static State verifiedState() {
        State state = new State();

        state.set(AiHubStateKeys.VERIFIED_WORKSPACE_ID, 7L);
        state.set(AiHubStateKeys.AUTHENTICATED_USER_ID, 10L);
        state.set(AiHubStateKeys.VERIFIED_THREAD_ID, "thread-1");
        state.set(AiHubStateKeys.VERIFIED_TENANT_ID, "acme");

        return state;
    }

    private static RunAgentInput createInput(State state) {
        UserMessage userMessage = new UserMessage();

        userMessage.setContent("Draft a spec");

        return new RunAgentInput(
            "thread", "run", state, List.of((BaseMessage) userMessage), List.of(), List.of(), null);
    }

    private static ToolResponseMessage.ToolResponse toolResponse(String responseData) {
        return new ToolResponseMessage.ToolResponse("call-1", "someTool", responseData);
    }

    private static AiHubSpringAIAgent createAgent() throws AGUIException {
        return createAgentBuilder().build();
    }

    private static AiHubSpringAIAgent.Builder createAgentBuilder() {
        return AiHubSpringAIAgent.builder()
            .agentId("ai_hub")
            .chatModel((ChatModel) (prompt -> null))
            .systemMessage("test")
            .state(new State())
            .mode(Mode.ASK)
            .chatClientResolver(mock(AiHubChatClientResolver.class))
            .securityContextRehydrator(mock(SecurityContextRehydrator.class))
            .approvalGate(mock(AiHubApprovalGate.class));
    }
}
