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

package com.bytechef.component.ai.agent.spring.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.util.TokenUsageHolder;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;

/**
 * Runs whole tasks with a scripted model. The system prompt of an agent names the agent, and the script tells what an
 * agent answers.
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class SpringAgentRunActionTest {

    private static final String CATEGORY_SCHEMA =
        "{\"type\":\"object\",\"properties\":{\"category\":{\"type\":\"string\"}}}";
    private static final Evaluator EVALUATOR = SpelEvaluator.create();
    private static final String TENANT_ID = "000001";

    private final List<String> agentRuns = Collections.synchronizedList(new ArrayList<>());
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final Map<String, List<Prompt>> prompts = new ConcurrentHashMap<>();
    private final Map<String, Function<Prompt, AssistantMessage>> script = new ConcurrentHashMap<>();

    @BeforeEach
    void beforeEach() throws Exception {
        ModelFunction modelFunction = mock(ModelFunction.class);

        when(modelFunction.apply(any(), any(), anyBoolean())).thenAnswer(invocation -> new ScriptedChatModel());
        when(clusterElementDefinitionService.<ModelFunction>getClusterElement(
            anyString(), anyInt(), eq("testModel"))).thenReturn(modelFunction);
    }

    @AfterEach
    void afterEach() {
        TenantContext.resetCurrentTenantId();
        TokenUsageHolder.getAndClear();
    }

    @Test
    void testSequencePassesTheOutputOn() throws Exception {
        answer("writer", prompt -> "draft of " + lastText(prompt));
        answer("editor", prompt -> "edited " + lastText(prompt));

        TokenUsageHolder.start();

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("edited draft of a poem");
        assertThat(agentRuns).containsExactly("writer", "editor");

        TokenUsageHolder.TokenUsage tokenUsage = TokenUsageHolder.getAndClear();

        assertThat(tokenUsage.promptTokens()).isEqualTo(20);
        assertThat(tokenUsage.completionTokens()).isEqualTo(4);
    }

    @Test
    void testConversationIsSharedUnlessAnAgentIsIsolated() throws Exception {
        answer("writer", prompt -> "draft");
        answer("critic", prompt -> texts(prompt));
        answer("judge", prompt -> texts(prompt));

        assertThat(
            run(
                "a poem", agent("writer"), agent("critic", Map.of("userPrompt", "Criticise it")))).isEqualTo(
                    "a poem|draft|Criticise it");

        assertThat(
            run(
                "a poem", agent("writer"),
                agent("judge", Map.of("conversation", "ISOLATED", "userPrompt", "Judge ${writer}")))).isEqualTo(
                    "Judge draft");
    }

    @Test
    void testConditionalUsesTheStructuredOutputOfAnEarlierAgent() throws Exception {
        answer("triage", prompt -> "{\"category\":\"billing\"}");
        answer("billing", prompt -> "refund for " + lastText(prompt));
        answer("technical", prompt -> "reboot");

        Object output = run(
            "I paid twice",
            agent("triage", Map.of("response", Map.of("responseFormat", "JSON", "responseSchema", CATEGORY_SCHEMA))),
            group(
                "conditional", "route",
                Map.of(
                    "branches",
                    List.of(
                        Map.of("condition", "=triage.category == 'technical'", "to", "technical"),
                        Map.of("condition", "=triage.category == trigger_1.expected", "to", "billing"))),
                agent("technical"), agent("billing", Map.of("userPrompt", "${triage.category}: ${trigger_1.text}"))));

        assertThat(output).isEqualTo("refund for billing: I paid twice");
        assertThat(agentRuns).containsExactly("triage", "billing");
    }

    @Test
    void testConditionalWithoutAMatchUsesTheDefaultOrPassesTheInputOn() throws Exception {
        answer("billing", prompt -> "refund");
        answer("other", prompt -> "other");

        Map<String, ?> noMatch = Map.of("condition", "=trigger_1.text == 'x'", "to", "billing");

        assertThat(
            run(
                "help",
                group(
                    "conditional", "route", Map.of("branches", List.of(Map.of("to", "other"), noMatch)),
                    agent("billing"), agent("other")))).isEqualTo("other");
        assertThat(
            run("help", group("conditional", "route", Map.of("branches", List.of(noMatch)), agent("billing"))))
                .isEqualTo("help");
    }

    @Test
    void testLoopRunsUntilTheConditionIsTrue() throws Exception {
        answer("writer", prompt -> "draft " + (runCount("writer") + 1) + " " + lastText(prompt));
        answer("critic", prompt -> runCount("critic") < 2 ? "again" : "good");

        Object output = run(
            "a poem",
            group(
                "loop", "refine", Map.of("maxRounds", 10, "until", "=critic == 'good'"),
                agent("writer", Map.of("userPrompt", "feedback: ${critic}")), agent("critic")));

        assertThat(output).isEqualTo("good");
        assertThat(agentRuns).containsExactly("writer", "critic", "writer", "critic", "writer", "critic");
        assertThat(
            prompts.get("writer")
                .stream()
                .map(SpringAgentRunActionTest::lastText)).containsExactly(
                    "feedback: ", "feedback: again", "feedback: again");
    }

    @Test
    void testLoopStopsAfterTheMaximumNumberOfRoundsEveryTimeItIsEntered() throws Exception {
        answer("worker", prompt -> "done");

        run(
            "go",
            group(
                "loop", "outer", Map.of("maxRounds", 2),
                group("loop", "inner", Map.of("maxRounds", 3), agent("worker"))));

        assertThat(agentRuns).hasSize(6);
    }

    @Test
    void testGraphWithATransitionBackAndGroupsInside() throws Exception {
        answer("plan", prompt -> "plan");
        answer("search", prompt -> "found");
        answer("summary", prompt -> "summary of " + lastText(prompt));
        answer("prices", prompt -> "prices");
        answer("review", prompt -> runCount("review") == 0 ? "more" : "enough");
        answer("report", prompt -> "report on ${trigger_1.text}");

        Object output = run(
            "trip",
            group(
                "graph", "research",
                Map.of(
                    "startNode", "plan",
                    "transitions",
                    List.of(
                        Map.of("from", "plan", "to", "team"),
                        Map.of("from", "team", "to", "review"),
                        Map.of("condition", "=review == 'more'", "from", "review", "to", "team"),
                        Map.of("from", "review", "to", "report"))),
                agent("review"), agent("report"),
                group(
                    "parallel", "team", Map.of(),
                    group("sequence", "web", Map.of(), agent("search"), agent("summary")), agent("prices")),
                agent("plan")));

        assertThat(output).isEqualTo("report on ${trigger_1.text}");
        assertThat(agentRuns).startsWith("plan")
            .endsWith("review", "report")
            .hasSize(10);
        assertThat(
            lastText(
                prompts.get("review")
                    .getFirst())).isEqualTo("web:\nsummary of found\n\nprices:\nprices");
    }

    @Test
    void testGraphEndsWhenNoTransitionMatches() throws Exception {
        answer("first", prompt -> "stop here");
        answer("second", prompt -> "second");

        assertThat(
            run(
                "go",
                group(
                    "graph", "flow",
                    Map.of(
                        "transitions",
                        List.of(Map.of("condition", "=first == 'go on'", "from", "first", "to", "second"))),
                    agent("first"), agent("second")))).isEqualTo("stop here");
    }

    @Test
    void testAGraphThatNeverEndsIsStopped() {
        answer("first", prompt -> "again");

        assertThatThrownBy(() -> run(
            "go",
            group(
                "graph", "flow", Map.of("transitions", List.of(Map.of("from", "first", "to", "first"))),
                agent("first")))).hasMessageContaining("stopped after 100 agent runs");
        assertThat(agentRuns).hasSize(100);
    }

    @Test
    void testParallelMembersRunAtTheSameTimeWithTheContextOfTheTask() throws Exception {
        CountDownLatch countDownLatch = new CountDownLatch(2);
        List<String> tenantIds = Collections.synchronizedList(new ArrayList<>());

        Function<Prompt, String> waitForTheOther = prompt -> {
            tenantIds.add(TenantContext.getCurrentTenantId());

            countDownLatch.countDown();

            return await(countDownLatch) ? "ok" : "alone";
        };

        answer("a", waitForTheOther);
        answer("b", waitForTheOther);
        answer("join", prompt -> lastText(prompt));

        TenantContext.setCurrentTenantId(TENANT_ID);

        assertThat(
            run(
                "go", group("parallel", "both", Map.of(), agent("a"), agent("b")),
                agent("join", Map.of("userPrompt", "${both.a} and ${b}")))).isEqualTo("ok and ok");
        assertThat(tenantIds).containsExactly(TENANT_ID, TENANT_ID);
    }

    @Test
    void testParallelCanUseTheFirstResult() throws Exception {
        CountDownLatch neverReleased = new CountDownLatch(1);

        answer("fast", prompt -> "fast");
        answer("slow", prompt -> {
            await(neverReleased);

            return "slow";
        });

        assertThat(
            run("go", group("parallel", "race", Map.of("selection", "FIRST"), agent("slow"), agent("fast"))))
                .isEqualTo("fast");
    }

    @Test
    void testParallelFailsAfterTheTimeout() {
        answer("slow", prompt -> {
            await(new CountDownLatch(1));

            return "slow";
        });

        assertThatThrownBy(
            () -> run("go", group("parallel", "team", Map.of("timeoutSeconds", 1), agent("slow"))))
                .hasMessageContaining("team");
    }

    @Test
    void testAgentCallsItsTools() throws Exception {
        List<Object> toolInputs = new ArrayList<>();

        ToolCallback weatherToolCallback = FunctionToolCallback.builder("weather", (Map<?, ?> input) -> {
            toolInputs.add(input);

            return "sunny";
        })
            .description("The weather")
            .inputType(Map.class)
            .build();

        ToolCallbackProviderFunction toolCallbackProviderFunction = (
            inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(weatherToolCallback);

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            anyString(), anyInt(), eq("testTools"))).thenReturn(toolCallbackProviderFunction);

        script.put("guide", prompt -> prompt.getInstructions()
            .getLast() instanceof ToolResponseMessage toolResponseMessage
                ? new AssistantMessage(
                    "It is " + toolResponseMessage.getResponses()
                        .getFirst()
                        .responseData())
                : AssistantMessage.builder()
                    .content("")
                    .toolCalls(
                        List.of(new AssistantMessage.ToolCall("call_1", "function", "weather", "{\"city\":\"Split\"}")))
                    .build());

        Map<String, Object> guide = new HashMap<>(agent("guide"));

        guide.put("clusterElements", Map.of("tools", List.of(element("testComponent/v1/testTools", "tool_1"))));

        assertThat(run("weather?", guide)).asString()
            .contains("sunny");
        assertThat(toolInputs).containsExactly(Map.of("city", "Split"));
    }

    @Test
    void testAToolThatNeedsAnApprovalIsRefused() {
        Map<String, Object> payer = new HashMap<>(agent("payer"));

        payer.put(
            "clusterElements",
            Map.of("tools", List.of(element("aiAgentUtils/v1/approvalToolGate", "approvalToolGate_1"))));

        assertThatThrownBy(() -> run("pay", payer)).hasMessageContaining("cannot pause for an approval yet");
        assertThat(agentRuns).isEmpty();
    }

    @Test
    void testAGuardrailOnAnAgentBlocksOnlyThatAgent() throws Exception {
        setGuardrail("secret");

        answer("guarded", prompt -> "leak");
        answer("next", prompt -> "next got " + lastText(prompt));

        Map<String, Object> guarded = new HashMap<>(agent("guarded"));

        guarded.put(
            "clusterElements", Map.of("guardrails", List.of(element("testComponent/v1/testGuardrail", "guardrail_1"))));

        assertThat(run("the secret", guarded, agent("next"))).isEqualTo("next got BLOCKED");
        assertThat(agentRuns).containsExactly("next");
    }

    @Test
    void testAGuardrailOnTheContainerBlocksTheWholeRun() throws Exception {
        setGuardrail("secret");

        answer("writer", prompt -> "text");

        Map<String, ?> containerElements = Map.of(
            "guardrails", List.of(element("testComponent/v1/testGuardrail", "guardrail_1")));

        assertThat(runWith("the secret", containerElements, agent("writer"))).isEqualTo("BLOCKED");
        assertThat(agentRuns).isEmpty();
        assertThat(runWith("a poem", containerElements, agent("writer"))).isEqualTo("text");
    }

    @Test
    void testMemoryKeepsThePromptAndTheFinalAnswer() throws Exception {
        ChatMemory chatMemory = MessageWindowChatMemory.builder()
            .chatMemoryRepository(new InMemoryChatMemoryRepository())
            .build();

        ChatMemoryFunction chatMemoryFunction = (
            inputParameters, connectionParameters, extensions, componentConnections) -> ChatMemoryFunction.Result.of(
                MessageChatMemoryAdvisor.builder(chatMemory)
                    .build(),
                chatMemory);

        when(clusterElementDefinitionService.<ChatMemoryFunction>getClusterElement(
            anyString(), anyInt(), eq("testChatMemory"))).thenReturn(chatMemoryFunction);

        answer("writer", prompt -> texts(prompt));
        answer("editor", prompt -> "answer " + (runCount("editor") + 1));

        Map<String, Object> chatMemoryElement = new HashMap<>(
            element("testComponent/v1/testChatMemory", "chatMemory_1"));

        chatMemoryElement.put("parameters", Map.of("conversationId", "conversation_1"));

        Map<String, ?> containerElements = Map.of("chatMemory", chatMemoryElement);

        runWith("first", containerElements, agent("writer"), agent("editor"));
        runWith("second", containerElements, agent("writer"), agent("editor"));

        assertThat(
            texts(
                prompts.get("writer")
                    .getLast())).isEqualTo("first|answer 1|second");
        assertThat(
            chatMemory.get("conversation_1")
                .stream()
                .map(Message::getText)).containsExactly("first", "answer 1", "second", "answer 2");
    }

    @Test
    void testTextFromTheTriggerOrFromAnAgentIsNeverEvaluated() throws Exception {
        answer("writer", prompt -> "=1 + 1");
        answer("editor", prompt -> lastText(prompt));

        assertThat(
            run(
                "${writer} =2 + 2", agent("writer"),
                agent("editor", Map.of("userPrompt", "${writer} / ${trigger_1.text}")))).isEqualTo(
                    "=1 + 1 / ${writer} =2 + 2");
    }

    @Test
    void testMistakesAreReported() {
        assertThatThrownBy(() -> run("go")).hasMessageContaining("has no agents");
        assertThatThrownBy(() -> run("go", group("parallel", "team", Map.of()))).hasMessageContaining(
            "'team' has no members");
        assertThatThrownBy(() -> run("go", agent("a"), group("sequence", "s", Map.of(), agent("a"))))
            .hasMessageContaining("two members named 'a'");
        assertThatThrownBy(
            () -> run(
                "go", group("conditional", "route", Map.of("branches", List.of(Map.of("to", "b"))), agent("a"))))
                    .hasMessageContaining("'b', which is not one of its members");
        assertThatThrownBy(
            () -> runWith("go", Map.of("model", Map.of()), agent("a"))).hasMessageContaining("Agent 'a' has no model");
    }

    private static boolean await(CountDownLatch countDownLatch) {
        try {
            return countDownLatch.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private void answer(String agentName, Function<Prompt, String> answerFunction) {
        script.put(agentName, prompt -> new AssistantMessage(answerFunction.apply(prompt)));
    }

    private static Map<String, Object> agent(String name) {
        return agent(name, Map.of());
    }

    private static Map<String, Object> agent(String name, Map<String, ?> parameters) {
        Map<String, Object> agentParameters = new HashMap<>(parameters);

        agentParameters.put("systemPrompt", name);

        return Map.of("name", name, "parameters", agentParameters, "type", "springAgent/v1/agent");
    }

    private static Map<String, Object> element(String type, String name) {
        return Map.of("name", name, "parameters", Map.of(), "type", type);
    }

    @SafeVarargs
    private static Map<String, Object> group(
        String type, String name, Map<String, ?> parameters, Map<String, Object>... members) {

        return Map.of(
            "clusterElements", Map.of("agents", List.of(members)), "name", name, "parameters", parameters, "type",
            "springAgent/v1/" + type);
    }

    private static String lastText(Prompt prompt) {
        return prompt.getInstructions()
            .getLast()
            .getText();
    }

    /**
     * How many times the agent has answered before the current call.
     */
    private long runCount(String agentName) {
        return prompts.get(agentName)
            .size() - 1L;
    }

    @SafeVarargs
    private @Nullable Object run(String text, Map<String, Object>... members) throws Exception {
        return runWith(text, Map.of(), members);
    }

    @SafeVarargs
    private @Nullable Object runWith(
        String text, Map<String, ?> containerElements, Map<String, Object>... members) throws Exception {

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put("model", element("testComponent/v1/testModel", "model_1"));
        clusterElements.put("agents", List.of(members));
        clusterElements.putAll(containerElements);

        // the coordinator evaluates the task before the worker runs it

        Map<String, Object> extensions = MemberExpressions.evaluate(
            "springAgent/v1/run", Map.of("clusterElements", clusterElements),
            Map.of("trigger_1", Map.of("expected", "billing", "text", text)), EVALUATOR);

        ActionDefinition actionDefinition = SpringAgentRunAction.of(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService,
            DefaultToolCallingManager.builder()
                .toolCallbackResolver(new DelegatingToolCallbackResolver(List.of()))
                .build(),
            List.of(), EVALUATOR);

        MultipleConnectionsPerformFunction performFunction =
            (MultipleConnectionsPerformFunction) actionDefinition.getPerform()
                .orElseThrow();

        return performFunction.apply(
            MockParametersFactory.create(Map.of("userPrompt", text)),
            Map.of("model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null)),
            MockParametersFactory.create(extensions), createActionContext());
    }

    @SuppressWarnings("unchecked")
    private static ActionContext createActionContext() {
        ActionContextAware actionContext = mock(ActionContextAware.class);
        Context.Json json = mock(Context.Json.class);

        when(json.readMap(anyString(), eq(Object.class))).thenAnswer(
            invocation -> new HashMap<>(JsonUtils.readMap((String) invocation.getArgument(0), Object.class)));
        when(json.read(anyString(), any(TypeReference.class))).thenAnswer(
            invocation -> JsonUtils.read((String) invocation.getArgument(0)));
        when(json.write(any())).thenAnswer(invocation -> JsonUtils.write(invocation.getArgument(0)));
        when(actionContext.json(any())).thenAnswer(invocation -> {
            Context.ContextFunction<Context.Json, Object> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(json);
        });

        return actionContext;
    }

    private void setGuardrail(String blockedWord) {
        CallAdvisor callAdvisor = new CallAdvisor() {

            @Override
            public ChatClientResponse adviseCall(
                ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {

                Prompt prompt = chatClientRequest.prompt();

                if (lastText(prompt).contains(blockedWord)) {
                    return ChatClientResponse.builder()
                        .chatResponse(new ChatResponse(List.of(new Generation(new AssistantMessage("BLOCKED")))))
                        .context(chatClientRequest.context())
                        .build();
                }

                return callAdvisorChain.nextCall(chatClientRequest);
            }

            @Override
            public String getName() {
                return "testGuardrail";
            }

            @Override
            public int getOrder() {
                return Integer.MIN_VALUE + 10;
            }
        };

        GuardrailsFunction guardrailsFunction = (
            inputParameters, connectionParameters, extensions, componentConnections, context,
            conversationHistory) -> callAdvisor;

        when(clusterElementDefinitionService.<GuardrailsFunction>getClusterElement(
            anyString(), anyInt(), eq("testGuardrail"))).thenReturn(guardrailsFunction);
    }

    private static String texts(Prompt prompt) {
        return prompt.getInstructions()
            .stream()
            .filter(message -> !(message instanceof SystemMessage))
            .map(Message::getText)
            .collect(Collectors.joining("|"));
    }

    private class ScriptedChatModel implements ChatModel {

        @Override
        public ChatResponse call(Prompt prompt) {
            String agentName = script.keySet()
                .stream()
                .filter(name -> prompt.getInstructions()
                    .stream()
                    .filter(SystemMessage.class::isInstance)
                    .map(message -> Objects.requireNonNullElse(message.getText(), ""))
                    .anyMatch(text -> text.startsWith(name)))
                .findFirst()
                .orElseThrow();

            prompts.computeIfAbsent(agentName, name -> Collections.synchronizedList(new ArrayList<>()))
                .add(prompt);

            AssistantMessage assistantMessage = script.get(agentName)
                .apply(prompt);

            agentRuns.add(agentName);

            return ChatResponse.builder()
                .generations(List.of(new Generation(assistantMessage)))
                .metadata(
                    ChatResponseMetadata.builder()
                        .usage(new DefaultUsage(10, 2))
                        .build())
                .build();
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }
    }
}
