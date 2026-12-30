/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.executor;

import static com.bytechef.platform.component.definition.ai.agent.ModelFunction.MODEL;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultConclusion;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalRunStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeScope;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.executor.AiAgentEvalTranscripts.Turn;
import com.bytechef.ee.platform.ai.agent.eval.file.storage.AiAgentEvalFileStorage;
import com.bytechef.ee.platform.ai.agent.eval.judge.AiAgentJudgeFactory;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalRunService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import com.bytechef.ee.platform.ai.agent.eval.simulator.UserSimulator;
import com.bytechef.ee.platform.ai.agent.eval.simulator.UserSimulator.SimulationResult;
import com.bytechef.platform.ai.advisor.TextGenerationFirstAdvisor;
import com.bytechef.platform.ai.constant.AiAgentSimulationConstants;
import com.bytechef.platform.ai.usage.AiUsageContext;
import com.bytechef.platform.ai.usage.AiUsageContextHolder;
import com.bytechef.platform.ai.usage.AiUsageSource;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.platform.component.definition.ai.agent.ModelFunction;
import com.bytechef.platform.component.facade.ClusterElementDefinitionFacade;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.platform.component.visibility.exception.ComponentDisabledException;
import com.bytechef.platform.configuration.domain.ClusterElement;
import com.bytechef.platform.configuration.domain.ClusterElementMap;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.AiAgentTestResult;
import edu.umd.cs.findbugs.annotations.Nullable;
import io.github.markpollack.judge.Judge;
import io.github.markpollack.judge.completion.CompletionEvidence;
import io.github.markpollack.judge.completion.CompletionStatus;
import io.github.markpollack.judge.judgment.Judgment;
import io.github.markpollack.judge.verdict.Verdict;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
public class AiAgentEvalRunExecutor {

    private static final Logger log = LoggerFactory.getLogger(AiAgentEvalRunExecutor.class);

    private static final String MODEL_CHECK_FAILED_TEXT =
        "The result was not judged because ByteChef could not check whether an administrator disabled the model " +
            "'%s'. Try again later.";

    private final AiAgentEvalFileStorage agentEvalFileStorage;
    private final AiAgentEvalResultService agentEvalResultService;
    private final AiAgentEvalRunService agentEvalRunService;
    private final AiAgentEvalScenarioService agentEvalScenarioService;
    private final AiAgentJudgeFactory agentJudgeFactory;
    private final AiAgentJudgeService agentJudgeService;
    private final AiAgentJudgeVerdictService agentJudgeVerdictService;
    private final AiAgentScenarioJudgeService agentScenarioJudgeService;
    private final AiAgentScenarioToolSimulationService agentScenarioToolSimulationService;
    private final AiAgentTestFacade aiAgentTestFacade;
    private final ClusterElementDefinitionFacade clusterElementDefinitionFacade;
    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private final ConnectionService connectionService;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    AiAgentEvalRunExecutor(
        AiAgentEvalFileStorage agentEvalFileStorage, AiAgentEvalResultService agentEvalResultService,
        AiAgentEvalRunService agentEvalRunService, AiAgentEvalScenarioService agentEvalScenarioService,
        AiAgentJudgeFactory agentJudgeFactory, AiAgentJudgeService agentJudgeService,
        AiAgentJudgeVerdictService agentJudgeVerdictService, AiAgentScenarioJudgeService agentScenarioJudgeService,
        AiAgentScenarioToolSimulationService agentScenarioToolSimulationService,
        AiAgentTestFacade aiAgentTestFacade, ClusterElementDefinitionFacade clusterElementDefinitionFacade,
        ClusterElementDefinitionService clusterElementDefinitionService,
        ConnectionService connectionService, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.agentEvalFileStorage = agentEvalFileStorage;
        this.agentEvalResultService = agentEvalResultService;
        this.agentEvalRunService = agentEvalRunService;
        this.agentEvalScenarioService = agentEvalScenarioService;
        this.agentJudgeFactory = agentJudgeFactory;
        this.agentJudgeService = agentJudgeService;
        this.agentJudgeVerdictService = agentJudgeVerdictService;
        this.agentScenarioJudgeService = agentScenarioJudgeService;
        this.agentScenarioToolSimulationService = agentScenarioToolSimulationService;
        this.aiAgentTestFacade = aiAgentTestFacade;
        this.clusterElementDefinitionFacade = clusterElementDefinitionFacade;
        this.clusterElementDefinitionService = clusterElementDefinitionService;
        this.connectionService = connectionService;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Async("agentEvalExecutor")
    public void executeRunAsync(long evalRunId, List<Long> scenarioIds, List<Long> aiAgentJudgeIds) {
        AiAgentEvalRun evalRun = agentEvalRunService.getAgentEvalRun(evalRunId);

        AiUsageContext.Builder builder = AiUsageContext.builder(AiUsageSource.WORKFLOW);

        AiUsageContext aiUsageContext = builder.environmentId(evalRun.getEnvironmentId())
            .workflowId(evalRun.getWorkflowId())
            .build();

        AiUsageContextHolder.runWith(
            aiUsageContext, () -> executeRun(evalRunId, scenarioIds, aiAgentJudgeIds));
    }

    private void executeRun(long evalRunId, List<Long> scenarioIds, List<Long> aiAgentJudgeIds) {
        AiAgentEvalRun evalRun = agentEvalRunService.getAgentEvalRun(evalRunId);

        Workflow workflow = workflowService.getWorkflow(evalRun.getWorkflowId());

        evalRun.setAgentVersion("v" + workflow.getVersion());
        evalRun.setStatus(AiAgentEvalRunStatus.RUNNING);
        evalRun.setStartedDate(Instant.now());

        evalRun = agentEvalRunService.updateAgentEvalRun(evalRun);

        JudgeModel judgeModel = createAgentJudgeModel(evalRun);

        List<AiAgentEvalScenario> allScenarios = agentEvalScenarioService.getAgentEvalScenarios(
            evalRun.getAgentEvalTestId());

        List<AiAgentEvalScenario> scenarios = (scenarioIds == null || scenarioIds.isEmpty())
            ? allScenarios
            : allScenarios.stream()
                .filter(scenario -> scenarioIds.contains(scenario.getId()))
                .toList();

        List<Double> resultScores = new ArrayList<>();
        int totalInputTokens = 0;
        int totalOutputTokens = 0;

        for (AiAgentEvalScenario scenario : scenarios) {
            int numberOfRuns = Math.max(1, scenario.getNumberOfRuns());

            for (int runIndex = 1; runIndex <= numberOfRuns; runIndex++) {
                if (isCancelled(evalRunId)) {
                    log.info("Eval run {} was cancelled, aborting execution", evalRunId);

                    finalizeRun(evalRunId, resultScores, totalInputTokens, totalOutputTokens);

                    return;
                }

                AiAgentEvalResult evalResult = new AiAgentEvalResult();

                evalResult.setAgentEvalRunId(evalRunId);
                evalResult.setAgentEvalScenarioId(scenario.getId());
                evalResult.setStatus(AiAgentEvalResultStatus.RUNNING);
                evalResult.setRunIndex(runIndex);

                evalResult = agentEvalResultService.createAgentEvalResult(evalResult);

                try {
                    ScenarioExecutionResult executionResult = executeScenario(
                        evalRun, scenario, evalRunId, judgeModel);

                    String agentResponse = executionResult.agentResponse();
                    String transcriptJson = executionResult.transcriptJson();

                    evalResult.setInputTokens(executionResult.inputTokens());
                    evalResult.setOutputTokens(executionResult.outputTokens());

                    totalInputTokens += executionResult.inputTokens();
                    totalOutputTokens += executionResult.outputTokens();

                    evalResult.setTranscriptFileEntry(
                        agentEvalFileStorage.storeTranscriptFile(
                            "transcript_" + evalResult.getId() + ".json",
                            transcriptJson.getBytes(StandardCharsets.UTF_8)));

                    evalResult = judgeResult(
                        evalRun, scenario, evalResult, agentResponse, transcriptJson, judgeModel, aiAgentJudgeIds);

                    Double score = evalResult.getScore();

                    if (score != null) {
                        resultScores.add(score);
                    }
                } catch (Exception exception) {
                    log.error(
                        "Error executing scenario {} (run {}) for eval run {}",
                        scenario.getId(), runIndex, evalRunId, exception);

                    evalResult.setStatus(AiAgentEvalResultStatus.FAILED);
                    evalResult.setErrorMessage(
                        exception.getClass()
                            .getSimpleName() + ": " + exception.getMessage());

                    agentEvalResultService.updateAgentEvalResult(evalResult);

                    resultScores.add(0.0);
                }

                evalRun = agentEvalRunService.getAgentEvalRun(evalRunId);

                evalRun.setCompletedScenarios(evalRun.getCompletedScenarios() + 1);

                evalRun = agentEvalRunService.updateAgentEvalRun(evalRun);
            }
        }

        finalizeRun(evalRunId, resultScores, totalInputTokens, totalOutputTokens);
    }

    private JudgeModel createAgentJudgeModel(AiAgentEvalRun aiAgentEvalRun) {
        try {
            Workflow workflow = workflowService.getWorkflow(aiAgentEvalRun.getWorkflowId());

            WorkflowTask workflowTask = workflow.getTasks(true)
                .stream()
                .filter(task -> Objects.equals(task.getName(), aiAgentEvalRun.getWorkflowNodeName()))
                .findFirst()
                .orElseThrow(
                    () -> new IllegalArgumentException(
                        "Workflow task not found: %s".formatted(aiAgentEvalRun.getWorkflowNodeName())));

            Map<String, ?> extensions = workflowTask.getExtensions();

            ClusterElementMap clusterElementMap = ClusterElementMap.of(extensions);

            ClusterElement modelClusterElement = clusterElementMap.getClusterElement(MODEL);

            Long connectionId = workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                aiAgentEvalRun.getWorkflowId(), aiAgentEvalRun.getWorkflowNodeName(),
                aiAgentEvalRun.getEnvironmentId())
                .stream()
                .filter(
                    connection -> Objects.equals(
                        connection.getWorkflowConnectionKey(), modelClusterElement.getWorkflowNodeName()))
                .map(WorkflowTestConfigurationConnection::getConnectionId)
                .findFirst()
                .orElse(null);

            if (connectionId == null) {
                log.warn(
                    "No test connection configured for MODEL cluster element '{}' in workflow '{}'. " +
                        "LLM judges will not be functional.",
                    modelClusterElement.getWorkflowNodeName(), aiAgentEvalRun.getWorkflowId());

                return JudgeModel.MISSING;
            }

            Optional<RuntimeException> refusalOptional = fetchModelRefusal(
                modelClusterElement.getComponentName(), modelClusterElement.getComponentVersion(),
                modelClusterElement.getClusterElementName());

            if (refusalOptional.isPresent()) {
                return new JudgeModel(null, refusalOptional.get());
            }

            Connection connection = connectionService.getConnection(connectionId);

            ComponentConnection componentConnection = new ComponentConnection(
                modelClusterElement.getComponentName(), modelClusterElement.getComponentVersion(), connectionId,
                connection.getParameters(), connection.getAuthorizationType());

            ModelFunction modelFunction = clusterElementDefinitionService.getClusterElement(
                modelClusterElement.getComponentName(), modelClusterElement.getComponentVersion(),
                modelClusterElement.getClusterElementName());

            ChatModel chatModel = (ChatModel) modelFunction.apply(
                ParametersFactory.create(modelClusterElement.getParameters()),
                ParametersFactory.create(componentConnection.getParameters()), false);

            return new JudgeModel(
                ChatClient.builder(chatModel)
                    .defaultAdvisors(new TextGenerationFirstAdvisor()),
                null);
        } catch (Exception exception) {
            log.warn(
                "Failed to build ChatClient for LLM judges in eval run {}. LLM judges will not be functional.",
                aiAgentEvalRun.getId(), exception);

            return JudgeModel.MISSING;
        }
    }

    private JudgeModel createJudgeModel(Map<String, Object> configuration) {
        Object connectionIdValue = configuration.get("connectionId");

        if (!(connectionIdValue instanceof Number connectionIdNumber)) {
            return JudgeModel.MISSING;
        }

        long connectionId = connectionIdNumber.longValue();

        try {
            Connection connection = connectionService.getConnection(connectionId);

            ComponentConnection componentConnection = new ComponentConnection(
                connection.getComponentName(), connection.getConnectionVersion(), connectionId,
                connection.getParameters(), connection.getAuthorizationType());

            String componentName = configuration.containsKey("componentName")
                ? (String) configuration.get("componentName")
                : connection.getComponentName();

            int componentVersion = configuration.containsKey("componentVersion")
                ? ((Number) configuration.get("componentVersion")).intValue()
                : connection.getConnectionVersion();

            Optional<RuntimeException> refusalOptional = fetchModelRefusal(componentName, componentVersion, "model");

            if (refusalOptional.isPresent()) {
                return new JudgeModel(null, refusalOptional.get());
            }

            ModelFunction modelFunction = clusterElementDefinitionService.getClusterElement(
                componentName, componentVersion, "model");

            Map<String, Object> modelParameters = new HashMap<>();

            if (configuration.containsKey("model")) {
                modelParameters.put("model", configuration.get("model"));
            }

            ChatModel chatModel = (ChatModel) modelFunction.apply(
                ParametersFactory.create(modelParameters),
                ParametersFactory.create(componentConnection.getParameters()), false);

            return new JudgeModel(
                ChatClient.builder(chatModel)
                    .defaultAdvisors(new TextGenerationFirstAdvisor()),
                null);
        } catch (Exception exception) {
            log.warn(
                "Failed to build ChatClient from connection {}. LLM judge will not be functional.",
                connectionId, exception);

            return JudgeModel.MISSING;
        }
    }

    private Optional<RuntimeException> fetchModelRefusal(
        String componentName, int componentVersion, String clusterElementName) {

        try {
            clusterElementDefinitionFacade.checkToolEnabled(componentName, componentVersion, clusterElementName);

            return Optional.empty();
        } catch (ComponentDisabledException componentDisabledException) {
            return Optional.of(componentDisabledException);
        } catch (RuntimeException exception) {
            log.warn("Could not check whether the model {} of a judge is disabled", componentName, exception);

            return Optional.of(new IllegalStateException(MODEL_CHECK_FAILED_TEXT.formatted(componentName)));
        }
    }

    private List<Judge> collectJudges(
        AiAgentEvalRun evalRun, AiAgentEvalScenario scenario, JudgeModel defaultJudgeModel,
        List<Long> aiAgentJudgeIds, Supplier<CompletionEvidence> evidence) {

        List<Judge> judges = new ArrayList<>();

        List<AiAgentJudge> aiAgentJudges = agentJudgeService.getAgentJudges(
            evalRun.getWorkflowId(), evalRun.getWorkflowNodeName());

        for (AiAgentJudge agentJudge : aiAgentJudges) {
            if (!aiAgentJudgeIds.isEmpty() && !aiAgentJudgeIds.contains(agentJudge.getId())) {
                continue;
            }

            ChatClient.Builder chatClientBuilder = resolveJudgeChatClientBuilder(
                agentJudge.getType(), agentJudge.getConfiguration(), defaultJudgeModel);

            if (agentJudge.getType() == AiAgentJudgeType.LLM_RULE && chatClientBuilder == null) {
                log.warn("Skipping LLM judge '{}' — no ChatClient available", agentJudge.getName());

                continue;
            }

            judges.add(
                agentJudgeFactory.createJudge(
                    agentJudge.getName(), agentJudge.getType(), agentJudge.getConfiguration(), chatClientBuilder,
                    evidence));
        }

        List<AiAgentScenarioJudge> scenarioJudges = agentScenarioJudgeService.getAgentScenarioJudges(scenario.getId());

        for (AiAgentScenarioJudge scenarioJudge : scenarioJudges) {
            ChatClient.Builder chatClientBuilder = resolveJudgeChatClientBuilder(
                scenarioJudge.getType(), scenarioJudge.getConfiguration(), defaultJudgeModel);

            if (scenarioJudge.getType() == AiAgentJudgeType.LLM_RULE && chatClientBuilder == null) {
                log.warn("Skipping LLM judge '{}' — no ChatClient available", scenarioJudge.getName());

                continue;
            }

            judges.add(
                agentJudgeFactory.createJudge(
                    scenarioJudge.getName(), scenarioJudge.getType(), scenarioJudge.getConfiguration(),
                    chatClientBuilder, evidence));
        }

        return judges;
    }

    private ScenarioExecutionResult executeScenario(
        AiAgentEvalRun evalRun, AiAgentEvalScenario scenario, long evalRunId, JudgeModel judgeModel) {

        if (scenario.getType() == AiAgentScenarioType.MULTI_TURN) {
            return executeMultiTurnScenario(evalRun, scenario, evalRunId, judgeModel);
        }

        UUID uuid = UUID.randomUUID();

        String conversationId = uuid.toString();

        Map<String, Map<String, String>> toolSimulations = loadToolSimulations(scenario.getId());

        AiAgentTestResult testResult = aiAgentTestFacade.executeAiAgentActionWithUsage(
            evalRun.getWorkflowId(), evalRun.getWorkflowNodeName(), evalRun.getEnvironmentId(),
            conversationId, scenario.getUserMessage(), List.of(), toolSimulations);

        String agentResponse = extractAgentResponse(testResult.output());

        String transcriptJson = AiAgentEvalTranscripts.toSingleTurnJson(
            scenario.getUserMessage(), agentResponse, testResult.toolCalls(), scenario.getExpectedOutput());

        return new ScenarioExecutionResult(
            agentResponse, transcriptJson, testResult.promptTokens(), testResult.completionTokens());
    }

    private ScenarioExecutionResult executeMultiTurnScenario(
        AiAgentEvalRun evalRun, AiAgentEvalScenario scenario, long evalRunId, JudgeModel judgeModel) {

        ChatClient.Builder chatClientBuilder = judgeModel.getChatClientBuilder();

        if (chatClientBuilder == null) {
            throw new IllegalStateException(
                "Multi-turn scenario '%s' requires an AI connection for user simulation, "
                    .formatted(scenario.getName()) +
                    "but no model connection is configured. Please configure a model connection in the test settings.");
        }

        ChatClient chatClient = chatClientBuilder.build();

        UserSimulator userSimulator = new UserSimulator(chatClient, scenario.getPersonaPrompt());

        Map<String, Map<String, String>> toolSimulations = loadToolSimulations(scenario.getId());

        UUID uuid = UUID.randomUUID();

        String conversationId = uuid.toString();

        List<Map<String, String>> conversationHistory = new ArrayList<>();
        List<Turn> transcriptTurns = new ArrayList<>();

        int accumulatedPromptTokens = 0;
        int accumulatedCompletionTokens = 0;

        String userMessage;
        String scenarioUserMessage = scenario.getUserMessage();

        if (scenarioUserMessage != null && !scenarioUserMessage.isBlank()) {
            userMessage = scenarioUserMessage;
        } else {
            SimulationResult initialSimulation = userSimulator.generateNextMessage(Collections.emptyList());

            userMessage = initialSimulation.message();
            accumulatedPromptTokens += initialSimulation.promptTokens();
            accumulatedCompletionTokens += initialSimulation.completionTokens();
        }

        String lastAgentResponse = "";

        for (int turnIndex = 0; turnIndex < scenario.getMaxTurns(); turnIndex++) {
            AiAgentTestResult testResult = aiAgentTestFacade.executeAiAgentActionWithUsage(
                evalRun.getWorkflowId(), evalRun.getWorkflowNodeName(), evalRun.getEnvironmentId(),
                conversationId, userMessage, List.of(), toolSimulations);

            String agentResponse = extractAgentResponse(testResult.output());

            accumulatedPromptTokens += testResult.promptTokens();
            accumulatedCompletionTokens += testResult.completionTokens();

            lastAgentResponse = agentResponse;

            conversationHistory.add(Map.of("role", "user", "content", userMessage));
            transcriptTurns.add(new Turn("user", userMessage, List.of()));

            conversationHistory.add(Map.of("role", "assistant", "content", agentResponse));
            transcriptTurns.add(new Turn("assistant", agentResponse, testResult.toolCalls()));

            if (isCancelled(evalRunId)) {
                break;
            }

            if (turnIndex < scenario.getMaxTurns() - 1) {
                SimulationResult simulationResult = userSimulator.generateNextMessage(conversationHistory);

                accumulatedPromptTokens += simulationResult.promptTokens();
                accumulatedCompletionTokens += simulationResult.completionTokens();

                if (userSimulator.isConversationComplete(simulationResult.message())) {
                    break;
                }

                userMessage = simulationResult.message();
            }
        }

        String transcriptJson = AiAgentEvalTranscripts.toMultiTurnJson(transcriptTurns, scenario.getExpectedOutput());

        return new ScenarioExecutionResult(
            lastAgentResponse, transcriptJson, accumulatedPromptTokens, accumulatedCompletionTokens);
    }

    private String extractAgentResponse(Object result) {
        if (result instanceof String stringResult) {
            return stringResult;
        }

        if (result instanceof Map<?, ?> mapResult) {
            Object content = mapResult.get("content");

            if (content != null) {
                return content.toString();
            }

            Object output = mapResult.get("output");

            if (output != null) {
                return output.toString();
            }

            return mapResult.toString();
        }

        if (result == null) {
            return "";
        }

        return result.toString();
    }

    private AiAgentEvalResult judgeResult(
        AiAgentEvalRun evalRun, AiAgentEvalScenario scenario, AiAgentEvalResult evalResult, String agentResponse,
        String transcriptJson, JudgeModel judgeModel, List<Long> aiAgentJudgeIds) {

        CompletionEvidence completionEvidence = CompletionEvidence.builder()
            .request(scenario.getName())
            .response(agentResponse)
            .status(CompletionStatus.SUCCESS)
            .startedAt(Instant.now())
            .elapsedTime(Duration.ZERO)
            .metadata("transcript", transcriptJson)
            .metadata("expectedOutput",
                scenario.getExpectedOutput() != null ? scenario.getExpectedOutput() : "")
            .build();

        List<Judge> judges = collectJudges(
            evalRun, scenario, judgeModel, aiAgentJudgeIds, () -> completionEvidence);

        if (judges.isEmpty()) {
            evalResult.setConclusion(AiAgentEvalResultConclusion.NOT_APPLICABLE);
            evalResult.setScore(null);
            evalResult.setStatus(AiAgentEvalResultStatus.COMPLETED);

            return agentEvalResultService.updateAgentEvalResult(evalResult);
        }

        Verdict verdict = AiAgentEvalJury.vote(judges);

        Map<String, Judgment> effectiveJudgments = AiAgentEvalJury.effectiveJudgments(verdict);

        for (Map.Entry<String, Judgment> entry : effectiveJudgments.entrySet()) {
            Judgment judgment = entry.getValue();

            AiAgentJudgeVerdict judgeVerdict = new AiAgentJudgeVerdict();

            judgeVerdict.setAgentEvalResultId(evalResult.getId());
            judgeVerdict.setJudgeName(entry.getKey());
            judgeVerdict.setStatus(AiAgentEvalJury.toStatus(judgment));
            judgeVerdict.setReasonCode(AiAgentEvalJury.toReasonCode(judgment));
            judgeVerdict.setScore(AiAgentEvalJury.toScore(judgment));
            judgeVerdict.setExplanation(judgment.reasoning());
            judgeVerdict.setJudgeType(resolveJudgeType(entry.getKey(), evalRun, scenario));
            judgeVerdict.setJudgeScope(resolveJudgeScope(entry.getKey(), evalRun, scenario));

            agentJudgeVerdictService.createAgentJudgeVerdict(judgeVerdict);
        }

        AiAgentEvalResultConclusion conclusion = AiAgentEvalJury.toConclusion(verdict);

        evalResult.setConclusion(conclusion);
        evalResult.setScore(AiAgentEvalJury.toScore(verdict, conclusion));
        evalResult.setStatus(AiAgentEvalResultStatus.COMPLETED);

        return agentEvalResultService.updateAgentEvalResult(evalResult);
    }

    private boolean isCancelled(long evalRunId) {
        AiAgentEvalRun evalRun = agentEvalRunService.getAgentEvalRun(evalRunId);

        return evalRun.getStatus() == AiAgentEvalRunStatus.FAILED;
    }

    private Map<String, Map<String, String>> loadToolSimulations(long scenarioId) {
        List<AiAgentScenarioToolSimulation> simulations =
            agentScenarioToolSimulationService.getAgentScenarioToolSimulations(scenarioId);

        return simulations.stream()
            .collect(
                Collectors.toMap(
                    AiAgentScenarioToolSimulation::getToolName,
                    simulation -> {
                        Map<String, String> config = new HashMap<>();

                        config.put(AiAgentSimulationConstants.RESPONSE_PROMPT, simulation.getResponsePrompt());

                        if (simulation.getSimulationModel() != null) {
                            config.put(AiAgentSimulationConstants.SIMULATION_MODEL, simulation.getSimulationModel());
                        }

                        return config;
                    },
                    (existing, replacement) -> replacement));
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    private AiAgentJudgeScope resolveJudgeScope(
        String judgeName, AiAgentEvalRun evalRun, AiAgentEvalScenario scenario) {

        List<AiAgentJudge> aiAgentJudges = agentJudgeService.getAgentJudges(
            evalRun.getWorkflowId(), evalRun.getWorkflowNodeName());

        for (AiAgentJudge agentJudge : aiAgentJudges) {
            if (agentJudge.getName()
                .equals(judgeName)) {
                return AiAgentJudgeScope.AGENT;
            }
        }

        return AiAgentJudgeScope.SCENARIO;
    }

    private AiAgentJudgeType resolveJudgeType(
        String judgeName, AiAgentEvalRun evalRun, AiAgentEvalScenario scenario) {

        List<AiAgentJudge> aiAgentJudges = agentJudgeService.getAgentJudges(
            evalRun.getWorkflowId(), evalRun.getWorkflowNodeName());

        for (AiAgentJudge agentJudge : aiAgentJudges) {
            if (agentJudge.getName()
                .equals(judgeName)) {
                return agentJudge.getType();
            }
        }

        List<AiAgentScenarioJudge> scenarioJudges = agentScenarioJudgeService.getAgentScenarioJudges(scenario.getId());

        for (AiAgentScenarioJudge scenarioJudge : scenarioJudges) {
            if (scenarioJudge.getName()
                .equals(judgeName)) {
                return scenarioJudge.getType();
            }
        }

        log.warn("Could not resolve judge type for judge '{}', defaulting to CONTAINS_TEXT", judgeName);

        return AiAgentJudgeType.CONTAINS_TEXT;
    }

    @Nullable
    private ChatClient.Builder resolveJudgeChatClientBuilder(
        AiAgentJudgeType judgeType, Map<String, Object> configuration, JudgeModel defaultJudgeModel) {

        if (judgeType != AiAgentJudgeType.LLM_RULE) {
            return null;
        }

        if (configuration.containsKey("connectionId")) {
            JudgeModel judgeModel = createJudgeModel(configuration);

            ChatClient.Builder chatClientBuilder = judgeModel.getChatClientBuilder();

            if (chatClientBuilder != null) {
                return chatClientBuilder;
            }
        }

        return defaultJudgeModel.getChatClientBuilder();
    }

    private void finalizeRun(
        long evalRunId, List<Double> resultScores, int totalInputTokens, int totalOutputTokens) {

        OptionalDouble averageScore = resultScores.stream()
            .mapToDouble(Double::doubleValue)
            .average();

        AiAgentEvalRun evalRun = agentEvalRunService.getAgentEvalRun(evalRunId);

        evalRun.setAverageScore(averageScore.isPresent() ? averageScore.getAsDouble() : null);
        evalRun.setCompletedDate(Instant.now());
        evalRun.setTotalInputTokens(totalInputTokens);
        evalRun.setTotalOutputTokens(totalOutputTokens);

        if (evalRun.getStatus() != AiAgentEvalRunStatus.FAILED) {
            evalRun.setStatus(AiAgentEvalRunStatus.COMPLETED);
        }

        agentEvalRunService.updateAgentEvalRun(evalRun);
    }

    private record JudgeModel(
        @Nullable ChatClient.Builder chatClientBuilder, @Nullable RuntimeException refusal) {

        private static final JudgeModel MISSING = new JudgeModel(null, null);

        @Nullable
        private ChatClient.Builder getChatClientBuilder() {
            if (refusal != null) {
                throw refusal;
            }

            return chatClientBuilder;
        }
    }

    private record ScenarioExecutionResult(String agentResponse, String transcriptJson, int inputTokens,
        int outputTokens) {
    }
}
