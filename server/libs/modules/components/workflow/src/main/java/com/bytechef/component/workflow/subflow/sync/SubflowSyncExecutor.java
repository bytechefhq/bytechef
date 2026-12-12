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

package com.bytechef.component.workflow.subflow.sync;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Executes a sub-workflow synchronously and returns its output.
 *
 * @author Ivica Cardic
 */
public interface SubflowSyncExecutor {

    @Nullable
    Object execute(
        String workflowUuid, String triggerName, Map<String, ?> inputs, boolean editorEnvironment,
        @Nullable Long callerJobId, @Nullable Long environmentId);

    boolean isSyncJob(long jobId);

    /**
     * Max sub-workflow calls of one model round that an agent runs in parallel.
     */
    int getMaxParallelAgentSubflows();
}
