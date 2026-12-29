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

package com.bytechef.platform.job.sync.executor;

import com.bytechef.atlas.execution.domain.Job;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * The job a sync wait returned, and whether the wait ran out of time before the job finished on its own.
 *
 * @param job       the job as it was when the wait returned
 * @param timedOut  {@code true} when the time limit passed before the job reached a terminal status
 * @param timeLimit the time limit the wait applied, or {@code null} when the wait had no time limit
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AwaitedJob(
    Job job, boolean timedOut, @Nullable Duration timeLimit, @Nullable Job pausedChildJob) {

    public AwaitedJob(Job job, boolean timedOut, @Nullable Duration timeLimit) {
        this(job, timedOut, timeLimit, null);
    }
}
