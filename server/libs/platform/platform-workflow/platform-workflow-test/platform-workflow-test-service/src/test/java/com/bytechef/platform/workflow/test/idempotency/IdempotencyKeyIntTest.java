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

package com.bytechef.platform.workflow.test.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.task.completion.TaskCompletionHandlerFactory;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.atlas.worker.task.handler.TaskHandler;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import com.bytechef.platform.workflow.task.dispatcher.test.workflow.TaskDispatcherJobTestExecutor;
import com.bytechef.platform.workflow.task.dispatcher.test.workflow.TaskDispatcherJobTestExecutor.TaskDispatcherJobExecution;
import com.bytechef.task.dispatcher.branch.BranchTaskDispatcher;
import com.bytechef.task.dispatcher.branch.completion.BranchTaskCompletionHandler;
import com.bytechef.task.dispatcher.condition.ConditionTaskDispatcher;
import com.bytechef.task.dispatcher.condition.completion.ConditionTaskCompletionHandler;
import com.bytechef.task.dispatcher.each.EachTaskDispatcher;
import com.bytechef.task.dispatcher.each.completion.EachTaskCompletionHandler;
import com.bytechef.task.dispatcher.fork.join.ForkJoinTaskDispatcher;
import com.bytechef.task.dispatcher.fork.join.completion.ForkJoinTaskCompletionHandler;
import com.bytechef.task.dispatcher.graph.GraphTaskDispatcher;
import com.bytechef.task.dispatcher.graph.completion.GraphTaskCompletionHandler;
import com.bytechef.task.dispatcher.loop.LoopBreakTaskDispatcher;
import com.bytechef.task.dispatcher.loop.LoopTaskDispatcher;
import com.bytechef.task.dispatcher.loop.completion.LoopTaskCompletionHandler;
import com.bytechef.task.dispatcher.map.MapTaskDispatcher;
import com.bytechef.task.dispatcher.map.completion.MapTaskCompletionHandler;
import com.bytechef.task.dispatcher.on.error.OnErrorTaskDispatcher;
import com.bytechef.task.dispatcher.on.error.completition.OnErrorTaskCompletionHandler;
import com.bytechef.task.dispatcher.parallel.ParallelTaskDispatcher;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.TestPropertySource;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
@TestPropertySource(properties = "spring.liquibase.enabled=false")
@Timeout(60)
class IdempotencyKeyIntTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.create();

    private final List<StepCall> stepCalls = new CopyOnWriteArrayList<>();
    private final Map<String, Integer> remainingFailures = new ConcurrentHashMap<>();
    private final AtomicInteger sourceCallCount = new AtomicInteger();
    private List<Object> sourceOutputs = List.of();

    @Autowired
    private TaskDispatcherJobTestExecutor taskDispatcherJobTestExecutor;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Test
    void testRetriesShareTheKey() {
        remainingFailures.put("second:2", 2);

        execute("idempotency_retry");

        assertThat(getStepNames()).containsExactly("first:1", "second:2", "second:2", "second:2");
        assertEachStepHasItsOwnKey("first:1", "second:2");
    }

    @Test
    void testRestartKeepsTheKey() {
        remainingFailures.put("second:2", 1);

        TaskDispatcherJobExecution jobExecution = executeAndRestart("idempotency_two_steps");

        assertThat(jobExecution.jobTaskExecutions()).hasSize(3);
        assertThat(getStepNames()).containsExactly("first:1", "second:2", "second:2");
        assertEachStepHasItsOwnKey("first:1", "second:2");
    }

    @Test
    void testTwoRunsHaveDifferentKeys() {
        execute("idempotency_two_steps");
        execute("idempotency_two_steps");

        assertThat(getStepNames()).containsExactly("first:1", "second:2", "first:1", "second:2");
        assertThat(stepCalls).extracting(StepCall::idempotencyKey)
            .doesNotContainNull()
            .doesNotHaveDuplicates();
    }

    @Test
    void testTwoRunsWithTheSameSeedHaveTheSameKeys() {
        executeWithSeed("idempotency_two_steps", "seed");
        executeWithSeed("idempotency_two_steps", "seed");

        assertThat(getStepNames()).containsExactly("first:1", "second:2", "first:1", "second:2");
        assertEachStepHasItsOwnKey("first:1", "second:2");
    }

    @Test
    void testLoopIterationsHaveTheirOwnKeys() {
        remainingFailures.put("second:2_b", 1);

        executeAndRestart("idempotency_loop");

        assertEachStepRanTwiceWithItsOwnKey(
            "first:0_a", "second:0_a", "first:1_a", "second:1_a", "first:2_b", "second:2_b");
    }

    @Test
    void testNestedLoopsHaveTheirOwnKeys() {
        remainingFailures.put("write:1_2", 1);

        executeAndRestart("idempotency_nested_loops");

        assertEachStepRanTwiceWithItsOwnKey(
            "write:0_0", "write:0_1", "write:0_2", "write:1_0", "write:1_1", "write:1_2");
    }

    @Test
    void testMapInALoopHasItsOwnKeys() {
        remainingFailures.put("last:1", 1);

        executeAndRestart("idempotency_map_in_loop");

        assertEachStepRanTwiceWithItsOwnKey(
            "first:0_0", "second:0_0", "first:0_1", "second:0_1", "last:0", "first:1_0", "second:1_0", "first:1_1",
            "second:1_1", "last:1");
    }

    @Test
    void testEachParallelAndForkJoinHaveTheirOwnKeys() {
        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_parallel");

        assertEachStepRanTwiceWithItsOwnKey(
            "eachStep:0", "eachStep:1", "eachStep:2", "parallelStep:0", "parallelStep:1", "forkJoinStep:0_0",
            "forkJoinStep:0_1", "forkJoinStep:1_0", "forkJoinStep:1_1", "last:0");
    }

    @Test
    void testGraphNodeThatRunsTwiceHasTwoKeys() {
        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_graph", Map.of("counter", 0));

        assertEachStepRanTwiceWithItsOwnKey("counter:1", "counter:2", "last:0");
    }

    @Test
    void testOnErrorBranchesHaveTheirOwnKeys() {
        remainingFailures.put("write:main_1", 1);

        execute("idempotency_on_error");

        assertEachStepHasItsOwnKey("write:main_0", "write:main_1", "write:error_0", "write:error_1");
    }

    @Test
    void testTheErrorBranchKeepsItsKeysAfterARestart() {
        remainingFailures.put("write:main_1", 2);
        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_on_error_in_loop");

        assertEachStepRanTwiceWithItsOwnKey(
            "write:main_0", "write:main_1", "write:error_0", "write:error_1", "last:0");
    }

    @Test
    void testAnotherBranchGetsItsOwnKeysAfterARestart() {
        sourceOutputs = List.of("a", "b");

        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_branches");

        assertEachStepHasItsOwnKey(
            "conditionStep:true_0", "conditionStep:true_1", "conditionStep:false_0", "conditionStep:false_1",
            "branchStep:a_0", "branchStep:a_1", "branchStep:default_0", "branchStep:default_1", "last:0");
    }

    @Test
    void testTheSameBranchKeepsItsKeysAfterARestart() {
        sourceOutputs = List.of("a", "a");

        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_branches");

        assertEachStepRanTwiceWithItsOwnKey(
            "conditionStep:true_0", "conditionStep:true_1", "branchStep:a_0", "branchStep:a_1", "last:0");
    }

    @Test
    void testAChangedItemGetsANewKeyAfterARestart() {
        sourceOutputs = List.of(List.of("a", "b", "c"), List.of("x", "y", "c"));

        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_changed_items");

        assertThat(getStepNames()).containsExactly(
            "first:0_a", "second:0_a", "first:1_b", "second:1_b", "first:2_c", "second:2_c", "last:0", "first:0_x",
            "second:0_x", "first:1_y", "second:1_y", "first:2_c", "second:2_c", "last:0");
        assertEachStepHasItsOwnKey(
            "first:0_a", "second:0_a", "first:1_b", "second:1_b", "first:0_x", "second:0_x", "first:1_y", "second:1_y",
            "first:2_c", "second:2_c", "last:0");
    }

    @Test
    void testAChangedEachItemGetsANewKeyAfterARestart() {
        sourceOutputs = List.of(List.of("a", "b", "c"), List.of("x", "y", "c"));

        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_changed_each_items");

        assertThat(getStepNames()).containsExactlyInAnyOrder(
            "write:0_a", "write:1_b", "write:2_c", "last:0", "write:0_x", "write:1_y", "write:2_c", "last:0");
        assertEachStepHasItsOwnKey(
            "write:0_a", "write:1_b", "write:0_x", "write:1_y", "write:2_c", "last:0");
    }

    @Test
    void testAChangedMapItemGetsANewKeyAfterARestart() {
        sourceOutputs = List.of(List.of("a", "b"), List.of("x", "b"));

        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_changed_map_items");

        assertThat(getStepNames()).containsExactlyInAnyOrder(
            "first:0_a", "second:0_a", "first:1_b", "second:1_b", "last:0", "first:0_x", "second:0_x", "first:1_b",
            "second:1_b", "last:0");
        assertEachStepHasItsOwnKey(
            "first:0_a", "second:0_a", "first:0_x", "second:0_x", "first:1_b", "second:1_b", "last:0");
    }

    @Test
    void testARetryInALoopKeepsTheKey() {
        remainingFailures.put("second:0", 1);

        execute("idempotency_loop_retry");

        assertThat(getStepNames()).containsExactly("first:0", "second:0", "second:0", "first:1", "second:1");
        assertEachStepHasItsOwnKey("first:0", "second:0", "first:1", "second:1");
    }

    @Test
    void testARestartAfterALoopWithARetryKeepsTheKeys() {
        remainingFailures.put("second:0", 1);
        remainingFailures.put("last:0", 1);

        executeAndRestart("idempotency_loop_retry_and_restart");

        assertThat(getStepNames()).containsExactly(
            "first:0", "second:0", "second:0", "third:0", "first:1", "second:1", "third:1", "last:0", "last:0");
        assertEachStepHasItsOwnKey(
            "first:0", "second:0", "third:0", "first:1", "second:1", "third:1", "last:0");
    }

    @Test
    void testARestartOfALoopWithARetryKeepsTheKeys() {
        remainingFailures.put("second:0", 1);
        remainingFailures.put("third:1", 1);

        executeAndRestart("idempotency_loop_retry_and_restart");

        assertThat(getStepNames()).containsExactly(
            "first:0", "second:0", "second:0", "third:0", "first:1", "second:1", "third:1", "first:0", "second:0",
            "third:0", "first:1", "second:1", "third:1", "last:0");
        assertEachStepHasItsOwnKey(
            "first:0", "second:0", "third:0", "first:1", "second:1", "third:1", "last:0");
    }

    @Test
    void testLoopForeverHasItsOwnKeys() {
        TaskDispatcherJobExecution jobExecution = execute("idempotency_loop_forever");

        assertThat(jobExecution.getExecutionErrors()).isEmpty();
        assertThat(getStepNames()).containsExactly("write:0", "write:1", "write:2");
        assertEachStepHasItsOwnKey("write:0", "write:1", "write:2");
    }

    @Test
    void testARestartedCallGivesTheCalledWorkflowTheSameSeed() {
        List<@Nullable String> idempotencySeeds = new CopyOnWriteArrayList<>();

        TaskDispatcherJobExecution jobExecution = taskDispatcherJobTestExecutor.executeAndRestart(
            toWorkflowId("idempotency_subflow"), Map.of(), this::getTaskCompletionHandlerFactories,
            (eventPublisher, contextService, counterService, taskExecutionService) -> List.of(
                taskDispatcher -> createSubflowTaskDispatcher(
                    eventPublisher, taskExecutionService, idempotencySeeds)),
            Map::of);

        Job job = jobExecution.job();

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
        assertThat(idempotencySeeds).hasSize(2)
            .doesNotContainNull();
        assertThat(new HashSet<>(idempotencySeeds)).hasSize(1);
    }

    @Test
    void testARunWithoutASeedStillRuns() {
        remainingFailures.put("second:2", 2);

        executeWithSeed("idempotency_retry", null);

        assertThat(getStepNames()).containsExactly("first:1", "second:2", "second:2", "second:2");
        assertEachStepHasItsOwnKey("first:1", "second:2");
    }

    @Test
    void testALoopInARunWithoutASeedStillRuns() {
        remainingFailures.put("second:0", 1);

        executeWithSeed("idempotency_loop_retry", null);

        assertThat(getStepNames()).containsExactly("first:0", "second:0", "second:0", "first:1", "second:1");
        assertEachStepHasItsOwnKey("first:0", "second:0", "first:1", "second:1");
    }

    private void assertEachStepRanTwiceWithItsOwnKey(String... stepNames) {
        List<String> expectedStepNames = new ArrayList<>(List.of(stepNames));

        expectedStepNames.addAll(List.of(stepNames));

        assertThat(getStepNames()).containsExactlyInAnyOrderElementsOf(expectedStepNames);
        assertEachStepHasItsOwnKey(stepNames);
    }

    private void assertEachStepHasItsOwnKey(String... stepNames) {
        Map<String, Set<@Nullable String>> idempotencyKeys = new ConcurrentHashMap<>();

        for (StepCall stepCall : stepCalls) {
            Set<@Nullable String> stepIdempotencyKeys = idempotencyKeys.computeIfAbsent(
                stepCall.stepName(), stepName -> new HashSet<>());

            stepIdempotencyKeys.add(stepCall.idempotencyKey());
        }

        assertThat(idempotencyKeys).containsOnlyKeys(stepNames);
        assertThat(idempotencyKeys.values()).allSatisfy(stepIdempotencyKeys -> assertThat(stepIdempotencyKeys)
            .hasSize(1)
            .doesNotContainNull());
        assertThat(idempotencyKeys.values()).doesNotHaveDuplicates();
    }

    private static Job createJob(JobParametersDTO jobParametersDTO, @Nullable String idempotencySeed) {
        Job job = new Job();

        job.setIdempotencySeed(idempotencySeed);
        job.setInputs(jobParametersDTO.getInputs());
        job.setMetadata(jobParametersDTO.getMetadata());
        job.setStatus(Job.Status.CREATED);
        job.setWorkflowId(jobParametersDTO.getWorkflowId());

        return job;
    }

    private static SubflowTaskDispatcher createSubflowTaskDispatcher(
        ApplicationEventPublisher eventPublisher, TaskExecutionService taskExecutionService,
        List<@Nullable String> idempotencySeeds) {

        JobService jobService = mock(JobService.class);

        when(jobService.getJob(anyLong())).thenAnswer(invocation -> new Job((Long) invocation.getArgument(0)));

        SubflowResolver subflowResolver =
            (workflowUuid, triggerName, editorEnvironment) -> new SubflowResolver.Subflow("childWorkflow", "input");

        return new SubflowTaskDispatcher(
            new FailingOnceChildJobPrincipalFactory(eventPublisher, idempotencySeeds, taskExecutionService),
            jobService, subflowResolver);
    }

    private TaskDispatcherJobExecution execute(String workflowName) {
        return taskDispatcherJobTestExecutor.execute(
            toWorkflowId(workflowName), Map.of(), this::getTaskCompletionHandlerFactories,
            this::getTaskDispatcherResolverFactories, this::getTaskHandlerMap);
    }

    private void executeWithSeed(String workflowName, @Nullable String idempotencySeed) {
        TaskDispatcherJobExecution jobExecution = taskDispatcherJobTestExecutor.execute(
            toWorkflowId(workflowName), Map.of(), jobParametersDTO -> createJob(jobParametersDTO, idempotencySeed),
            this::getTaskCompletionHandlerFactories, this::getTaskDispatcherResolverFactories,
            this::getTaskHandlerMap);

        Job job = jobExecution.job();

        assertThat(job.getIdempotencySeed()).isEqualTo(idempotencySeed);
        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);
    }

    private TaskDispatcherJobExecution executeAndRestart(String workflowName) {
        return executeAndRestart(workflowName, Map.of());
    }

    private TaskDispatcherJobExecution executeAndRestart(String workflowName, Map<String, Object> inputs) {
        TaskDispatcherJobExecution jobExecution = taskDispatcherJobTestExecutor.executeAndRestart(
            toWorkflowId(workflowName), inputs, this::getTaskCompletionHandlerFactories,
            this::getTaskDispatcherResolverFactories, this::getTaskHandlerMap);

        Job job = jobExecution.job();

        assertThat(job.getStatus()).isEqualTo(Job.Status.COMPLETED);

        return jobExecution;
    }

    private List<String> getStepNames() {
        return stepCalls.stream()
            .map(StepCall::stepName)
            .toList();
    }

    private Map<String, TaskHandler<?>> getTaskHandlerMap() {
        return Map.of(
            "test/v1/source", taskExecution -> sourceOutputs.get(sourceCallCount.getAndIncrement()),
            "test/v1/step", this::handleStep);
    }

    private Object handleStep(TaskExecution taskExecution) {
        Map<String, ?> parameters = taskExecution.getParameters();

        Object value = parameters.get("value");

        String stepName = taskExecution.getName() + ":" + value;

        stepCalls.add(new StepCall(stepName, taskExecution.getIdempotencyKey()));

        int failureCount = remainingFailures.getOrDefault(stepName, 0);

        if (failureCount > 0) {
            remainingFailures.put(stepName, failureCount - 1);

            throw new IllegalStateException("Step " + stepName + " fails");
        }

        return value;
    }

    private static String toWorkflowId(String workflowName) {
        return EncodingUtils.base64EncodeToString(workflowName);
    }

    @SuppressWarnings("PMD")
    private List<TaskCompletionHandlerFactory> getTaskCompletionHandlerFactories(
        ApplicationEventPublisher eventPublisher, ContextService contextService, CounterService counterService,
        TaskExecutionService taskExecutionService) {

        return List.of(
            (taskCompletionHandler, taskDispatcher) -> new BranchTaskCompletionHandler(
                contextService, EVALUATOR, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new ConditionTaskCompletionHandler(
                contextService, EVALUATOR, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new EachTaskCompletionHandler(
                counterService, taskCompletionHandler, taskExecutionService),
            (taskCompletionHandler, taskDispatcher) -> new ForkJoinTaskCompletionHandler(
                contextService, counterService, EVALUATOR, taskExecutionService, taskCompletionHandler,
                taskDispatcher, taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new GraphTaskCompletionHandler(
                contextService, counterService, EVALUATOR, eventPublisher, taskCompletionHandler, taskDispatcher,
                taskExecutionService, taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new LoopTaskCompletionHandler(
                contextService, EVALUATOR, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new MapTaskCompletionHandler(
                contextService, counterService, EVALUATOR, taskDispatcher, taskCompletionHandler,
                taskExecutionService, taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new OnErrorTaskCompletionHandler(
                contextService, EVALUATOR, taskCompletionHandler, taskDispatcher, taskExecutionService,
                taskFileStorage),
            (taskCompletionHandler, taskDispatcher) -> new ParallelTaskCompletionHandler(
                counterService, taskCompletionHandler, taskExecutionService));
    }

    @SuppressWarnings("PMD")
    private List<TaskDispatcherResolverFactory> getTaskDispatcherResolverFactories(
        ApplicationEventPublisher eventPublisher, ContextService contextService, CounterService counterService,
        TaskExecutionService taskExecutionService) {

        return List.of(
            taskDispatcher -> new BranchTaskDispatcher(
                contextService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            taskDispatcher -> new ConditionTaskDispatcher(
                contextService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            taskDispatcher -> new EachTaskDispatcher(
                contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            taskDispatcher -> new ForkJoinTaskDispatcher(
                contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            taskDispatcher -> new GraphTaskDispatcher(
                contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            taskDispatcher -> new LoopBreakTaskDispatcher(eventPublisher, taskExecutionService),
            taskDispatcher -> new LoopTaskDispatcher(
                contextService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            taskDispatcher -> new MapTaskDispatcher(
                contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage),
            taskDispatcher -> new OnErrorTaskDispatcher(
                contextService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService, taskFileStorage),
            taskDispatcher -> new ParallelTaskDispatcher(
                contextService, counterService, eventPublisher, taskDispatcher, taskExecutionService,
                taskFileStorage));
    }

    private record StepCall(String stepName, @Nullable String idempotencyKey) {
    }

    private record FailingOnceChildJobPrincipalFactory(
        ApplicationEventPublisher eventPublisher, List<@Nullable String> idempotencySeeds,
        TaskExecutionService taskExecutionService) implements ChildJobPrincipalFactory {

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            idempotencySeeds.add(jobParametersDTO.getIdempotencySeed());

            if (idempotencySeeds.size() == 1) {
                throw new IllegalStateException("The first call fails");
            }

            TaskExecution taskExecution = taskExecutionService.getTaskExecution(
                jobParametersDTO.getParentTaskExecutionId());

            eventPublisher.publishEvent(new TaskExecutionCompleteEvent(taskExecution));

            return 1;
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            throw new UnsupportedOperationException();
        }
    }
}
