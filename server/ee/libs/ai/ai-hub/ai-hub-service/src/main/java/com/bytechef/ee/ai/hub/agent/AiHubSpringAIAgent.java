/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.agent;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentInput;
import com.agui.core.context.Context;
import com.agui.core.event.BaseEvent;
import com.agui.core.event.CustomEvent;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.event.RunStartedEvent;
import com.agui.core.exception.AGUIException;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.Role;
import com.agui.core.message.SystemMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.EventFactory;
import com.agui.server.LocalAgent;
import com.agui.spring.ai.AgUiToolCallListener;
import com.agui.spring.ai.SpringAIAgent;
import com.bytechef.ai.agent.AgentRunErrorCode;
import com.bytechef.ai.agent.tool.AgentTypeRegistry;
import com.bytechef.ai.agent.tool.CurrentAgentContext;
import com.bytechef.ai.copilot.util.Mode;
import com.bytechef.ai.copilot.util.UserMessageGuardrails;
import com.bytechef.ai.tool.WebSearchToolCallbacks;
import com.bytechef.ai.tool.advisor.TokenUsageLoggerAdvisor;
import com.bytechef.ai.tool.advisor.ToolCallBudget;
import com.bytechef.ai.tool.context.AgentToolInvocationContext;
import com.bytechef.ai.tool.context.ScopedToolContextKeys;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.commons.util.NumberUtils;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.ee.ai.hub.advisor.EmptyToolFollowUpAdvisor;
import com.bytechef.ee.ai.hub.advisor.NonEmptyMessagesAdvisor;
import com.bytechef.ee.ai.hub.memory.AiHubSessionMemory;
import com.bytechef.ee.ai.hub.progress.SubagentProgressEmitter;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkill;
import com.bytechef.ee.ai.hub.skill.AiHubAppliedSkillResolver;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGate;
import com.bytechef.ee.ai.hub.tool.AiHubApprovalGateToolCallback;
import com.bytechef.ee.ai.hub.tool.AiHubToolCallbackWrappers;
import com.bytechef.ee.ai.hub.tool.NonEmptyToolCallback;
import com.bytechef.ee.ai.hub.tool.ReadAppliedSkillFileToolCallback;
import com.bytechef.ee.ai.hub.tool.UserRequestForwardingToolCallback;
import com.bytechef.ee.ai.hub.tool.memory.AiHubMemoryToolCallbackProvider;
import com.bytechef.ee.ai.hub.util.AiHubStateKeys;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryOwner;
import com.bytechef.platform.ai.auto.memory.AiAutoMemoryPrincipalType;
import com.bytechef.platform.ai.guardrails.RunGuardrails;
import com.bytechef.platform.ai.guardrails.WorkspaceGuardrailsProvider;
import com.bytechef.platform.ai.guardrails.exception.GuardrailsException;
import com.bytechef.platform.ai.llm.ReasoningEffort;
import com.bytechef.platform.ai.tool.RehydrateContextToolCallback;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.configuration.context.EnvironmentContext;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class AiHubSpringAIAgent extends SpringAIAgent {

    public static final String APPLIED_SKILLS_EVENT_NAME = "ai-hub-applied-skills";

    public static final String TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY =
        ReadAppliedSkillFileToolCallback.TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY;

    private static final Logger log = LoggerFactory.getLogger(AiHubSpringAIAgent.class);

    private static final String ADDITIONAL_RULES =
        """
            ## Additional Rules

            - The assistant must not produce visual representations of any kind, including diagrams, charts, UI sketches, images, or pseudo-visuals.
            """;

    private static final String AWAITING_ANSWER_KEY = "awaitingAnswer";
    private static final String AWAITING_APPROVAL_KEY = "awaitingApproval";

    private final @Nullable AiHubAppliedSkillResolver aiHubAppliedSkillResolver;
    private final AiHubChatClientResolver aiHubChatClientResolver;
    private final @Nullable AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider;
    private final Mode mode;
    private final Map<AgentSubscriber, CustomEvent> pendingAppliedSkillsEvents = new ConcurrentHashMap<>();
    private final List<ToolCallback> unwrappedToolCallbacks;
    private final SecurityContextRehydrator securityContextRehydrator;
    private final List<ToolCallback> toolCallbacks;
    private final @Nullable WebSearchToolCallbacks webSearchToolCallbackProvider;
    private final List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders;

    @SuppressFBWarnings("CT_CONSTRUCTOR_THROW")
    protected AiHubSpringAIAgent(final Builder builder) throws AGUIException {
        super(builder);

        this.aiHubAppliedSkillResolver = builder.aiHubAppliedSkillResolver;
        this.aiHubChatClientResolver = Objects.requireNonNull(builder.aiHubChatClientResolver, "chatClientResolver");
        this.aiHubMemoryToolCallbackProvider = builder.aiHubMemoryToolCallbackProvider;
        this.mode = Objects.requireNonNull(builder.mode, "mode");
        this.unwrappedToolCallbacks = List.copyOf(builder.pendingToolCallbacks);
        this.securityContextRehydrator =
            Objects.requireNonNull(builder.securityContextRehydrator, "securityContextRehydrator");
        this.toolCallbacks = List.copyOf(builder.wrappedToolCallbacks);
        this.webSearchToolCallbackProvider = builder.webSearchToolCallbackProvider;
        this.workspaceGuardrailsProviders = builder.workspaceGuardrailsProviders;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Mode getMode() {
        return mode;
    }

    public List<ToolCallback> getToolCallbacks() {
        return toolCallbacks;
    }

    public List<ToolCallback> getUnwrappedToolCallbacks() {
        return unwrappedToolCallbacks;
    }

    @Override
    protected List<ToolCallback> additionalToolCallbacks(RunAgentInput input) {
        List<ToolCallback> additionalToolCallbacks = new ArrayList<>(super.additionalToolCallbacks(input));

        Integer environmentOrdinal = environmentOrdinal(input.state());

        if (webSearchToolCallbackProvider != null && environmentOrdinal != null) {
            additionalToolCallbacks.addAll(
                wrapToolCallbacks(webSearchToolCallbackProvider.getToolCallbacks(environmentOrdinal)));
        }

        AiAutoMemoryOwner memoryOwner = memoryOwner(input.state());

        if (aiHubMemoryToolCallbackProvider != null && memoryOwner != null) {
            additionalToolCallbacks.addAll(
                wrapToolCallbacks(aiHubMemoryToolCallbackProvider.getToolCallbacks(memoryOwner)));
        }

        if (aiHubAppliedSkillResolver != null && !appliedSkills(input.state()).isEmpty()) {
            additionalToolCallbacks.addAll(
                wrapToolCallbacks(List.of(new ReadAppliedSkillFileToolCallback(aiHubAppliedSkillResolver))));
        }

        return additionalToolCallbacks;
    }

    private List<ToolCallback> wrapToolCallbacks(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> RehydrateContextToolCallback.wrap(
                NonEmptyToolCallback.wrap(toolCallback), securityContextRehydrator))
            .toList();
    }

    @Override
    protected void run(RunAgentInput input, AgentSubscriber subscriber) {
        State state = input.state();

        String tenantId = state == null ? null : StringUtils.asString(state.get(AiHubStateKeys.VERIFIED_TENANT_ID));

        if (tenantId == null || tenantId.isBlank()) {
            log.error(
                "{}: run state carries no '{}'; refusing to run the agent on the ambient tenant", getAgentId(),
                AiHubStateKeys.VERIFIED_TENANT_ID);

            RunErrorEvent runErrorEvent =
                EventFactory.runErrorEvent("The AI Hub run carries no tenant, so it cannot run.");

            try {
                emitEvent(runErrorEvent, subscriber);
            } finally {
                subscriber.onRunFinalized(new AgentSubscriberParams(input.messages(), state, this, input));
            }

            return;
        }

        String previousTenantId = TenantContext.getCurrentTenantId();

        TenantContext.setCurrentTenantId(tenantId);

        try {
            runWithEnvironment(input, subscriber);
        } finally {
            TenantContext.setCurrentTenantId(previousTenantId);
        }
    }

    private void runWithEnvironment(RunAgentInput input, AgentSubscriber subscriber) {
        Integer environmentOrdinal = environmentOrdinal(input.state());

        Environment previousEnvironment = EnvironmentContext.fetchCurrentEnvironment();

        if (environmentOrdinal != null) {
            EnvironmentContext.set(environmentOrdinal);
        }

        try {
            CustomEvent appliedSkillsEvent = applySelectedSkills(input.state());

            if (appliedSkillsEvent != null) {
                pendingAppliedSkillsEvents.put(subscriber, appliedSkillsEvent);
            }

            AiUsageContextHolder.runWith(
                createAiUsageContext(input.state()),
                () -> CurrentAgentContext.runWith(
                    AgentTypeRegistry.fromKey(getAgentId()), null, () -> runChecked(input, subscriber)));
        } finally {
            pendingAppliedSkillsEvents.remove(subscriber);

            if (environmentOrdinal != null) {
                if (previousEnvironment == null) {
                    EnvironmentContext.clear();
                } else {
                    EnvironmentContext.set(previousEnvironment);
                }
            }
        }
    }

    @Nullable
    CustomEvent applySelectedSkills(@Nullable State state) {
        if (state == null) {
            return null;
        }

        List<Long> selectedSkillIds = selectedSkillIds(state);

        if (selectedSkillIds.isEmpty()) {
            return null;
        }

        List<AiHubAppliedSkill> appliedSkills = List.of();

        if (aiHubAppliedSkillResolver != null) {
            try {
                appliedSkills = aiHubAppliedSkillResolver.resolve(
                    selectedSkillIds, NumberUtils.asLong(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID)));
            } catch (RuntimeException exception) {
                log.warn("{}: could not resolve the skills {} applied to the turn", getAgentId(), selectedSkillIds,
                    exception);
            }
        }

        state.set(AiHubStateKeys.APPLIED_SKILLS, appliedSkills);

        List<Map<String, String>> appliedSkillSummaries = appliedSkills.stream()
            .map(appliedSkill -> Map.of("id", String.valueOf(appliedSkill.id()), "name", appliedSkill.name()))
            .toList();

        return new CustomEvent(APPLIED_SKILLS_EVENT_NAME, Map.of("skills", appliedSkillSummaries));
    }

    @Override
    protected void emitEvent(BaseEvent event, AgentSubscriber subscriber) {
        super.emitEvent(event, subscriber);

        if (event instanceof RunStartedEvent) {
            CustomEvent appliedSkillsEvent = pendingAppliedSkillsEvents.remove(subscriber);

            if (appliedSkillsEvent != null) {
                super.emitEvent(appliedSkillsEvent, subscriber);
            }
        }
    }

    static List<AiHubAppliedSkill> appliedSkills(@Nullable State state) {
        if (state == null || !(state.get(AiHubStateKeys.APPLIED_SKILLS) instanceof List<?> appliedSkillValues)) {
            return List.of();
        }

        List<AiHubAppliedSkill> appliedSkills = new ArrayList<>();

        for (Object appliedSkillValue : appliedSkillValues) {
            if (appliedSkillValue instanceof AiHubAppliedSkill appliedSkill) {
                appliedSkills.add(appliedSkill);
            }
        }

        return appliedSkills;
    }

    private static List<Long> selectedSkillIds(@Nullable State state) {
        if (state == null
            || !(state.get(AiHubStateKeys.SELECTED_SKILL_IDS_KEY) instanceof List<?> selectedSkillIdValues)) {

            return List.of();
        }

        Set<Long> selectedSkillIds = new LinkedHashSet<>();

        for (Object selectedSkillIdValue : selectedSkillIdValues) {
            Long selectedSkillId = parseSkillId(selectedSkillIdValue);

            if (selectedSkillId != null && selectedSkillId > 0) {
                selectedSkillIds.add(selectedSkillId);
            }
        }

        return List.copyOf(selectedSkillIds);
    }

    private static @Nullable Long parseSkillId(@Nullable Object skillIdValue) {
        if (skillIdValue instanceof Long longValue) {
            return longValue;
        }

        if (skillIdValue instanceof Integer integerValue) {
            return integerValue.longValue();
        }

        if (skillIdValue instanceof String skillIdString) {
            try {
                return Long.parseLong(skillIdString.trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }

        return null;
    }

    private RunAgentInput checkInput(RunAgentInput input) {
        State state = input.state();

        if (state != null && Boolean.TRUE.equals(state.get(AiHubStateKeys.CONTINUATION))) {
            return input;
        }

        return UserMessageGuardrails.check(input, workspaceGuardrailsProviders);
    }

    private void runChecked(RunAgentInput input, AgentSubscriber subscriber) {
        RunAgentInput checkedInput;

        try {
            checkedInput = checkInput(input);
        } catch (GuardrailsException exception) {
            log.warn("{}: the workspace guardrails stopped run {}", getAgentId(), input.runId());

            RunErrorEvent runErrorEvent = EventFactory.runErrorEvent(runErrorMessage(input, exception));

            try {
                emitEvent(runErrorEvent, subscriber);
            } finally {
                subscriber.onRunFinalized(new AgentSubscriberParams(input.messages(), input.state(), this, input));
            }

            return;
        }

        if (subscriber instanceof TurnAcceptedSubscriber turnAcceptedSubscriber) {
            turnAcceptedSubscriber.onTurnAccepted();
        }

        super.run(checkedInput, subscriber);
    }

    private AiUsageContext createAiUsageContext(State state) {
        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.AI_HUB);

        return builder.agentId(getAgentId())
            .conversationId(StringUtils.asString(state.get(AiHubStateKeys.VERIFIED_THREAD_ID)))
            .userId(NumberUtils.asLong(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID)))
            .workspaceId(NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID)))
            .build();
    }

    private static @Nullable AiAutoMemoryOwner memoryOwner(@Nullable State state) {
        Integer environmentOrdinal = environmentOrdinal(state);

        if (state == null || environmentOrdinal == null) {
            return null;
        }

        Long workspaceId = NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID));
        Long userId = NumberUtils.asLong(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID));

        if (workspaceId == null || workspaceId <= 0 || userId == null || userId <= 0) {
            return null;
        }

        return new AiAutoMemoryOwner(
            workspaceId, AiAutoMemoryPrincipalType.USER, userId, Environment.values()[environmentOrdinal]);
    }

    private static @Nullable Integer environmentOrdinal(@Nullable State state) {
        Long environmentId =
            state == null ? null : NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID));

        if (environmentId == null || environmentId < 0 || environmentId >= Environment.values().length) {
            return null;
        }

        return environmentId.intValue();
    }

    @Override
    protected Map<String, Object> advisorParams(RunAgentInput input) {
        Map<String, Object> advisorParams = new HashMap<>();

        String threadId = input.threadId();

        if (threadId != null && !threadId.isBlank()) {
            advisorParams.put(ChatMemory.CONVERSATION_ID, threadId);
        }

        String userMessageId = lastUserMessageId(input.messages());

        if (userMessageId != null && !userMessageId.isBlank()) {
            advisorParams.put(AiHubSessionMemory.USER_MESSAGE_ID_PARAM, userMessageId);

            List<Map<String, String>> referencedResources = referencedResources(input.state());

            if (!referencedResources.isEmpty()) {
                advisorParams.put(AiHubSessionMemory.USER_MESSAGE_RESOURCES_PARAM, referencedResources);
            }
        }

        Integer environmentOrdinal = environmentOrdinal(input.state());

        if (environmentOrdinal != null) {
            advisorParams.put(AiHubStateKeys.ENVIRONMENT_ID, environmentOrdinal.longValue());
        }

        return advisorParams;
    }

    static List<Map<String, String>> referencedResources(@Nullable State state) {
        if (state == null) {
            return List.of();
        }

        List<Map<String, String>> referencedResources = new ArrayList<>();

        if (state.get("currentTabs") instanceof List<?> currentTabs) {
            for (Object currentTab : currentTabs) {
                if (currentTab instanceof Map<?, ?> tabMap) {
                    String id = StringUtils.asString(tabMap.get("id"));
                    String kind = StringUtils.asString(tabMap.get("kind"));
                    String name = StringUtils.asString(tabMap.get("name"));

                    if (id != null && kind != null && name != null) {
                        referencedResources.add(Map.of("id", id, "kind", kind, "name", name));
                    }
                }
            }
        }

        for (AiHubAppliedSkill appliedSkill : appliedSkills(state)) {
            referencedResources.add(
                Map.of("id", String.valueOf(appliedSkill.id()), "kind", "skill", "name", appliedSkill.name()));
        }

        return referencedResources;
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input) {
        State state = input.state();

        if (state == null) {
            return Map.of(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, mode.name());
        }

        Long workspaceId = NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_WORKSPACE_ID));
        Long environmentId = NumberUtils.asLong(state.get(AiHubStateKeys.VERIFIED_ENVIRONMENT_ID));
        SelectedLlm selectedLlm = resolveSelectedLlm(state);

        AgentToolInvocationContext agentToolInvocationContext = AgentToolInvocationContext.builder()
            .workspaceId(workspaceId)
            .userId(NumberUtils.asLong(state.get(AiHubStateKeys.AUTHENTICATED_USER_ID)))
            .environmentId(environmentId)
            .conversationId(StringUtils.asString(state.get(AiHubStateKeys.VERIFIED_THREAD_ID)))
            .tenantId(StringUtils.asString(state.get(AiHubStateKeys.VERIFIED_TENANT_ID)))
            .llmProvider(selectedLlm == null ? null : selectedLlm.provider())
            .llmModel(selectedLlm == null ? null : selectedLlm.model())
            .llmReasoningEffort(resolveSelectedReasoningEffort(state))
            .build();

        Map<String, Object> toolContext = new HashMap<>(agentToolInvocationContext.toToolContext());

        if (workspaceId != null) {
            toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_WORKSPACE_ID_KEY, workspaceId);
        }

        if (environmentId != null) {
            toolContext.put(ScopedToolContextKeys.TOOL_CONTEXT_ENVIRONMENT_ID_KEY, environmentId);
        }

        toolContext.put(AiHubApprovalGateToolCallback.TOOL_CONTEXT_MODE_KEY, mode.name());

        List<Long> appliedSkillIds = appliedSkills(state).stream()
            .map(AiHubAppliedSkill::id)
            .toList();

        if (!appliedSkillIds.isEmpty()) {
            toolContext.put(TOOL_CONTEXT_APPLIED_SKILL_IDS_KEY, appliedSkillIds);
        }

        String lastUserPrompt = lastUserPrompt(input.messages());

        if (lastUserPrompt != null) {
            toolContext.put(UserRequestForwardingToolCallback.TOOL_CONTEXT_LAST_USER_PROMPT_KEY, lastUserPrompt);
        }

        return toolContext;
    }

    @Override
    protected Map<String, Object> toolContext(RunAgentInput input, AgentSubscriber subscriber) {
        Map<String, Object> toolContext = new HashMap<>(toolContext(input));

        toolContext.put(SubagentProgressEmitter.TOOL_CONTEXT_KEY, new SubagentProgressEmitter(subscriber));

        return toolContext;
    }

    @Override
    protected ToolCallingManager toolCallingManager() {
        return ToolCallBudget.toolCallingManager();
    }

    @Override
    protected boolean endsTurn(ToolResponseMessage.ToolResponse toolResponse) {
        return isTurnEnding(toolResponse);
    }

    public static boolean isTurnEnding(ToolResponseMessage.ToolResponse toolResponse) {
        String responseData = toolResponse.responseData();

        if (responseData == null
            || (!responseData.contains(AWAITING_ANSWER_KEY) && !responseData.contains(AWAITING_APPROVAL_KEY))) {

            return false;
        }

        try {
            return JsonUtils.read(responseData) instanceof Map<?, ?> response
                && (Boolean.TRUE.equals(response.get(AWAITING_ANSWER_KEY))
                    || Boolean.TRUE.equals(response.get(AWAITING_APPROVAL_KEY)));
        } catch (RuntimeException exception) {
            log.warn(
                "Tool {} returned an awaiting payload that isn't valid JSON; continuing the turn", toolResponse.name(),
                exception);

            return false;
        }
    }

    static @Nullable SelectedLlm resolveSelectedLlm(@Nullable State state) {
        if (state == null) {
            return null;
        }

        String llmProvider = StringUtils.asString(state.get(AiHubStateKeys.USER_SELECTED_LLM_PROVIDER_KEY));
        String llmModel = StringUtils.asString(state.get(AiHubStateKeys.USER_SELECTED_LLM_MODEL_KEY));

        if (llmProvider == null || llmModel == null) {
            return null;
        }

        return new SelectedLlm(llmProvider, llmModel);
    }

    static @Nullable ReasoningEffort resolveSelectedReasoningEffort(@Nullable State state) {
        if (state == null) {
            return null;
        }

        return ReasoningEffort.parse(state.get(AiHubStateKeys.USER_SELECTED_REASONING_EFFORT_KEY));
    }

    record SelectedLlm(String provider, String model) {
    }

    @Override
    protected ToolCallback reportToolCalls(ToolCallback toolCallback, AgUiToolCallListener listener) {
        return RunGuardrails.toServerToolCallback(
            toolCallback, restoringToolCallback -> super.reportToolCalls(restoringToolCallback, listener));
    }

    @Override
    protected boolean splitsTextAtToolCalls() {
        return true;
    }

    @Override
    protected String runErrorMessage(RunAgentInput input, Throwable throwable) {
        GuardrailsException guardrailsException = GuardrailsException.findCause(throwable);

        if (guardrailsException != null) {
            return guardrailsException.getMessage();
        }

        return super.runErrorMessage(input, throwable);
    }

    @Override
    protected @Nullable String runErrorCode(RunAgentInput input, Throwable throwable) {
        AgentRunErrorCode agentRunErrorCode = AgentRunErrorCode.of(throwable);

        return agentRunErrorCode == null ? null : agentRunErrorCode.name();
    }

    @Override
    protected ChatClient resolveChatClient(RunAgentInput input) {
        return aiHubChatClientResolver.resolve(input.state());
    }

    @Override
    protected SystemMessage createSystemMessage(State state, List<Context> contexts) {
        Object activeTab = state == null ? null : state.get("activeTab");

        if (activeTab instanceof Map<?, ?> activeTabMap) {
            contexts.add(new Context("Active Tab", formatActiveTab(activeTabMap)));
        }

        Object referencedResources = state == null ? null : state.get("referencedResources");

        if (referencedResources instanceof List<?> resources && !resources.isEmpty()) {
            contexts.add(new Context("Referenced Resources", formatReferencedResources(resources)));
        }

        List<String> contextStrings = contexts.stream()
            .map(Context::toString)
            .toList();

        String resolvedMessage = Objects.nonNull(this.systemMessageProvider)
            ? this.systemMessageProvider.apply(this) : this.systemMessage;

        if (aiHubMemoryToolCallbackProvider != null && aiHubMemoryToolCallbackProvider.isAvailable()
            && memoryOwner(state) != null) {

            resolvedMessage = resolvedMessage + System.lineSeparator() + System.lineSeparator()
                + aiHubMemoryToolCallbackProvider.getSystemPrompt();
        }

        String message = "%s%n%s%s%n%nState:%n%s%n%nContext:%n%s%n".formatted(
            resolvedMessage, ADDITIONAL_RULES, appliedSkillsSection(state), withoutServerKeys(state),
            String.join("\n", contextStrings));

        SystemMessage systemMessage = new SystemMessage();

        systemMessage.setId(String.valueOf(UUID.randomUUID()));
        systemMessage.setContent(message);

        return systemMessage;
    }

    private static String appliedSkillsSection(@Nullable State state) {
        List<AiHubAppliedSkill> appliedSkills = appliedSkills(state);

        Set<Long> skippedSkillIds = new LinkedHashSet<>(selectedSkillIds(state));

        for (AiHubAppliedSkill appliedSkill : appliedSkills) {
            skippedSkillIds.remove(appliedSkill.id());
        }

        if (appliedSkills.isEmpty() && skippedSkillIds.isEmpty()) {
            return "";
        }

        StringBuilder stringBuilder = new StringBuilder();

        stringBuilder.append(System.lineSeparator())
            .append("# Skills the user applied to this turn")
            .append(System.lineSeparator());

        for (AiHubAppliedSkill appliedSkill : appliedSkills) {
            stringBuilder.append(System.lineSeparator())
                .append("## ")
                .append(appliedSkill.name())
                .append(" (skill id ")
                .append(appliedSkill.id())
                .append(")")
                .append(System.lineSeparator())
                .append(System.lineSeparator())
                .append(appliedSkill.instructions())
                .append(System.lineSeparator());

            if (appliedSkill.truncated()) {
                stringBuilder.append(System.lineSeparator())
                    .append("(Truncated. Read the rest with readAppliedSkillFile, path SKILL.md.)")
                    .append(System.lineSeparator());
            }
        }

        if (!skippedSkillIds.isEmpty()) {
            stringBuilder.append(System.lineSeparator());

            for (Long skippedSkillId : skippedSkillIds) {
                stringBuilder.append("Skill ")
                    .append(skippedSkillId)
                    .append(" could not be applied; tell the user.")
                    .append(System.lineSeparator());
            }
        }

        return stringBuilder.toString();
    }

    private static @Nullable State withoutServerKeys(@Nullable State state) {
        if (state == null) {
            return null;
        }

        Map<String, Object> visibleStateMap = new LinkedHashMap<>();

        for (Map.Entry<String, Object> entry : state.getState()
            .entrySet()) {

            String key = entry.getKey();

            if (!key.startsWith(AiHubStateKeys.SERVER_KEY_PREFIX)
                && !key.equals(AiHubStateKeys.SELECTED_SKILL_IDS_KEY)) {

                visibleStateMap.put(key, entry.getValue());
            }
        }

        return new State(visibleStateMap);
    }

    private static String formatActiveTab(Map<?, ?> activeTabMap) {
        return "kind=" + activeTabMap.get("kind") + ", id=" + activeTabMap.get("id") + ", name="
            + activeTabMap.get("name");
    }

    private static String formatReferencedResources(List<?> resources) {
        StringBuilder stringBuilder = new StringBuilder();

        for (Object resource : resources) {
            if (resource instanceof Map<?, ?> resourceMap) {
                stringBuilder.append("- kind=")
                    .append(resourceMap.get("kind"))
                    .append(", id=")
                    .append(resourceMap.get("id"))
                    .append(", name=")
                    .append(resourceMap.get("name"))
                    .append("\n");
            }
        }

        return stringBuilder.toString();
    }

    private static @Nullable String lastUserPrompt(@Nullable List<BaseMessage> messages) {
        UserMessage userMessage = lastUserMessage(messages);

        return userMessage == null ? null : userMessage.getContent();
    }

    private static @Nullable String lastUserMessageId(@Nullable List<BaseMessage> messages) {
        UserMessage userMessage = lastUserMessage(messages);

        return userMessage == null ? null : userMessage.getId();
    }

    private static @Nullable UserMessage lastUserMessage(@Nullable List<BaseMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }

        for (int index = messages.size() - 1; index >= 0; index--) {
            BaseMessage message = messages.get(index);

            if (message instanceof UserMessage userMessage && Role.user.equals(userMessage.getRole())) {
                return userMessage;
            }
        }

        return null;
    }

    public static class Builder extends SpringAIAgent.Builder {

        private static final String TOOL_OBJECTS_UNSUPPORTED_MESSAGE =
            "AI Hub tools must be ToolCallbacks so they pass the approval gate; use toolCallbacks(...)";

        private String agentId = "ai_hub";
        private @Nullable AiHubAppliedSkillResolver aiHubAppliedSkillResolver;
        private @Nullable AiHubChatClientResolver aiHubChatClientResolver;
        private @Nullable SecurityContextRehydrator securityContextRehydrator;
        private @Nullable AiHubApprovalGate aiHubApprovalGate;
        private @Nullable AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider;
        private @Nullable Mode mode;
        private @Nullable WebSearchToolCallbacks webSearchToolCallbackProvider;
        private final List<ToolCallback> pendingToolCallbacks = new ArrayList<>();
        private List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders = List.of();
        private final List<ToolCallback> wrappedToolCallbacks = new ArrayList<>();

        public Builder workspaceGuardrailsProviders(List<WorkspaceGuardrailsProvider> workspaceGuardrailsProviders) {
            this.workspaceGuardrailsProviders = List.copyOf(workspaceGuardrailsProviders);

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder securityContextRehydrator(SecurityContextRehydrator securityContextRehydrator) {
            this.securityContextRehydrator = securityContextRehydrator;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder webSearchToolCallbackProvider(
            @Nullable WebSearchToolCallbacks webSearchToolCallbackProvider) {

            this.webSearchToolCallbackProvider = webSearchToolCallbackProvider;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder appliedSkillResolver(@Nullable AiHubAppliedSkillResolver aiHubAppliedSkillResolver) {
            this.aiHubAppliedSkillResolver = aiHubAppliedSkillResolver;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder chatClientResolver(AiHubChatClientResolver aiHubChatClientResolver) {
            this.aiHubChatClientResolver = aiHubChatClientResolver;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder approvalGate(AiHubApprovalGate aiHubApprovalGate) {
            this.aiHubApprovalGate = aiHubApprovalGate;

            return this;
        }

        @SuppressFBWarnings("EI_EXPOSE_REP2")
        public Builder memoryToolCallbackProvider(
            @Nullable AiHubMemoryToolCallbackProvider aiHubMemoryToolCallbackProvider) {

            this.aiHubMemoryToolCallbackProvider = aiHubMemoryToolCallbackProvider;

            return this;
        }

        public Builder mode(Mode mode) {
            this.mode = mode;

            return this;
        }

        @Override
        public Builder chatModel(ChatModel chatModel) {
            super.chatModel(chatModel);

            return this;
        }

        @Override
        public Builder advisors(List<Advisor> advisors) {
            super.advisors(advisors);

            return this;
        }

        @Override
        public Builder advisor(Advisor advisor) {
            super.advisor(advisor);

            return this;
        }

        @Override
        public Builder tools(List<Object> tools) {
            throw new UnsupportedOperationException(TOOL_OBJECTS_UNSUPPORTED_MESSAGE);
        }

        @Override
        public Builder tool(Object tool) {
            throw new UnsupportedOperationException(TOOL_OBJECTS_UNSUPPORTED_MESSAGE);
        }

        @Override
        public Builder agentId(String agentId) {
            super.agentId(agentId);

            this.agentId = agentId;

            return this;
        }

        @Override
        public Builder state(State state) {
            super.state(state);

            return this;
        }

        @Override
        public Builder toolCallbacks(List<ToolCallback> toolCallbacks) {
            pendingToolCallbacks.addAll(toolCallbacks);

            return this;
        }

        @Override
        public Builder toolCallback(ToolCallback toolCallback) {
            pendingToolCallbacks.add(toolCallback);

            return this;
        }

        @Override
        public Builder systemMessage(String systemMessage) {
            super.systemMessage(systemMessage);

            return this;
        }

        @Override
        public Builder systemMessageProvider(Function<LocalAgent, String> systemMessageProvider) {
            super.systemMessageProvider(systemMessageProvider);

            return this;
        }

        @Override
        public Builder chatMemory(ChatMemory chatMemory) {
            super.chatMemory(chatMemory);

            return this;
        }

        @Override
        public Builder messages(List<BaseMessage> messages) {
            super.messages(messages);

            return this;
        }

        @Override
        public AiHubSpringAIAgent build() throws AGUIException {
            super.advisor(new EmptyToolFollowUpAdvisor());
            super.advisor(new NonEmptyMessagesAdvisor());
            super.advisor(new SimpleLoggerAdvisor(Integer.MAX_VALUE));
            super.advisor(new TokenUsageLoggerAdvisor(agentId));

            SecurityContextRehydrator requiredSecurityContextRehydrator =
                Objects.requireNonNull(securityContextRehydrator, "securityContextRehydrator");
            AiHubApprovalGate requiredApprovalGate = Objects.requireNonNull(aiHubApprovalGate, "approvalGate");

            wrappedToolCallbacks.clear();

            for (ToolCallback toolCallback : pendingToolCallbacks) {
                wrappedToolCallbacks.add(
                    AiHubToolCallbackWrappers.wrap(
                        toolCallback, requiredSecurityContextRehydrator, requiredApprovalGate));
            }

            super.toolCallbacks(wrappedToolCallbacks);

            return new AiHubSpringAIAgent(this);
        }
    }
}
