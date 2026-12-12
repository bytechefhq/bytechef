/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.agent.eval.tool;

import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultConclusion;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentEvalResultStatus;
import com.bytechef.ee.platform.ai.agent.eval.constant.AiAgentJudgeVerdictStatus;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalResult;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentEvalRun;
import com.bytechef.ee.platform.ai.agent.eval.domain.AiAgentJudgeVerdict;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalResultDTO;
import com.bytechef.ee.platform.ai.agent.eval.dto.AiAgentEvalRunDTO;
import com.bytechef.ee.platform.ai.agent.eval.facade.AiAgentEvalFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.model.ToolContext;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CompareAiAgentEvalRunsToolCallback
    extends AbstractAiAgentEvalToolCallback<CompareAiAgentEvalRunsToolCallback.Input> {

    static final String TOOL_NAME = "compareAiAgentEvalRuns";

    private static final String DESCRIPTION = """
        Compare two runs of the same evaluation test scenario by scenario, for example the run before and after a
        prompt change. For each scenario it returns the pass rate and average score in both runs, the number of
        attempts that failed with an execution error, the judges that failed, and a change of IMPROVED, REGRESSED,
        UNCHANGED, NOT_COMPARABLE, ONLY_IN_BASE or ONLY_IN_CANDIDATE. Failed attempts count as not passed.
        Read-only.""";

    private static final String INPUT_SCHEMA = """
        {
            "type": "object",
            "properties": {
                "baseRunId": {"type": "integer", "description": "The earlier run, the baseline"},
                "candidateRunId": {"type": "integer", "description": "The later run to compare against the baseline"}
            },
            "required": ["baseRunId", "candidateRunId"]
        }""";

    private final AiAgentEvalFacade aiAgentEvalFacade;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public CompareAiAgentEvalRunsToolCallback(AiAgentEvalFacade aiAgentEvalFacade) {
        super(TOOL_NAME, DESCRIPTION, INPUT_SCHEMA, Input.class);

        this.aiAgentEvalFacade = aiAgentEvalFacade;
    }

    @Override
    protected Object execute(Input input, @Nullable ToolContext toolContext) {
        AiAgentEvalRunDTO baseRun = aiAgentEvalFacade.getRun(requireId(input.baseRunId(), "baseRunId"));
        AiAgentEvalRunDTO candidateRun = aiAgentEvalFacade.getRun(requireId(input.candidateRunId(), "candidateRunId"));

        AiAgentEvalRun baseEvalRun = baseRun.run();
        AiAgentEvalRun candidateEvalRun = candidateRun.run();

        if (!Objects.equals(baseEvalRun.getAgentEvalTestId(), candidateEvalRun.getAgentEvalTestId())) {
            throw new IllegalArgumentException("Only runs of the same evaluation test can be compared");
        }

        Map<Long, ScenarioSummary> baseSummaries = summarize(baseRun.results());
        Map<Long, ScenarioSummary> candidateSummaries = summarize(candidateRun.results());

        Set<Long> scenarioIds = new TreeSet<>(baseSummaries.keySet());

        scenarioIds.addAll(candidateSummaries.keySet());

        List<ScenarioComparison> scenarios = new ArrayList<>();

        for (Long scenarioId : scenarioIds) {
            ScenarioSummary baseSummary = baseSummaries.get(scenarioId);
            ScenarioSummary candidateSummary = candidateSummaries.get(scenarioId);

            scenarios.add(
                new ScenarioComparison(
                    scenarioId, candidateSummary == null ? baseSummary.scenarioName() : candidateSummary.scenarioName(),
                    toChange(baseSummary, candidateSummary), baseSummary, candidateSummary));
        }

        return new Output(
            AiAgentEvalToolOutputs.toRunOutput(baseEvalRun), AiAgentEvalToolOutputs.toRunOutput(candidateEvalRun),
            scenarios);
    }

    @Override
    protected boolean isWrite() {
        return false;
    }

    private static Map<Long, ScenarioSummary> summarize(List<AiAgentEvalResultDTO> results) {
        Map<Long, List<AiAgentEvalResultDTO>> resultsByScenario = new LinkedHashMap<>();

        for (AiAgentEvalResultDTO resultDTO : results) {
            AiAgentEvalResult aiAgentEvalResult = resultDTO.result();

            List<AiAgentEvalResultDTO> scenarioResults = resultsByScenario.computeIfAbsent(
                aiAgentEvalResult.getAgentEvalScenarioId(), key -> new ArrayList<>());

            scenarioResults.add(resultDTO);
        }

        Map<Long, ScenarioSummary> summaries = new LinkedHashMap<>();

        for (Map.Entry<Long, List<AiAgentEvalResultDTO>> entry : resultsByScenario.entrySet()) {
            summaries.put(entry.getKey(), toScenarioSummary(entry.getValue()));
        }

        return summaries;
    }

    private static ScenarioSummary toScenarioSummary(List<AiAgentEvalResultDTO> scenarioResults) {
        int erroredRuns = 0;
        int judgedRuns = 0;
        int passedRuns = 0;
        int scoredRuns = 0;
        double scoreSum = 0;
        String scenarioName = null;
        Set<String> failedJudges = new TreeSet<>();

        for (AiAgentEvalResultDTO resultDTO : scenarioResults) {
            AiAgentEvalResult aiAgentEvalResult = resultDTO.result();

            scenarioName = resultDTO.scenarioName();

            AiAgentEvalResultStatus status = aiAgentEvalResult.getStatus();

            if (status == AiAgentEvalResultStatus.FAILED) {
                erroredRuns++;

                continue;
            }

            if (status != AiAgentEvalResultStatus.COMPLETED) {
                continue;
            }

            AiAgentEvalResultConclusion conclusion = aiAgentEvalResult.getConclusion();

            if (conclusion == AiAgentEvalResultConclusion.PASS || conclusion == AiAgentEvalResultConclusion.FAIL) {
                judgedRuns++;
            }

            if (conclusion == AiAgentEvalResultConclusion.PASS) {
                passedRuns++;
            }

            Double score = aiAgentEvalResult.getScore();

            if (score != null) {
                scoredRuns++;
                scoreSum += score;
            }

            for (AiAgentJudgeVerdict aiAgentJudgeVerdict : resultDTO.verdicts()) {
                AiAgentJudgeVerdictStatus verdictStatus = aiAgentJudgeVerdict.getStatus();

                if (verdictStatus == AiAgentJudgeVerdictStatus.FAIL
                    || verdictStatus == AiAgentJudgeVerdictStatus.ERROR) {

                    failedJudges.add(aiAgentJudgeVerdict.getJudgeName());
                }
            }
        }

        int attemptedRuns = judgedRuns + erroredRuns;

        return new ScenarioSummary(
            scenarioName, scenarioResults.size(), judgedRuns, passedRuns, erroredRuns,
            attemptedRuns == 0 ? null : (double) passedRuns / attemptedRuns,
            scoredRuns == 0 ? null : scoreSum / scoredRuns, List.copyOf(failedJudges));
    }

    private static String toChange(
        @Nullable ScenarioSummary baseSummary, @Nullable ScenarioSummary candidateSummary) {

        if (baseSummary == null) {
            return "ONLY_IN_CANDIDATE";
        }

        if (candidateSummary == null) {
            return "ONLY_IN_BASE";
        }

        Double basePassRate = baseSummary.passRate();
        Double candidatePassRate = candidateSummary.passRate();

        if (basePassRate == null || candidatePassRate == null) {
            return "NOT_COMPARABLE";
        }

        int comparison = Double.compare(candidatePassRate, basePassRate);

        if (comparison > 0) {
            return "IMPROVED";
        }

        if (comparison < 0) {
            return "REGRESSED";
        }

        return "UNCHANGED";
    }

    @SuppressFBWarnings("EI")
    public record Output(
        AiAgentEvalToolOutputs.RunOutput baseRun, AiAgentEvalToolOutputs.RunOutput candidateRun,
        List<ScenarioComparison> scenarios) {
    }

    public record ScenarioComparison(
        Long scenarioId, @Nullable String scenarioName, String change, @Nullable ScenarioSummary base,
        @Nullable ScenarioSummary candidate) {
    }

    @SuppressFBWarnings("EI")
    public record ScenarioSummary(
        @Nullable String scenarioName, int scenarioRuns, int judgedRuns, int passedRuns, int erroredRuns,
        @Nullable Double passRate, @Nullable Double averageScore, List<String> failedJudges) {
    }

    public record Input(@Nullable Long baseRunId, @Nullable Long candidateRunId) {
    }
}
