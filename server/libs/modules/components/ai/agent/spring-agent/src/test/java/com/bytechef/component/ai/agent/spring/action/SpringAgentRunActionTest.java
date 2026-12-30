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

import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.RESPONSE_PROMPT;
import static com.bytechef.platform.ai.constant.AiAgentSimulationConstants.TOOL_SIMULATIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.MemberExpressions;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.component.ai.agent.spring.graph.AgentRunCheckpoint;
import com.bytechef.component.ai.agent.tool.NestedAgentSuspension;
import com.bytechef.component.ai.agent.utils.cluster.AiAgentUtilsApprovalToolGate;
import com.bytechef.component.ai.llm.facade.AiAgentToolFacade;
import com.bytechef.component.ai.llm.tool.ClusterElementToolCallbacks;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Data.Scope;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.FileEntry;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.TypeReference;
import com.bytechef.component.definition.ai.agent.BaseToolFunction;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.ai.tool.GatedToolSuspension;
import com.bytechef.platform.ai.util.TokenUsageHolder;
import com.bytechef.platform.ai.util.ToolCallHolder;
import com.bytechef.platform.ai.util.ToolCallHolder.AgentReply;
import com.bytechef.platform.ai.util.ToolCallHolder.ToolCall;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ClusterElementContextAware;
import com.bytechef.platform.component.definition.MultipleConnectionsPerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsResumePerformFunction;
import com.bytechef.platform.component.definition.MultipleConnectionsStreamPerformFunction;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ChatMemoryFunction;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallEvent;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecord;
import com.bytechef.platform.component.definition.ai.agent.ClusterElementCallRecorder;
import com.bytechef.platform.component.definition.ai.agent.GuardrailsFunction;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolCallbackProviderFunction;
import com.bytechef.platform.component.definition.ai.agent.MultipleConnectionsToolFunction;
import com.bytechef.platform.component.definition.ai.agent.ToolCallbackProviderFunction;
import com.bytechef.platform.component.domain.ClusterElementDefinition;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.awaitility.Awaitility;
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
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.function.FunctionToolCallback;
import org.springframework.ai.tool.resolution.DelegatingToolCallbackResolver;
import reactor.core.publisher.Flux;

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
    private static final String VIOLATIONS = "guardrail.violations";
    private static final String SIMULATION = "simulation";
    private static final String TENANT_ID = "000001";

    private final List<String> agentRuns = Collections.synchronizedList(new ArrayList<>());
    private final ClusterElementDefinitionService clusterElementDefinitionService = mock(
        ClusterElementDefinitionService.class);
    private final List<String> approvalRequests = Collections.synchronizedList(new ArrayList<>());
    private final List<ClusterElementCallEvent> callEvents = new CopyOnWriteArrayList<>();
    private final Map<String, String> dataStorage = new ConcurrentHashMap<>();
    private boolean dataStorageDown;
    private Map<String, ?> inputParameters = Map.of();
    private final List<String> payments = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, List<Prompt>> prompts = new ConcurrentHashMap<>();
    private final Map<String, Function<Prompt, AssistantMessage>> script = new ConcurrentHashMap<>();
    private final List<Object> sseEvents = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean streamed;
    private final AtomicReference<ActionContext.@Nullable Suspend> suspendReference = new AtomicReference<>();
    private @Nullable Long taskExecutionId;
    private final NavigableMap<Long, Map<String, String>> earlierJobData = new TreeMap<>();
    private @Nullable String taskKey;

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
    void testTheAgentsInsideTheLoserOfARaceHaveNoOutput() throws Exception {
        CountDownLatch neverReleased = new CountDownLatch(1);

        answer("first", prompt -> "first");
        answer("slow", prompt -> {
            await(neverReleased);

            return "slow";
        });
        answer("fast", prompt -> {
            Awaitility.await()
                .until(() -> prompts.containsKey("slow"));

            return "fast";
        });
        answer("reply", prompt -> lastText(prompt));

        assertThat(
            run(
                "go",
                group(
                    "parallel", "race", Map.of("selection", "FIRST"),
                    group("sequence", "slowTeam", Map.of(), agent("first"), agent("slow")), agent("fast")),
                agent("reply", Map.of("userPrompt", "[${first}] ${fast}")))).asString()
                    .doesNotContain("[first]")
                    .contains("fast");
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
    void testAnEvaluationSimulatesTheToolsOfTheAgentsAndRecordsWhoCalledThem() throws Exception {
        setPayTool();

        inputParameters = Map.of(
            TOOL_SIMULATIONS, Map.of("pay", Map.of(RESPONSE_PROMPT, "Say that it is simulated")));

        Function<Prompt, AssistantMessage> payer = prompt -> prompt.getInstructions()
            .getLast() instanceof ToolResponseMessage toolResponseMessage
                ? new AssistantMessage(
                    toolResponseMessage.getResponses()
                        .getFirst()
                        .responseData())
                : pay(prompt);

        script.put("first", payer);
        script.put("second", payer);

        answer(SIMULATION, prompt -> "simulated");

        ToolCallHolder.start();

        try {
            run("refund", group("parallel", "both", Map.of(), payer("first"), payer("second")));

            assertThat(payments).isEmpty();
            assertThat(suspendReference.get()).isNull();
            assertThat(ToolCallHolder.getAgentReplies()).containsExactlyInAnyOrder(
                new AgentReply("first", "simulated"), new AgentReply("second", "simulated"));
        } finally {
            assertThat(ToolCallHolder.getAndClear()).extracting(ToolCall::agentName, ToolCall::name, ToolCall::output)
                .containsExactlyInAnyOrder(tuple("first", "pay", "simulated"), tuple("second", "pay", "simulated"));
        }
    }

    @Test
    void testAnApprovedToolRunsAndTheFinishedAgentsDoNotRunAgain() throws Exception {
        setPayTool();

        answer("triage", prompt -> "{\"category\":\"billing\"}");
        script.put("payer", SpringAgentRunActionTest::pay);
        answer("reply", prompt -> texts(prompt));

        Map<String, Object>[] members = members(
            agent("triage", Map.of("response", Map.of("responseFormat", "JSON", "responseSchema", CATEGORY_SCHEMA))),
            group(
                "conditional", "route",
                Map.of("branches", List.of(Map.of("condition", "=triage.category == 'billing'", "to", "payer"))),
                payer("payer")),
            agent("reply", Map.of("conversation", "ISOLATED", "userPrompt", "${triage.category}: ${payer}")));

        assertThat(run("refund", members)).isNull();
        assertThat(agentRuns).containsExactly("triage", "payer");
        assertThat(payments).isEmpty();

        assertThat(resume("refund", Map.of("approved", true), members)).isEqualTo("billing: payer got paid payer");
        assertThat(agentRuns).containsExactly("triage", "payer", "payer", "reply");
        assertThat(payments).containsExactly("payer");
        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testARejectedToolDoesNotRunAndTheAgentGoesOn() throws Exception {
        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(run("refund", payer("payer"))).isNull();
        assertThat(resume("refund", Map.of("approved", false, "comment", "too much"), payer("payer"))).asString()
            .contains("too much");
        assertThat(payments).isEmpty();
    }

    @Test
    void testTheNextAgentSeesTheToolCallsFromBeforeThePause() throws Exception {
        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);
        answer("reply", prompt -> "done");

        run("refund", payer("payer"), agent("reply"));
        resume("refund", Map.of("approved", true), payer("payer"), agent("reply"));

        assertThat(
            prompts.get("reply")
                .getFirst()
                .getInstructions()
                .stream()
                .filter(message -> !(message instanceof SystemMessage))
                .map(Message::getMessageType)).containsExactly(
                    MessageType.USER, MessageType.ASSISTANT, MessageType.TOOL, MessageType.ASSISTANT,
                    MessageType.USER);
    }

    @Test
    void testParallelAgentsAskForTheirApprovalsOneAfterTheOther() throws Exception {
        setPayTool();

        script.put("alice", SpringAgentRunActionTest::pay);
        script.put("bob", SpringAgentRunActionTest::pay);
        answer("clerk", prompt -> "filed");

        Map<String, Object>[] members = members(
            group("parallel", "team", Map.of(), payer("alice"), payer("bob"), agent("clerk")));

        assertThat(run("refund", members)).isNull();
        assertThat(agentRuns).containsExactlyInAnyOrder("alice", "bob", "clerk");
        assertThat(approvalRequests).hasSize(1);

        assertThat(resume("refund", Map.of("approved", true), members)).isNull();
        assertThat(approvalRequests).hasSize(2)
            .containsExactlyInAnyOrder("alice", "bob");
        assertThat(payments).containsExactly(approvalRequests.getFirst());

        assertThat(resume("refund", Map.of("approved", true), members)).isEqualTo(
            "alice:\nalice got paid alice\n\nbob:\nbob got paid bob\n\nclerk:\nfiled");
        assertThat(payments).containsExactlyElementsOf(approvalRequests);

        // each payer was asked once before and once after its approval
        assertThat(agentRuns).hasSize(5);
    }

    @Test
    void testAnAgentThatFailsNextToOneThatWaitsForAnApprovalRunsAgainAfterTheAnswer() throws Exception {
        setPayTool();

        script.put("alice", prompt -> {
            Awaitility.await()
                .until(() -> script.containsKey("failed"));

            return pay(prompt);
        });
        script.put("clerk", prompt -> {
            if (script.put("failed", script.get("clerk")) == null) {
                throw new IllegalStateException("model is down");
            }

            return new AssistantMessage("filed");
        });

        Map<String, Object>[] members = members(
            group("parallel", "team", Map.of(), payer("alice"), agent("clerk")));

        assertThat(run("refund", members)).isNull();
        assertThat(approvalRequests).containsExactly("alice");
        assertThat(resume("refund", Map.of("approved", true), members)).isEqualTo(
            "alice:\nalice got paid alice\n\nclerk:\nfiled");
    }

    @Test
    void testAResumedAgentThatFailsNextToAWaitingOneFailsTheRunWithItsError() throws Exception {
        setPayTool();

        script.put("alice", SpringAgentRunActionTest::pay);
        script.put("bob", SpringAgentRunActionTest::pay);

        Map<String, Object>[] members = members(group("parallel", "team", Map.of(), payer("alice"), payer("bob")));

        assertThat(run("refund", members)).isNull();

        String resumedAgent = approvalRequests.getFirst();

        script.put(resumedAgent, prompt -> {
            throw new IllegalStateException("model is down");
        });

        assertThatThrownBy(() -> resume("refund", Map.of("approved", true), members))
            .hasStackTraceContaining("model is down");
    }

    @Test
    void testAnAgentInALoopPausesInEachRound() throws Exception {
        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);
        answer("critic", prompt -> "again");

        Map<String, Object>[] members = members(
            group("loop", "refine", Map.of("maxRounds", 2), agent("critic"), payer("payer")));

        assertThat(run("refund", members)).isNull();
        assertThat(resume("refund", Map.of("approved", true), members)).isNull();
        assertThat(payments).hasSize(1);
        assertThat(resume("refund", Map.of("approved", true), members)).isEqualTo("payer got paid payer");
        assertThat(payments).hasSize(2);
        assertThat(agentRuns).containsExactly("critic", "payer", "payer", "critic", "payer", "payer");
    }

    @Test
    void testARaceThatIsOverIsNotRunAgain() throws Exception {
        CountDownLatch neverReleased = new CountDownLatch(1);

        setPayTool();

        answer("fast", prompt -> "fast");
        answer("slow", prompt -> {
            await(neverReleased);

            return "slow";
        });
        script.put("payer", SpringAgentRunActionTest::pay);
        answer("reply", prompt -> lastText(prompt));

        Map<String, Object>[] members = members(
            group("parallel", "race", Map.of("selection", "FIRST"), agent("slow"), agent("fast")), payer("payer"),
            agent("reply", Map.of("userPrompt", "${race.fast}")));

        assertThat(run("go", members)).isNull();
        assertThat(resume("go", Map.of("approved", true), members)).isEqualTo("fast");
        assertThat(agentRuns).containsExactly("fast", "payer", "payer", "reply");
    }

    @Test
    void testAToolCannotPauseARace() throws Exception {
        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);

        assertThatThrownBy(() -> run("go", group("parallel", "race", Map.of("selection", "FIRST"), payer("payer"))))
            .hasStackTraceContaining("cannot wait for an approval");
        assertThat(agentRuns).isEmpty();
        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testMemoryGetsAPausedRunOnce() throws Exception {
        ChatMemory chatMemory = setChatMemory();

        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(runWith("refund", chatMemoryElements(), payer("payer"))).isNull();

        run(
            "refund", chatMemoryElements(), Map.of("approved", true), payer("payer"));

        assertThat(
            chatMemory.get("conversation_1")
                .stream()
                .map(Message::getText)).containsExactly("refund", "payer got paid payer");
    }

    @Test
    void testEachAgentIsReportedWhileItRuns() throws Exception {
        taskExecutionId = 501L;

        setPayTool();

        answer("triage", prompt -> "billing");
        script.put("payer", SpringAgentRunActionTest::pay);

        try (AutoCloseable _ = ClusterElementCallRecorder.getInstance()
            .addListener(1, callEvents::add)) {

            assertThat(run("refund", agent("triage"), payer("payer"))).isNull();
            assertThat(getAgentCalls()).containsExactly("triage STARTED", "triage COMPLETED", "payer STARTED");

            resume("refund", Map.of("approved", true), agent("triage"), payer("payer"));

            // the resumed agent goes on with the call from before the pause
            assertThat(getAgentCalls()).containsExactly(
                "triage STARTED", "triage COMPLETED", "payer STARTED", "payer COMPLETED");
        }

        List<ClusterElementCallRecord> records = ClusterElementCallRecorder.getInstance()
            .drain(501)
            .records();

        ClusterElementCallRecord payerRecord = records.stream()
            .filter(callRecord -> "payer".equals(callRecord.workflowNodeName()))
            .findFirst()
            .orElseThrow();

        assertThat(payerRecord.status()).isEqualTo(ClusterElementCallRecord.Status.COMPLETED);
        assertThat(payerRecord.input()).isEqualTo("billing");
        assertThat(payerRecord.output()).isEqualTo("payer got paid payer");
        assertThat(records)
            .filteredOn(callRecord -> "tool_payer".equals(callRecord.workflowNodeName()))
            .isNotEmpty()
            .allSatisfy(callRecord -> assertThat(callRecord.parentId()).isNotNull());
    }

    @Test
    void testAFailedAgentIsReportedAndTheLoserOfARaceIsForgotten() throws Exception {
        taskExecutionId = 502L;

        CountDownLatch slowStarted = new CountDownLatch(1);

        answer("fast", prompt -> {
            await(slowStarted);

            return "fast";
        });
        answer("slow", prompt -> {
            slowStarted.countDown();
            await(new CountDownLatch(1));

            return "slow";
        });
        script.put("reply", prompt -> {
            throw new IllegalStateException("model is down");
        });

        try (AutoCloseable _ = ClusterElementCallRecorder.getInstance()
            .addListener(1, callEvents::add)) {

            assertThatThrownBy(
                () -> run(
                    "go", group("parallel", "race", Map.of("selection", "FIRST"), agent("slow"), agent("fast")),
                    agent("reply")));

            Awaitility.await()
                .untilAsserted(() -> assertThat(getAgentCalls()).containsExactlyInAnyOrder(
                    "fast STARTED", "slow STARTED", "fast COMPLETED", "slow DISCARDED", "reply STARTED",
                    "reply FAILED"));
        }
    }

    @Test
    void testARestartedLoopDoesNotRepeatTheRoundsThatSucceeded() throws Exception {
        taskKey = ActionContextAware.TASK_PATH_PREFIX + "1:loop_1/0:springAgent_1:1";

        AtomicInteger callCount = new AtomicInteger();

        answer("writer", prompt -> "draft " + callCount.incrementAndGet());

        assertThat(run("a poem", agent("writer"))).isEqualTo("draft 1");
        assertThat(run("a poem", agent("writer"))).isEqualTo("draft 1");

        taskKey = ActionContextAware.TASK_PATH_PREFIX + "1:loop_1/0:springAgent_1:2";

        assertThat(run("a poem", agent("writer"))).isEqualTo("draft 2");
    }

    @Test
    void testARetryContinuesAfterTheFinishedAgents() throws Exception {
        taskKey = "null/-1/springAgent_1";

        answer("writer", prompt -> "draft of " + lastText(prompt));
        answerAfterFailure("editor", prompt -> texts(prompt));

        assertThatThrownBy(() -> run("a poem", agent("writer"), agent("editor")))
            .hasStackTraceContaining("model is down");

        // the checkpoint has only ids, and each result is saved once
        assertThat(dataStorage).hasSize(3);
        assertThat(
            dataStorage.values()
                .stream()
                .filter(value -> value.contains("draft of"))).hasSize(1);

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("a poem|draft of a poem|draft of a poem");
        assertThat(agentRuns).containsExactly("writer", "editor");
        assertThat(dataStorage).isEmpty();
    }

    @Test
    void testARestartedSubflowContinuesAfterTheFinishedAgentsOfItsEarlierJob() throws Exception {
        taskKey = ActionContextAware.TASK_PATH_PREFIX + "0:springAgent_1";

        answer("writer", prompt -> "draft");
        answer("editor", prompt -> "edited " + lastText(prompt));
        script.put("critic", prompt -> {
            throw new IllegalStateException("model is down");
        });

        Map<String, Object>[] members = members(agent("writer"), agent("editor"), agent("critic"));

        assertThatThrownBy(() -> run("a poem", members)).hasStackTraceContaining("model is down");

        Map<String, String> firstJobData = moveDataToEarlierJob(5L);

        assertThatThrownBy(() -> run("a poem", members)).hasStackTraceContaining("model is down");

        // it failed again before another agent finished, so the next job still needs the first one

        assertThat(dataStorage).isEmpty();

        earlierJobData.put(6L, Map.of());

        answer("critic", prompt -> "liked " + lastText(prompt));

        assertThat(run("a poem", members)).isEqualTo("liked edited draft");
        assertThat(agentRuns).containsExactly("writer", "editor", "critic");

        // the new job has everything, also what it did not run itself, and the earlier job is untouched

        assertThat(dataStorage).containsAllEntriesOf(getResults(firstJobData));
        assertThat(earlierJobData.get(5L)).isEqualTo(firstJobData);
    }

    @Test
    void testAToolDoesNotContinueFromAnEarlierJob() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        when(actionContext.getEarlierJobIds()).thenReturn(List.of(5L));
        when(actionContext.getEnvironmentId()).thenReturn(0L);
        when(actionContext.getJobId()).thenReturn(1L);
        when(actionContext.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(actionContext.getTaskKey()).thenReturn(ActionContextAware.TASK_PATH_PREFIX + "0:aiAgent_1");
        when(actionContext.data(any())).thenReturn(Optional.empty());

        AgentRunCheckpoint agentRunCheckpoint = Objects.requireNonNull(
            AgentRunCheckpoint.of(actionContext, Map.of(), true));

        assertThat(agentRunCheckpoint.fetchState()).isNull();

        verify(actionContext, never()).fetchEarlierJobData(anyLong(), anyString());
    }

    @Test
    void testARetryContinuesInTheRoundOfALoopThatFailed() throws Exception {
        taskKey = "null/-1/springAgent_1";

        answer("writer", prompt -> "draft " + runCount("writer"));
        script.put("critic", prompt -> {
            if (runCount("critic") == 1) {
                throw new IllegalStateException("model is down");
            }

            return new AssistantMessage("again");
        });

        Map<String, Object>[] members = members(
            group("loop", "refine", Map.of("maxRounds", 3), agent("writer"), agent("critic")));

        assertThatThrownBy(() -> run("a poem", members)).hasStackTraceContaining("model is down");
        assertThat(run("a poem", members)).isEqualTo("again");
        assertThat(agentRuns).containsExactly("writer", "critic", "writer", "critic", "writer", "critic");
    }

    @Test
    void testARetryRunsOnlyTheUnfinishedMembersOfAParallelGroup() throws Exception {
        taskKey = "null/-1/springAgent_1";

        answer("clerk", prompt -> "filed");
        script.put("lawyer", prompt -> {
            if (runCount("lawyer") == 0) {
                waitUntilSaved("filed");

                throw new IllegalStateException("model is down");
            }

            return new AssistantMessage("checked");
        });

        Map<String, Object>[] members = members(
            group("parallel", "team", Map.of(), agent("clerk"), agent("lawyer")));

        assertThatThrownBy(() -> run("a contract", members)).hasStackTraceContaining("model is down");
        assertThat(run("a contract", members)).isEqualTo("clerk:\nfiled\n\nlawyer:\nchecked");
        assertThat(agentRuns).containsExactlyInAnyOrder("clerk", "lawyer");
    }

    @Test
    void testARetryDoesNotRepeatAnApprovedAgent() throws Exception {
        taskKey = "null/-1/springAgent_1";

        setPayTool();

        answer("triage", prompt -> "billing");
        script.put("payer", SpringAgentRunActionTest::pay);
        answerAfterFailure("reply", prompt -> lastText(prompt));

        Map<String, Object>[] members = members(agent("triage"), payer("payer"), agent("reply"));

        assertThat(run("refund", members)).isNull();
        assertThatThrownBy(() -> resume("refund", Map.of("approved", true), members))
            .hasStackTraceContaining("model is down");

        assertThat(run("refund", members)).isEqualTo("payer got paid payer");
        assertThat(agentRuns).containsExactly("triage", "payer", "payer", "reply");
        assertThat(approvalRequests).hasSize(1);
        assertThat(payments).hasSize(1);
    }

    @Test
    void testMemoryGetsARetriedRunOnce() throws Exception {
        taskKey = "null/-1/springAgent_1";

        ChatMemory chatMemory = setChatMemory();

        answer("writer", prompt -> "draft");
        answerAfterFailure("editor", prompt -> "edited");

        assertThatThrownBy(() -> runWith("a poem", chatMemoryElements(), agent("writer"), agent("editor")))
            .hasStackTraceContaining("model is down");

        runWith("a poem", chatMemoryElements(), agent("writer"), agent("editor"));

        assertThat(
            chatMemory.get("conversation_1")
                .stream()
                .map(Message::getText)).containsExactly("a poem", "edited");
    }

    @Test
    void testAnotherInputOrAnotherTaskStartsFromTheBeginning() throws Exception {
        taskKey = "null/-1/springAgent_1";

        answer("writer", prompt -> "draft of " + lastText(prompt));
        script.put("editor", prompt -> {
            throw new IllegalStateException("model is down");
        });

        assertThatThrownBy(() -> run("a poem", agent("writer"), agent("editor")));

        answer("editor", prompt -> lastText(prompt));

        assertThat(run("a song", agent("writer"), agent("editor"))).isEqualTo("draft of a song");
        assertThat(run("a poem", agent("writer", Map.of("userPrompt", "Write")), agent("editor"))).isEqualTo(
            "draft of Write");

        taskKey = "7/2/springAgent_1";

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("draft of a poem");
        assertThat(agentRuns).filteredOn("writer"::equals)
            .hasSize(4);
    }

    @Test
    void testAResultOverTheLimitOfDataStorageIsSplit() throws Exception {
        taskKey = "null/-1/springAgent_1";

        String draft = "\uD83D\uDE00\"\u0001".repeat(200_000);

        answer("writer", prompt -> draft);
        answerAfterFailure("editor", prompt -> lastText(prompt));

        assertThatThrownBy(() -> run("a poem", agent("writer"), agent("editor")));
        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo(draft);
        assertThat(agentRuns).containsExactly("writer", "editor");
        assertThat(dataStorage).isEmpty();
    }

    @Test
    void testABrokenCheckpointStartsFromTheBeginning() throws Exception {
        taskKey = "null/-1/springAgent_1";

        answer("writer", prompt -> "draft");
        answerAfterFailure("editor", prompt -> "edited");

        assertThatThrownBy(() -> run("a poem", agent("writer"), agent("editor")));

        dataStorage.replaceAll((key, value) -> "{broken");

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("edited");
        assertThat(agentRuns).containsExactly("writer", "writer", "editor");
    }

    @Test
    void testARunGoesOnWhenDataStorageFails() throws Exception {
        taskKey = "null/-1/springAgent_1";
        dataStorageDown = true;

        answer("writer", prompt -> "draft");
        answer("editor", prompt -> "edited");

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("edited");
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
    void testAGuardrailBetweenAgentsEndsTheRun() throws Exception {
        setGuardrail("secret", Map.of(VIOLATIONS, List.of(Map.of("guardrail", "test"))));

        answer("first", prompt -> "a secret");
        answer("next", prompt -> "next got " + lastText(prompt));

        Object output = run("go", agent("first"), guardrail("check", "STOP"), agent("next"));

        assertThat(output).asString()
            .contains("BLOCKED")
            .contains(VIOLATIONS);
        assertThat(agentRuns).containsExactly("first");
    }

    @Test
    void testAGuardrailThatEndsTheRunLetsTheOthersOfItsGroupFinish() throws Exception {
        setGuardrail("secret", Map.of(VIOLATIONS, List.of(Map.of("guardrail", "test"))));

        answer("other", prompt -> "other");
        answer("next", prompt -> "next");

        Object output = run(
            "the secret", group("parallel", "both", Map.of(), guardrail("check", "STOP"), agent("other")),
            agent("next"));

        assertThat(output).asString()
            .contains("BLOCKED");
        assertThat(agentRuns).containsExactly("other");
    }

    @Test
    void testAConditionUsesWhetherAGuardrailHasPassed() throws Exception {
        setGuardrail("secret", Map.of(VIOLATIONS, List.of(Map.of("guardrail", "test"))));

        answer("publisher", prompt -> "published");
        answer("rewriter", prompt -> "rewrote " + lastText(prompt));

        Map<String, Object> route = group(
            "conditional", "route",
            Map.of(
                "branches",
                List.of(Map.of("condition", "=check.passed", "to", "publisher"), Map.of("to", "rewriter"))),
            agent("publisher"), agent("rewriter"));

        assertThat(run("a poem", guardrail("check", "CONTINUE"), route)).isEqualTo("published");
        assertThat(run("the secret", guardrail("check", "CONTINUE"), route)).isEqualTo("rewrote the secret");
    }

    @Test
    void testAgentsAfterAGuardrailDoNotSeeWhatItRemoved() throws Exception {
        setCleaningGuardrail("secret");

        answer("first", prompt -> "a secret answer");
        answer("next", prompt -> texts(prompt));

        Map<String, Object> next = agent("next", Map.of("userPrompt", "Translate"));

        assertThat(run("the secret", agent("first"), guardrail("check", "STOP"), next))
            .isEqualTo("a *** answer|Translate");
    }

    @Test
    void testASpringAgentIsAToolOfAnotherAgent() throws Exception {
        answer("reader", prompt -> "read " + lastText(prompt));
        answer("expert", prompt -> "knows " + lastText(prompt));

        Map<String, Object> expert = agent("expert", Map.of("userPrompt", "${reader} for ${trigger_1.expected}"));

        assertThat(runTool("a poem", agent("reader"), expert)).isEqualTo("knows read a poem for billing");
    }

    @Test
    void testAnAgentOfAToolCannotWaitForAnApprovalWhenTheCallerCannotPause() throws Exception {
        setPayTool();

        answer("payer", prompt -> "paid");

        assertThatThrownBy(() -> runTool("pay", payer("payer")))
            .hasStackTraceContaining("cannot wait for an approval");
    }

    @Test
    void testAnAgentOfAToolOfARaceCannotWaitForAnApproval() throws Exception {
        setPayTool();
        setCashierTool(payer("payer"));

        script.put("boss", SpringAgentRunActionTest::callCashiers);
        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(run("refund", group("parallel", "race", Map.of("selection", "FIRST"), boss(false)))).asString()
            .startsWith("boss heard")
            .contains("cannot wait for an approval");
        assertThat(suspendReference.get()).isNull();
        assertThat(payments).isEmpty();
    }

    @Test
    void testAnAgentOfAToolWaitsForAnApproval() throws Exception {
        setPayTool();
        setCashierTool(agent("reader"), payer("payer"));

        script.put("boss", SpringAgentRunActionTest::callCashiers);
        answer("reader", prompt -> "bill");
        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(run("refund", boss(false))).isNull();
        assertThat(approvalRequests).containsExactly("payer");
        assertThat(payments).isEmpty();

        assertThat(resume("refund", Map.of("approved", true), boss(false))).asString()
            .startsWith("boss heard")
            .contains("payer got paid payer");
        assertThat(agentRuns).containsExactly("boss", "reader", "payer", "payer", "boss");
        assertThat(payments).containsExactly("payer");
        assertThat(suspendReference.get()).isNull();
    }

    @Test
    void testEachCallOfAToolReportsItsAgentsUnderThatCall() throws Exception {
        taskExecutionId = 502L;

        setCashierTool(agent("reader"));

        script.put("boss", SpringAgentRunActionTest::callCashiers);
        script.put("deputy", SpringAgentRunActionTest::callCashiers);
        answer("reader", prompt -> "bill");

        Map<String, Object> deputy = new HashMap<>(boss(false));

        deputy.put("name", "deputy");
        deputy.put("parameters", agent("deputy").get("parameters"));

        run("refund", boss(false), deputy);

        List<ClusterElementCallRecord> readerRecords = ClusterElementCallRecorder.getInstance()
            .drain(502)
            .records()
            .stream()
            .filter(callRecord -> "reader".equals(callRecord.workflowNodeName()))
            .toList();

        assertThat(readerRecords).hasSize(2)
            .allSatisfy(callRecord -> assertThat(callRecord.parentId()).isNotNull());
        assertThat(
            readerRecords.stream()
                .map(ClusterElementCallRecord::parentId)
                .distinct()).hasSize(2);
    }

    @Test
    void testTheCallerOfAToolGoesOnAfterARejection() throws Exception {
        setPayTool();
        setCashierTool(payer("payer"));

        script.put("boss", SpringAgentRunActionTest::callCashiers);
        script.put("payer", SpringAgentRunActionTest::pay);

        run("refund", boss(false));

        assertThat(resume("refund", Map.of("approved", false, "comment", "too much"), boss(false))).asString()
            .startsWith("boss heard")
            .contains("too much");
        assertThat(payments).isEmpty();
    }

    @Test
    void testAToolAndItsAgentsAskForTheirApprovalsOneAfterTheOther() throws Exception {
        setPayTool();
        setCashierTool(payer("first"), payer("second"));

        script.put("boss", SpringAgentRunActionTest::callCashiers);
        script.put("first", SpringAgentRunActionTest::pay);
        script.put("second", SpringAgentRunActionTest::pay);

        assertThat(run("refund", boss(true))).isNull();
        assertThat(approvalRequests).containsExactly("boss");
        assertThat(agentRuns).containsExactly("boss");

        assertThat(resume("refund", Map.of("approved", true), boss(true))).isNull();
        assertThat(resume("refund", Map.of("approved", true), boss(true))).isNull();
        assertThat(approvalRequests).containsExactly("boss", "first", "second");
        assertThat(payments).containsExactly("first");

        assertThat(resume("refund", Map.of("approved", true), boss(true))).asString()
            .startsWith("boss heard")
            .contains("second got paid second");
        assertThat(agentRuns).containsExactly("boss", "first", "first", "second", "second", "boss");
        assertThat(payments).containsExactly("first", "second");
    }

    @Test
    void testARetryDoesNotCheckTheSameTextAgain() throws Exception {
        taskKey = "null/-1/springAgent_1";

        AtomicInteger checkCount = setCleaningGuardrail("secret");

        answerAfterFailure("next", prompt -> texts(prompt));

        assertThatThrownBy(() -> run("the secret", guardrail("check", "STOP"), agent("next")))
            .hasStackTraceContaining("model is down");
        assertThat(run("the secret", guardrail("check", "STOP"), agent("next"))).asString()
            .startsWith("the ***");
        assertThat(checkCount).hasValue(1);
    }

    @Test
    void testMemoryKeepsThePromptAndTheFinalAnswer() throws Exception {
        ChatMemory chatMemory = setChatMemory();

        answer("writer", prompt -> texts(prompt));
        answer("editor", prompt -> "answer " + (runCount("editor") + 1));

        Map<String, ?> containerElements = chatMemoryElements();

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

    @Test
    void testOnlyTheLastAgentIsStreamed() throws Exception {
        streamed = true;

        answer("writer", prompt -> "a draft");
        answer("editor", prompt -> "a better draft");

        assertThat(run("a poem", agent("writer"), agent("editor"))).isEqualTo("a better draft");
        assertThat(sseEvents).containsExactly("a ", "better ", "draft");
        assertThat(dataStorage).isEmpty();
    }

    @Test
    void testTheLastAgentOfABranchAndOfAGraphIsStreamed() throws Exception {
        streamed = true;

        answer("first", prompt -> "not streamed");
        answer("second", prompt -> "streamed answer");

        Map<String, Object> graph = group(
            "graph", "flow", Map.of("transitions", List.of(Map.of("from", "first", "to", "second"))), agent("first"),
            agent("second"));

        assertThat(
            run(
                "go", group("conditional", "route", Map.of("branches", List.of(Map.of("to", "flow"))), graph)))
                    .isEqualTo("streamed answer");
        assertThat(sseEvents).containsExactly("streamed ", "answer");
    }

    @Test
    void testAnAnswerThatMayNotBeTheLastOneComesAtOnce() throws Exception {
        streamed = true;

        answer("writer", prompt -> "draft " + (runCount("writer") + 1));

        assertThat(run("a poem", group("loop", "refine", Map.of("maxRounds", 2), agent("writer")))).isEqualTo(
            "draft 2");
        assertThat(sseEvents).containsExactly("draft 2");
    }

    @Test
    void testStructuredOutputIsNotStreamedInPieces() throws Exception {
        streamed = true;

        answer("triage", prompt -> "```json\n{\"category\": \"billing\"}\n```");

        assertThat(
            run(
                "I paid twice",
                agent(
                    "triage", Map.of("response", Map.of("responseFormat", "JSON", "responseSchema", CATEGORY_SCHEMA)))))
                        .isEqualTo(Map.of("category", "billing"));
        assertThat(sseEvents).containsExactly("{\"category\": \"billing\"}");
    }

    @Test
    void testAStreamedRunPausesAndGoesOn() throws Exception {
        streamed = true;

        ChatMemory chatMemory = setChatMemory();

        setPayTool();

        answer("triage", prompt -> "billing");
        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(runWith("refund", chatMemoryElements(), agent("triage"), payer("payer"))).isNull();
        assertThat(sseEvents).isEmpty();
        assertThat(
            run("refund", chatMemoryElements(), Map.of("approved", true), agent("triage"), payer("payer"))).isEqualTo(
                "payer got paid payer");
        assertThat(sseEvents.stream()
            .filter(String.class::isInstance)).containsExactly("payer ", "got ", "paid ", "payer");
        assertThat(agentRuns).containsExactly("triage", "payer", "payer");
        assertThat(
            chatMemory.get("conversation_1")
                .stream()
                .map(Message::getText)).containsExactly("refund", "payer got paid payer");
    }

    @Test
    void testAFailedStreamFailsTheRun() {
        streamed = true;

        answer("writer", prompt -> {
            throw new IllegalStateException("model is down");
        });

        assertThatThrownBy(() -> run("a poem", agent("writer"))).hasStackTraceContaining("model is down");
    }

    @Test
    void testFilesOfTheRunReachTheAgentsThatShareTheConversation() throws Exception {
        inputParameters = Map.of("attachments", List.of(file("photo.png", "image/png"), file("a.txt", "text/plain")));

        answer("look", prompt -> "a cat");
        answer("shared", prompt -> texts(prompt));
        answer("isolated", prompt -> texts(prompt));

        run(
            "what is it", agent("look", Map.of("userPrompt", "Describe it")), agent("shared"),
            agent("isolated", Map.of("conversation", "ISOLATED", "userPrompt", "Say hi")));

        assertThat(getImageNumbers("look")).containsExactly(1);
        assertThat(texts(prompts.get("look")
            .getFirst())).isEqualTo("Describe it\ncontent of a.txt");
        assertThat(getImageNumbers("shared")).containsExactly(1);
        assertThat(texts(prompts.get("shared")
            .getFirst())).isEqualTo("Describe it\ncontent of a.txt|a cat|a cat");
        assertThat(getImageNumbers("isolated")).containsExactly(0);
        assertThat(texts(prompts.get("isolated")
            .getFirst())).isEqualTo("Say hi");
    }

    @Test
    void testAPausedRunReadsItsFilesAgain() throws Exception {
        inputParameters = Map.of("attachments", List.of(file("photo.png", "image/png")));

        setPayTool();

        script.put("payer", SpringAgentRunActionTest::pay);

        assertThat(run("refund", payer("payer"))).isNull();

        ActionContext.Suspend suspend = Objects.requireNonNull(suspendReference.get());

        assertThat(JsonUtils.write(suspend.continueParameters())).doesNotContain("image/png");
        assertThat(resume("refund", Map.of("approved", true), payer("payer"))).isEqualTo("payer got paid payer");
        assertThat(getImageNumbers("payer")).containsExactly(1, 1);
    }

    private static FileEntry file(String name, String mimeType) {
        FileEntry fileEntry = mock(FileEntry.class);

        when(fileEntry.getMimeType()).thenReturn(mimeType);
        when(fileEntry.getName()).thenReturn(name);

        return fileEntry;
    }

    private List<Integer> getImageNumbers(String agentName) {
        return prompts.get(agentName)
            .stream()
            .map(prompt -> prompt.getInstructions()
                .stream()
                .filter(UserMessage.class::isInstance)
                .map(UserMessage.class::cast)
                .mapToInt(
                    userMessage -> userMessage.getMedia()
                        .size())
                .sum())
            .toList();
    }

    private static Map<String, ?> chatMemoryElements() {
        Map<String, Object> chatMemoryElement = new HashMap<>(
            element("testComponent/v1/testChatMemory", "chatMemory_1"));

        chatMemoryElement.put("parameters", Map.of("conversationId", "conversation_1"));

        return Map.of("chatMemory", chatMemoryElement);
    }

    private ChatMemory setChatMemory() {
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

        return chatMemory;
    }

    @SafeVarargs
    private static Map<String, Object>[] members(Map<String, Object>... members) {
        return members;
    }

    /**
     * An agent with a tool that needs an approval.
     */
    private static Map<String, Object> payer(String name) {
        Map<String, Object> payer = new HashMap<>(agent(name));

        Map<String, Object> approvalToolGate = new HashMap<>(
            element("aiAgentUtils/v1/approvalToolGate", "approvalToolGate_" + name));

        approvalToolGate.put(
            "clusterElements", Map.of("tools", List.of(element("testComponent/v1/testTools", "tool_" + name))));

        payer.put("clusterElements", Map.of("tools", List.of(approvalToolGate)));

        return payer;
    }

    /**
     * Calls the tool, and answers with its result after that. Only the messages since the question count, because the
     * agent can run more than once.
     */
    private static AssistantMessage pay(Prompt prompt) {
        String agentName = prompt.getInstructions()
            .stream()
            .filter(SystemMessage.class::isInstance)
            .map(Message::getText)
            .findFirst()
            .orElseThrow();

        if (prompt.getInstructions()
            .getLast() instanceof ToolResponseMessage toolResponseMessage) {

            return new AssistantMessage(
                agentName + " got " + JsonUtils.readMap(
                    toolResponseMessage.getResponses()
                        .getFirst()
                        .responseData())
                    .entrySet()
                    .stream()
                    .filter(entry -> !"denied".equals(entry.getKey()) && !entry.getKey()
                        .startsWith("approved"))
                    .map(entry -> String.valueOf(entry.getValue())
                        .replace("\"", ""))
                    .collect(Collectors.joining()));
        }

        return AssistantMessage.builder()
            .content("")
            .toolCalls(
                List.of(
                    new AssistantMessage.ToolCall(
                        "call_" + UUID.randomUUID(), "function", "pay", "{\"payer\":\"" + agentName + "\"}")))
            .build();
    }

    /**
     * An agent whose tool is a Spring Agent of its own.
     */
    private static Map<String, Object> boss(boolean gated) {
        Map<String, Object> boss = new HashMap<>(agent("boss"));
        Map<String, Object> tool = element("testComponent/v1/cashierTool", "cashiers");

        if (gated) {
            Map<String, Object> approvalToolGate = new HashMap<>(
                element("aiAgentUtils/v1/approvalToolGate", "approvalToolGate_boss"));

            approvalToolGate.put("clusterElements", Map.of("tools", List.of(tool)));

            tool = approvalToolGate;
        }

        boss.put("clusterElements", Map.of("tools", List.of(tool)));

        return boss;
    }

    private static AssistantMessage callCashiers(Prompt prompt) {
        if (prompt.getInstructions()
            .getLast() instanceof ToolResponseMessage toolResponseMessage) {

            return new AssistantMessage(
                "boss heard " + toolResponseMessage.getResponses()
                    .getFirst()
                    .responseData());
        }

        return AssistantMessage.builder()
            .content("")
            .toolCalls(
                List.of(
                    new AssistantMessage.ToolCall(
                        "call_" + UUID.randomUUID(), "function", "cashiers", "{\"payer\":\"boss\"}")))
            .build();
    }

    @SafeVarargs
    private void setCashierTool(Map<String, Object>... members) {
        ToolCallbackProviderFunction toolCallbackProviderFunction = (
            inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(
                FunctionToolCallback.builder("cashiers", (Map<?, ?> input) -> {
                    try {
                        return callTool("pay", (ActionContext) context, members);
                    } catch (Exception exception) {
                        throw new IllegalStateException(exception.getMessage(), exception);
                    }
                })
                    .description("Pays bills")
                    .inputType(Map.class)
                    .build());

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            anyString(), anyInt(), eq("cashierTool"))).thenReturn(toolCallbackProviderFunction);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), anyInt(), eq("cashierTool")))
            .thenReturn(clusterElementDefinition);
    }

    private void setPayTool() throws Exception {
        ToolCallback payToolCallback = FunctionToolCallback.builder("pay", (Map<?, ?> input) -> {
            payments.add((String) input.get("payer"));

            return "paid " + input.get("payer");
        })
            .description("Pays")
            .inputType(Map.class)
            .build();

        ToolCallbackProviderFunction toolCallbackProviderFunction = (
            inputParameters, connectionParameters, context) -> ToolCallbackProvider.from(payToolCallback);

        when(clusterElementDefinitionService.<ToolCallbackProviderFunction>getClusterElement(
            anyString(), anyInt(), eq("testTools"))).thenReturn(toolCallbackProviderFunction);

        ClusterElementDefinition clusterElementDefinition = mock(ClusterElementDefinition.class);

        when(clusterElementDefinition.isToolsProvider()).thenReturn(true);
        when(clusterElementDefinitionService.getClusterElementDefinition(anyString(), anyInt(), eq("testTools")))
            .thenReturn(clusterElementDefinition);

        AiAgentUtilsApprovalToolGate approvalToolGate = new AiAgentUtilsApprovalToolGate(
            new ClusterElementToolCallbacks(mock(AiAgentToolFacade.class), clusterElementDefinitionService, List.of()),
            clusterElementDefinitionService);

        when(clusterElementDefinitionService.<MultipleConnectionsToolCallbackProviderFunction>getClusterElement(
            anyString(), anyInt(), eq("approvalToolGate"))).thenReturn(
                approvalToolGate.clusterElementDefinition.getElement());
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

    /**
     * What the editor hears of the agents, without their models and tools.
     */
    private List<String> getAgentCalls() {
        return callEvents.stream()
            .filter(event -> "springAgent".equals(
                event.record()
                    .componentName()))
            .map(event -> event.record()
                .workflowNodeName() + " " + event.type())
            .toList();
    }

    /**
     * The first call of the agent's model fails, and does not count as a run.
     */
    private void answerAfterFailure(String agentName, Function<Prompt, String> answerFunction) {
        script.put(agentName, prompt -> {
            if (runCount(agentName) == 0) {
                throw new IllegalStateException("model is down");
            }

            return new AssistantMessage(answerFunction.apply(prompt));
        });
    }

    /**
     * Waits until the checkpoint has the result, which is when its list is saved after the value.
     */
    private void waitUntilSaved(String result) {
        Awaitility.await()
            .until(() -> dataStorage.size() == 3 && dataStorage.values()
                .stream()
                .anyMatch(value -> value.contains(result)));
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

        return run(text, containerElements, null, members);
    }

    /**
     * Runs the agents as a tool that an AI Agent calls.
     */
    @SafeVarargs
    private Object runTool(String text, Map<String, Object>... members) throws Exception {
        return callTool(text, createActionContext(), members);
    }

    @SafeVarargs
    private Object callTool(String text, ActionContext actionContext, Map<String, Object>... members)
        throws Exception {

        Map<String, Object> tool = Map.of(
            "clusterElements",
            Map.of("model", element("testComponent/v1/testModel", "model_1"), "agents", List.of(members)), "name",
            "springAgent_1", "parameters", Map.of(), "type", "springAgent/v1/springAgent");

        Map<String, Object> evaluatedTask = MemberExpressions.evaluate(
            "aiAgent/v1/chat", Map.of("clusterElements", Map.of("tools", List.of(tool))),
            Map.of("trigger_1", Map.of("expected", "billing")), EVALUATOR);

        ClusterElementMap clusterElementMap = ClusterElementMap.of(evaluatedTask);

        List<ClusterElement> tools = clusterElementMap.getClusterElements(BaseToolFunction.TOOLS);

        ClusterElement clusterElement = tools.getFirst();

        MultipleConnectionsToolFunction toolFunction = SpringAgentRunAction.toolOf(
            mock(AiAgentToolFacade.class), clusterElementDefinitionService,
            _ -> DefaultToolCallingManager.builder()
                .toolCallbackResolver(new DelegatingToolCallbackResolver(List.of()))
                .build(),
            List.of(), EVALUATOR)
            .getElement();

        ClusterElementContextAware clusterElementContext = mock(ClusterElementContextAware.class);

        when(clusterElementContext.toActionContext("springAgent", 1, "run", null)).thenReturn(actionContext);

        return toolFunction.apply(
            MockParametersFactory.create(Map.of("userPrompt", text)), MockParametersFactory.create(Map.of()),
            ParametersFactory.create(clusterElement.getExtensions()),
            Map.of("model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null)), clusterElementContext);
    }

    /**
     * Resumes the paused run with what a person answered.
     */
    @SafeVarargs
    private @Nullable Object resume(String text, Map<String, ?> data, Map<String, Object>... members)
        throws Exception {

        return run(text, Map.of(), data, members);
    }

    @SafeVarargs
    private @Nullable Object run(
        String text, Map<String, ?> containerElements, @Nullable Map<String, ?> resumeData,
        Map<String, Object>... members) throws Exception {

        Map<String, Object> clusterElements = new HashMap<>();

        clusterElements.put("model", element("testComponent/v1/testModel", "model_1"));
        clusterElements.put("agents", List.of(members));
        clusterElements.putAll(containerElements);

        // the coordinator evaluates the task before the worker runs it

        Map<String, Object> extensions = MemberExpressions.evaluate(
            "springAgent/v1/run", Map.of("clusterElements", clusterElements),
            Map.of("trigger_1", Map.of("expected", "billing", "text", text)), EVALUATOR);

        ToolCallingManager toolCallingManager = DefaultToolCallingManager.builder()
            .toolCallbackResolver(new DelegatingToolCallbackResolver(List.of()))
            .build();

        ActionDefinition actionDefinition = streamed
            ? SpringAgentRunAction.streamOf(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, _ -> toolCallingManager, List.of(),
                EVALUATOR)
            : SpringAgentRunAction.of(
                mock(AiAgentToolFacade.class), clusterElementDefinitionService, _ -> toolCallingManager, List.of(),
                EVALUATOR);

        Map<String, Object> inputParameterMap = new HashMap<>(inputParameters);

        inputParameterMap.put("userPrompt", text);

        Parameters parameters = MockParametersFactory.create(inputParameterMap);
        Map<String, ComponentConnection> connectionParameters = Map.of(
            "model_1", new ComponentConnection("testComponent", 1, 1L, Map.of(), null));

        if (resumeData == null && streamed) {
            MultipleConnectionsStreamPerformFunction performFunction =
                (MultipleConnectionsStreamPerformFunction) actionDefinition.getPerform()
                    .orElseThrow();

            return noteApprovalRequest(
                receive(
                    performFunction.apply(
                        parameters, connectionParameters, MockParametersFactory.create(extensions),
                        createActionContext())));
        }

        if (resumeData == null) {
            MultipleConnectionsPerformFunction performFunction =
                (MultipleConnectionsPerformFunction) actionDefinition.getPerform()
                    .orElseThrow();

            return noteApprovalRequest(
                performFunction.apply(
                    parameters, connectionParameters, MockParametersFactory.create(extensions),
                    createActionContext()));
        }

        MultipleConnectionsResumePerformFunction resumePerformFunction =
            (MultipleConnectionsResumePerformFunction) actionDefinition.getResumePerform()
                .orElseThrow();

        ActionContext.Suspend suspend = Objects.requireNonNull(suspendReference.getAndSet(null));

        Object output = resumePerformFunction.apply(
            parameters, connectionParameters, MockParametersFactory.create(extensions),
            ParametersFactory.create(JsonUtils.readMap(JsonUtils.write(suspend.continueParameters()))),
            ParametersFactory.create(resumeData), createActionContext());

        return noteApprovalRequest(
            output instanceof SseEmitterHandler sseEmitterHandler ? receive(sseEmitterHandler) : output);
    }

    /**
     * Receives the stream, and returns the output of the task.
     */
    private @Nullable Object receive(SseEmitterHandler sseEmitterHandler) throws Exception {
        CompletableFuture<@Nullable Object> completableFuture = new CompletableFuture<>();
        AtomicReference<@Nullable Object> outputReference = new AtomicReference<>();

        sseEmitterHandler.handle(new SseEmitterHandler.SseEmitter() {

            @Override
            public void addTimeoutListener(Runnable timeoutListener) {
                assertThat(timeoutListener).isNotNull();
            }

            @Override
            public void complete() {
                completableFuture.complete(outputReference.get());
            }

            @Override
            public void error(Throwable throwable) {
                completableFuture.completeExceptionally(throwable);
            }

            @Override
            public void send(Object data) {
                sseEvents.add(data);
            }

            @Override
            public void setOutput(Object output) {
                outputReference.set(output);
            }
        });

        return completableFuture.get(20, TimeUnit.SECONDS);
    }

    private @Nullable Object noteApprovalRequest(@Nullable Object output) {
        ActionContext.Suspend suspend = suspendReference.get();

        if (suspend != null) {
            Parameters nestedContinueParameters = NestedAgentSuspension.fetch(suspend.continueParameters());

            GatedToolSuspension gatedToolSuspension = GatedToolSuspension.from(
                nestedContinueParameters == null
                    ? suspend.continueParameters() : nestedContinueParameters.toMap())
                .orElseThrow();

            approvalRequests.add((String) JsonUtils.readMap(gatedToolSuspension.toolInput())
                .get("payer"));
        }

        return output;
    }

    private ActionContext createActionContext() {
        ActionContextAware actionContext = createActionContext(suspendReference, () -> true);

        if (taskExecutionId != null) {
            when(actionContext.getJobId()).thenReturn(1L);
            when(actionContext.getTaskExecutionId()).thenReturn(taskExecutionId);
            when(actionContext.createMemberContext(any())).thenAnswer(invocation -> {
                ActionContextAware memberContext = createActionContext(
                    new AtomicReference<>(), invocation.getArgument(0));

                when(memberContext.getJobId()).thenReturn(1L);
                when(memberContext.getTaskExecutionId()).thenReturn(taskExecutionId);

                return memberContext;
            });
        }

        if (taskKey != null) {
            ActionContext.Data data = createData();

            when(actionContext.getJobId()).thenReturn(1L);
            when(actionContext.getTaskKey()).thenReturn(taskKey);
            when(actionContext.getEarlierJobIds()).thenReturn(List.copyOf(earlierJobData.descendingKeySet()));
            when(actionContext.fetchEarlierJobData(anyLong(), anyString())).thenAnswer(
                invocation -> Optional.ofNullable(
                    earlierJobData.get(invocation.<Long>getArgument(0))
                        .get(invocation.<String>getArgument(1))));
            when(actionContext.data(any())).thenAnswer(invocation -> {
                Context.ContextFunction<ActionContext.Data, Object> contextFunction = invocation.getArgument(0);

                return contextFunction.apply(data);
            });
        }

        return actionContext;
    }

    private ActionContext.Data createData() {
        ActionContext.Data data = mock(ActionContext.Data.class);

        when(data.fetch(eq(Scope.CURRENT_EXECUTION), anyString())).thenAnswer(invocation -> {
            checkDataStorage();

            return Optional.ofNullable(dataStorage.get(invocation.<String>getArgument(1)));
        });
        when(data.put(eq(Scope.CURRENT_EXECUTION), anyString(), any())).thenAnswer(invocation -> {
            checkDataStorage();

            String key = invocation.getArgument(1);
            byte[] bytes = JsonUtils.writeValueAsBytes(invocation.getArgument(2));

            // the limits of the database
            assertThat(key).hasSizeLessThanOrEqualTo(256);
            assertThat(bytes).hasSizeLessThanOrEqualTo(409600);

            dataStorage.put(key, JsonUtils.read(new String(bytes, StandardCharsets.UTF_8), String.class));

            return null;
        });
        when(data.remove(eq(Scope.CURRENT_EXECUTION), anyString())).thenAnswer(invocation -> {
            dataStorage.remove(invocation.<String>getArgument(1));

            return null;
        });

        return data;
    }

    private Map<String, String> moveDataToEarlierJob(long jobId) {
        Map<String, String> jobData = Map.copyOf(dataStorage);

        dataStorage.clear();
        earlierJobData.put(jobId, jobData);

        return jobData;
    }

    /**
     * Returns the stored results without the list of their ids, which has a key without an id.
     */
    private static Map<String, String> getResults(Map<String, String> jobData) {
        int keyLength = jobData.keySet()
            .stream()
            .mapToInt(String::length)
            .min()
            .orElseThrow();

        return jobData.entrySet()
            .stream()
            .filter(entry -> entry.getKey()
                .length() > keyLength)
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private void checkDataStorage() {
        if (dataStorageDown) {
            throw new IllegalStateException("Data Storage is down");
        }
    }

    @SuppressWarnings("unchecked")
    private static ActionContextAware createActionContext(
        AtomicReference<ActionContext.@Nullable Suspend> suspendReference, BooleanSupplier suspendReservation) {

        AtomicBoolean suspendDeferred = new AtomicBoolean();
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
        doAnswer(invocation -> {
            suspendReference.set(invocation.getArgument(0));

            return null;
        }).when(actionContext)
            .suspend(any());
        when(actionContext.file(any())).thenAnswer(invocation -> {
            Context.File contextFile = mock(Context.File.class);

            when(contextFile.readToString(any())).thenAnswer(
                fileInvocation -> "content of " + fileInvocation.<FileEntry>getArgument(0)
                    .getName());
            when(contextFile.readAllBytes(any())).thenReturn(new byte[] {
                1, 2, 3
            });

            Context.ContextFunction<Context.File, Object> contextFunction = invocation.getArgument(0);

            return contextFunction.apply(contextFile);
        });
        when(actionContext.isEditorEnvironment()).thenReturn(true);
        when(actionContext.isPausableTestRun()).thenReturn(true);
        when(actionContext.withoutTestRunPause()).thenReturn(actionContext);
        when(actionContext.getSuspend()).thenAnswer(invocation -> suspendReference.get());
        when(actionContext.mustDeferSuspend()).thenAnswer(invocation -> {
            boolean deferred = !suspendReservation.getAsBoolean();

            suspendDeferred.compareAndSet(false, deferred);

            return deferred;
        });
        when(actionContext.isSuspendDeferred()).thenAnswer(invocation -> suspendDeferred.get());
        when(actionContext.createMemberContext(any())).thenAnswer(
            invocation -> createActionContext(new AtomicReference<>(), invocation.getArgument(0)));

        return actionContext;
    }

    private static Map<String, Object> guardrail(String name, String onViolation) {
        return Map.of(
            "clusterElements",
            Map.of("guardrails", List.of(element("testComponent/v1/testGuardrail", name + "_element"))), "name", name,
            "parameters", Map.of("onViolation", onViolation), "type", "springAgent/v1/guardrail");
    }

    private AtomicInteger setCleaningGuardrail(String removedWord) {
        AtomicInteger callCount = new AtomicInteger();

        setGuardrail((chatClientRequest, callAdvisorChain) -> {
            callCount.incrementAndGet();

            Prompt prompt = chatClientRequest.prompt();

            Prompt cleanedPrompt = prompt.augmentUserMessage(
                userMessage -> new UserMessage(
                    Objects.requireNonNull(userMessage.getText())
                        .replace(removedWord, "***")));

            return callAdvisorChain.nextCall(
                chatClientRequest.mutate()
                    .prompt(cleanedPrompt)
                    .build());
        });

        return callCount;
    }

    private void setGuardrail(String blockedWord) {
        setGuardrail(blockedWord, Map.of());
    }

    private void setGuardrail(String blockedWord, Map<String, Object> metadata) {
        setGuardrail((chatClientRequest, callAdvisorChain) -> {
            Prompt prompt = chatClientRequest.prompt();

            if (lastText(prompt).contains(blockedWord)) {
                ChatResponse.Builder chatResponseBuilder = ChatResponse.builder()
                    .generations(List.of(new Generation(new AssistantMessage("BLOCKED"))));

                metadata.forEach(chatResponseBuilder::metadata);

                return ChatClientResponse.builder()
                    .chatResponse(chatResponseBuilder.build())
                    .context(chatClientRequest.context())
                    .build();
            }

            return callAdvisorChain.nextCall(chatClientRequest);
        });
    }

    private void setGuardrail(BiFunction<ChatClientRequest, CallAdvisorChain, ChatClientResponse> guardrail) {
        CallAdvisor callAdvisor = new CallAdvisor() {

            @Override
            public ChatClientResponse adviseCall(
                ChatClientRequest chatClientRequest, CallAdvisorChain callAdvisorChain) {

                return guardrail.apply(chatClientRequest, callAdvisorChain);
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
                .orElse(SIMULATION);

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
        public Flux<ChatResponse> stream(Prompt prompt) {
            return Flux.defer(() -> {
                ChatResponse chatResponse = call(prompt);

                AssistantMessage assistantMessage = Objects.requireNonNull(chatResponse.getResult())
                    .getOutput();

                String text = Objects.requireNonNullElse(assistantMessage.getText(), "");

                return text.isEmpty() ? Flux.just(chatResponse) : Flux.fromArray(text.split("(?<= )"))
                    .map(word -> new ChatResponse(List.of(new Generation(new AssistantMessage(word)))));
            });
        }

        @Override
        public ToolCallingChatOptions getOptions() {
            return ToolCallingChatOptions.builder()
                .build();
        }
    }
}
