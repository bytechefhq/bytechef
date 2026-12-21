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

package com.bytechef.platform.workflow.test.facade;

import com.bytechef.platform.job.sync.SseStreamBridge;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * An interface for managing and testing workflow executions. Provides functionality to monitor workflow execution
 * events, execute workflows in test environments, and manage lifecycle actions such as starting and stopping workflows.
 *
 * @author Ivica Cardic
 */
public interface TestWorkflowExecutor {

    /**
     * Executes a workflow asynchronously.
     *
     * @param workflowId           The unique identifier of the workflow to execute.
     * @param inputs               A map of input parameters required for the workflow execution.
     * @param triggerName          The name of the workflow trigger the test run starts from; the first trigger when
     *                             null.
     * @param environmentId        The ID of the environment in which the workflow runs.
     * @param afterStartCallback   A function that is invoked after the workflow starts, providing an SseStreamBridge.
     * @param afterFutureCallback  A bi-consumer called with the workflow ID and a CompletableFuture representing the
     *                             execution.
     * @param whenCompleteCallback A consumer that is called when the workflow execution is complete with the workflow
     *                             ID.
     */
    default void executeAsync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId,
        Consumer<String> afterStartCallback, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback) {

        executeAsync(
            workflowId, inputs, triggerName, environmentId, afterStartCallback, sseStreamBridgeFactory,
            afterFutureCallback, whenCompleteCallback, false);
    }

    /**
     * Executes a workflow asynchronously like
     * {@link #executeAsync(String, Map, String, long, Consumer, Function, BiConsumer, Consumer)}. A pausable run stops
     * at a step whose suspend asks for an interaction, such as an approval or a question: the job is kept in memory,
     * the stream sends the interaction and then a {@code suspended} event, and {@link #resumeAsync} continues it. It
     * runs past any other suspend, like a run that is not pausable.
     *
     * @param pausable {@code true} to let a step that asks for an interaction pause the run until it is resumed.
     */
    void executeAsync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId,
        Consumer<String> afterStartCallback, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback, boolean pausable);

    /**
     * Resumes a paused pausable test run with the given data, and streams the rest of the run like
     * {@link #executeAsync}. Only the user who started the run, in the same tenant, can resume it, and only once per
     * pause.
     *
     * @param jobId                  The ID of the paused job.
     * @param resumeData             The data the paused step resumes with.
     * @param sseStreamBridgeFactory A function that creates the stream bridge of the resumed run from its key.
     * @param afterFutureCallback    A bi-consumer called with the key and a CompletableFuture representing the rest of
     *                               the execution.
     * @param whenCompleteCallback   A consumer that is called with the key when the resumed run ends or pauses again.
     * @return {@link TestRunResumeOutcome#RESUMED} when the run was resumed, {@link TestRunResumeOutcome#GONE} when it
     *         is not paused in this tenant or another request resumed it first, and
     *         {@link TestRunResumeOutcome#FORBIDDEN} when the current user did not start it.
     */
    TestRunResumeOutcome resumeAsync(
        long jobId, Map<String, Object> resumeData, Function<String, SseStreamBridge> sseStreamBridgeFactory,
        BiConsumer<String, CompletableFuture<WorkflowTestExecutionDTO>> afterFutureCallback,
        Consumer<String> whenCompleteCallback);

    /**
     * Tests the execution of a workflow given its identifier, input parameters, and execution environment.
     *
     * @param workflowId    The unique identifier of the workflow to be tested.
     * @param inputs        A map of input parameters to be supplied to the workflow during execution.
     * @param triggerName   The name of the workflow trigger the test run starts from; the first trigger when null.
     * @param environmentId The unique identifier of the environment in which the workflow will be executed.
     * @return A {@code WorkflowTestExecutionDTO} object that encapsulates the details of the execution, including the
     *         executed job and any associated trigger execution details.
     */
    WorkflowTestExecutionDTO executeSync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId);

    /**
     * Tests the execution of a workflow like {@link #executeSync(String, Map, String, long)}, and reports how the run
     * ended and where its trigger output came from. Before the run starts, every step that pauses a run, at any depth,
     * must have a saved sample output that resumes it; otherwise the run is refused. This check runs whether or not
     * {@code timeLimited} is set.
     *
     * @param workflowId    The unique identifier of the workflow to be tested.
     * @param inputs        A map of input parameters to be supplied to the workflow during execution.
     * @param triggerName   The name of the workflow trigger the test run starts from; the first trigger when null.
     * @param environmentId The unique identifier of the environment in which the workflow will be executed.
     * @param timeLimited   {@code true} to stop the run when the test runner's time limit passes and return the steps
     *                      that finished until then.
     * @return A {@code WorkflowTestRunDTO} with the execution, whether the run timed out, and the trigger data source.
     * @throws com.bytechef.exception.ConfigurationException when a step that pauses the run has no saved resumed sample
     *                                                       output
     */
    WorkflowTestRunDTO executeSync(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName, long environmentId,
        boolean timeLimited);

    /**
     * Stops the execution of a workflow associated with the specified job ID. A paused run is deleted.
     *
     * @param jobId The unique identifier of the job whose workflow execution is to be stopped.
     */
    void stop(long jobId);
}
