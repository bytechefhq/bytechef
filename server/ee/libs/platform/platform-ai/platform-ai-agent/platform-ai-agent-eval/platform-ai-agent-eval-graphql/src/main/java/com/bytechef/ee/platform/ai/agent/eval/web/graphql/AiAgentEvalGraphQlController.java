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

package com.bytechef.ee.platform.ai.agent.eval.web.graphql;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeType;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentScenarioType;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalScenario;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalTest;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioJudge;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentScenarioToolSimulation;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalScenarioInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalTranscriptDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentJudgeInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentToolSimulationInputDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalOwnershipService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalResultService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentEvalScenarioService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentJudgeVerdictService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioJudgeService;
import com.bytechef.ee.platform.ai.agent.eval.service.AiAgentScenarioToolSimulationService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * @author Ivica Cardic
 */
@Controller
@SuppressFBWarnings("EI")
class AiAgentEvalGraphQlController {

    private final AiAgentEvalFacade aiAgentEvalFacade;
    private final AiAgentEvalOwnershipService aiAgentEvalOwnershipService;
    private final AiAgentEvalResultService aiAgentEvalResultService;
    private final AiAgentEvalScenarioService aiAgentEvalScenarioService;
    private final AiAgentJudgeVerdictService aiAgentJudgeVerdictService;
    private final AiAgentScenarioJudgeService aiAgentScenarioJudgeService;
    private final AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService;

    AiAgentEvalGraphQlController(
        AiAgentEvalFacade aiAgentEvalFacade, AiAgentEvalOwnershipService aiAgentEvalOwnershipService,
        AiAgentEvalResultService aiAgentEvalResultService, AiAgentEvalScenarioService aiAgentEvalScenarioService,
        AiAgentJudgeVerdictService aiAgentJudgeVerdictService,
        AiAgentScenarioJudgeService aiAgentScenarioJudgeService,
        AiAgentScenarioToolSimulationService aiAgentScenarioToolSimulationService) {

        this.aiAgentEvalFacade = aiAgentEvalFacade;
        this.aiAgentEvalOwnershipService = aiAgentEvalOwnershipService;
        this.aiAgentEvalResultService = aiAgentEvalResultService;
        this.aiAgentEvalScenarioService = aiAgentEvalScenarioService;
        this.aiAgentJudgeVerdictService = aiAgentJudgeVerdictService;
        this.aiAgentScenarioJudgeService = aiAgentScenarioJudgeService;
        this.aiAgentScenarioToolSimulationService = aiAgentScenarioToolSimulationService;
    }

    @QueryMapping
    List<AiAgentJudge> aiAgentJudges(@Argument String workflowId, @Argument String workflowNodeName) {
        return aiAgentEvalFacade.getAgentJudges(workflowId, workflowNodeName);
    }

    @QueryMapping
    List<AiAgentEvalTest> aiAgentEvalTests(@Argument String workflowId, @Argument String workflowNodeName) {
        return aiAgentEvalFacade.getTests(workflowId, workflowNodeName);
    }

    @QueryMapping
    @Nullable
    AiAgentEvalTest aiAgentEvalTest(@Argument long id) {
        Optional<String> workflowId = aiAgentEvalOwnershipService.fetchTestWorkflowId(id);

        if (workflowId.isEmpty()) {
            return null;
        }

        return aiAgentEvalFacade.getTest(workflowId.get(), id);
    }

    @QueryMapping
    List<AiAgentEvalRun> aiAgentEvalRuns(
        @Argument long agentEvalTestId, @Argument @Nullable Integer limit, @Argument @Nullable Integer offset) {

        List<AiAgentEvalRun> runs = aiAgentEvalFacade.getRuns(
            aiAgentEvalOwnershipService.getTestWorkflowId(agentEvalTestId), agentEvalTestId);

        int startIndex = Objects.requireNonNullElse(offset, 0);

        if (startIndex > 0) {
            runs = runs.subList(Math.min(startIndex, runs.size()), runs.size());
        }

        if (limit != null && limit > 0) {
            runs = runs.subList(0, Math.min(limit, runs.size()));
        }

        return runs;
    }

    @QueryMapping
    @Nullable
    AiAgentEvalRun aiAgentEvalRun(@Argument long id) {
        Optional<String> workflowId = aiAgentEvalOwnershipService.fetchRunWorkflowId(id);

        if (workflowId.isEmpty()) {
            return null;
        }

        return aiAgentEvalFacade.getEvalRun(workflowId.get(), id);
    }

    @QueryMapping
    @Nullable
    AiAgentEvalResult aiAgentEvalResult(@Argument long id) {
        Optional<String> workflowId = aiAgentEvalOwnershipService.fetchResultWorkflowId(id);

        if (workflowId.isEmpty()) {
            return null;
        }

        return aiAgentEvalFacade.getResult(workflowId.get(), id);
    }

    @QueryMapping
    @Nullable
    String aiAgentEvalResultTranscript(@Argument long id) {
        Optional<String> workflowId = aiAgentEvalOwnershipService.fetchResultWorkflowId(id);

        if (workflowId.isEmpty()) {
            return null;
        }

        AiAgentEvalTranscriptDTO transcript = aiAgentEvalFacade.getTranscript(workflowId.get(), id);

        return transcript.transcript();
    }

    @MutationMapping
    AiAgentJudge createAiAgentJudge(
        @Argument String workflowId, @Argument String workflowNodeName, @Argument String name,
        @Argument AiAgentJudgeType type, @Argument Map<String, Object> configuration) {

        return aiAgentEvalFacade.createAgentJudge(
            workflowId, workflowNodeName, new AiAgentJudgeInputDTO(name, type, configuration), true);
    }

    @MutationMapping
    AiAgentJudge updateAiAgentJudge(
        @Argument long id, @Argument @Nullable String name, @Argument @Nullable Map<String, Object> configuration) {

        return aiAgentEvalFacade.updateAgentJudge(
            aiAgentEvalOwnershipService.getAgentJudgeWorkflowId(id), id,
            new AiAgentJudgeInputDTO(name, null, configuration), true);
    }

    @MutationMapping
    boolean deleteAiAgentJudge(@Argument long id) {
        aiAgentEvalFacade.deleteAgentJudge(aiAgentEvalOwnershipService.getAgentJudgeWorkflowId(id), id);

        return true;
    }

    @MutationMapping
    AiAgentEvalTest createAiAgentEvalTest(
        @Argument String workflowId, @Argument String workflowNodeName, @Argument String name,
        @Argument @Nullable String description) {

        return aiAgentEvalFacade.createTest(workflowId, workflowNodeName, name, description);
    }

    @MutationMapping
    AiAgentEvalTest updateAiAgentEvalTest(
        @Argument long id, @Argument @Nullable String name, @Argument @Nullable String description) {

        return aiAgentEvalFacade.updateTest(aiAgentEvalOwnershipService.getTestWorkflowId(id), id, name, description);
    }

    @MutationMapping
    boolean deleteAiAgentEvalTest(@Argument long id) {
        aiAgentEvalFacade.deleteTest(aiAgentEvalOwnershipService.getTestWorkflowId(id), id);

        return true;
    }

    @MutationMapping
    AiAgentEvalScenario createAiAgentEvalScenario(
        @Argument long agentEvalTestId, @Argument String name, @Argument AiAgentScenarioType type,
        @Argument @Nullable String userMessage, @Argument @Nullable String expectedOutput,
        @Argument @Nullable String personaPrompt, @Argument @Nullable Integer maxTurns,
        @Argument @Nullable Integer numberOfRuns) {

        AiAgentEvalScenarioInputDTO scenarioInput = new AiAgentEvalScenarioInputDTO(
            name, type, userMessage, expectedOutput, personaPrompt, maxTurns, numberOfRuns, null, null);

        List<AiAgentEvalScenarioDTO> scenarios = aiAgentEvalFacade.createScenarios(
            aiAgentEvalOwnershipService.getTestWorkflowId(agentEvalTestId), agentEvalTestId, List.of(scenarioInput));

        AiAgentEvalScenarioDTO scenario = scenarios.getFirst();

        return scenario.scenario();
    }

    @MutationMapping
    AiAgentEvalScenario updateAiAgentEvalScenario(
        @Argument long id, @Argument @Nullable String name, @Argument @Nullable String userMessage,
        @Argument @Nullable String expectedOutput, @Argument @Nullable String personaPrompt,
        @Argument @Nullable Integer maxTurns, @Argument @Nullable Integer numberOfRuns) {

        AiAgentEvalScenarioInputDTO scenarioInput = new AiAgentEvalScenarioInputDTO(
            name, null, userMessage, expectedOutput, personaPrompt, maxTurns, numberOfRuns, null, null);

        return aiAgentEvalFacade.updateScenario(
            aiAgentEvalOwnershipService.getScenarioWorkflowId(id), id, scenarioInput);
    }

    @MutationMapping
    boolean deleteAiAgentEvalScenario(@Argument long id) {
        aiAgentEvalFacade.deleteScenario(aiAgentEvalOwnershipService.getScenarioWorkflowId(id), id);

        return true;
    }

    @MutationMapping
    AiAgentScenarioJudge createAiAgentScenarioJudge(
        @Argument long agentEvalScenarioId, @Argument String name, @Argument AiAgentJudgeType type,
        @Argument Map<String, Object> configuration) {

        return aiAgentEvalFacade.createScenarioJudge(
            aiAgentEvalOwnershipService.getScenarioWorkflowId(agentEvalScenarioId), agentEvalScenarioId,
            new AiAgentJudgeInputDTO(name, type, configuration), true);
    }

    @MutationMapping
    AiAgentScenarioJudge updateAiAgentScenarioJudge(
        @Argument long id, @Argument @Nullable String name, @Argument @Nullable Map<String, Object> configuration) {

        return aiAgentEvalFacade.updateScenarioJudge(
            aiAgentEvalOwnershipService.getScenarioJudgeWorkflowId(id), id,
            new AiAgentJudgeInputDTO(name, null, configuration), true);
    }

    @MutationMapping
    boolean deleteAiAgentScenarioJudge(@Argument long id) {
        aiAgentEvalFacade.deleteScenarioJudge(aiAgentEvalOwnershipService.getScenarioJudgeWorkflowId(id), id);

        return true;
    }

    @MutationMapping
    AiAgentScenarioToolSimulation createAiAgentScenarioToolSimulation(
        @Argument long agentEvalScenarioId, @Argument String toolName, @Argument String responsePrompt,
        @Argument @Nullable String simulationModel) {

        return aiAgentEvalFacade.saveToolSimulation(
            aiAgentEvalOwnershipService.getScenarioWorkflowId(agentEvalScenarioId), agentEvalScenarioId,
            new AiAgentToolSimulationInputDTO(toolName, responsePrompt, simulationModel));
    }

    @MutationMapping
    AiAgentScenarioToolSimulation updateAiAgentScenarioToolSimulation(
        @Argument long id, @Argument @Nullable String toolName, @Argument @Nullable String responsePrompt,
        @Argument @Nullable String simulationModel) {

        return aiAgentEvalFacade.updateToolSimulation(
            aiAgentEvalOwnershipService.getToolSimulationWorkflowId(id), id,
            new AiAgentToolSimulationInputDTO(toolName, responsePrompt, simulationModel));
    }

    @MutationMapping
    boolean deleteAiAgentScenarioToolSimulation(@Argument long id) {
        aiAgentEvalFacade.deleteToolSimulation(aiAgentEvalOwnershipService.getToolSimulationWorkflowId(id), id);

        return true;
    }

    @MutationMapping
    AiAgentEvalRun startAiAgentEvalRun(
        @Argument long agentEvalTestId, @Argument String name, @Argument long environmentId,
        @Argument @Nullable List<Long> scenarioIds, @Argument @Nullable List<Long> aiAgentJudgeIds) {

        return aiAgentEvalFacade.startRun(
            aiAgentEvalOwnershipService.getTestWorkflowId(agentEvalTestId), agentEvalTestId, name, environmentId,
            Objects.requireNonNullElse(scenarioIds, List.of()), Objects.requireNonNullElse(aiAgentJudgeIds, List.of()));
    }

    @MutationMapping
    AiAgentEvalRun cancelAiAgentEvalRun(@Argument long id) {
        return aiAgentEvalFacade.cancelRun(aiAgentEvalOwnershipService.getRunWorkflowId(id), id);
    }

    @SchemaMapping(typeName = "AiAgentEvalTest", field = "scenarios")
    List<AiAgentEvalScenario> agentEvalTestScenarios(AiAgentEvalTest aiAgentEvalTest) {
        return aiAgentEvalScenarioService.getAgentEvalScenarios(aiAgentEvalTest.getId());
    }

    @SchemaMapping(typeName = "AiAgentEvalScenario", field = "judges")
    List<AiAgentScenarioJudge> agentEvalScenarioJudges(AiAgentEvalScenario aiAgentEvalScenario) {
        return aiAgentScenarioJudgeService.getAgentScenarioJudges(aiAgentEvalScenario.getId());
    }

    @SchemaMapping(typeName = "AiAgentEvalScenario", field = "toolSimulations")
    List<AiAgentScenarioToolSimulation> scenarioToolSimulations(AiAgentEvalScenario scenario) {
        return aiAgentScenarioToolSimulationService.getAgentScenarioToolSimulations(scenario.getId());
    }

    @SchemaMapping(typeName = "AiAgentEvalRun", field = "results")
    List<AiAgentEvalResult> agentEvalRunResults(AiAgentEvalRun aiAgentEvalRun) {
        return aiAgentEvalResultService.getAgentEvalResults(aiAgentEvalRun.getId());
    }

    @SchemaMapping(typeName = "AiAgentEvalResult", field = "verdicts")
    List<AiAgentJudgeVerdict> agentEvalResultVerdicts(AiAgentEvalResult aiAgentEvalResult) {
        return aiAgentJudgeVerdictService.getAgentJudgeVerdicts(aiAgentEvalResult.getId());
    }

    @SchemaMapping(typeName = "AiAgentEvalResult", field = "scenario")
    AiAgentEvalScenario agentEvalResultScenario(AiAgentEvalResult aiAgentEvalResult) {
        return aiAgentEvalScenarioService.getAgentEvalScenario(aiAgentEvalResult.getAgentEvalScenarioId());
    }
}
