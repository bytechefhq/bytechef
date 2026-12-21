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

package com.bytechef.platform.workflow.test.dto;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import org.jspecify.annotations.Nullable;

/**
 * The result of a test run.
 *
 * @param jobId                 the ID of the job the test run started; the job is deleted when the run returns
 * @param workflowTestExecution the job and trigger execution of the test run
 * @param timedOut              {@code true} when the run reached its time limit and was stopped
 * @param triggerDataSource     where the trigger output of the run came from
 * @param triggerOutput         the trigger output the run used: the inputs' value under the trigger's name, the saved
 *                              sample output (its first item for a non-batch trigger whose sample is a list), or
 *                              {@code null} when {@code triggerDataSource} is {@link TriggerDataSource#NONE}
 * @param timeLimitSeconds      the time limit the run was given, in seconds; {@code 0} when the run had no time limit
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record WorkflowTestRunDTO(
    long jobId, WorkflowTestExecutionDTO workflowTestExecution, boolean timedOut,
    TriggerDataSource triggerDataSource, @Nullable Object triggerOutput, long timeLimitSeconds) {
}
