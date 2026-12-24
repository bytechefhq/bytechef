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

package com.bytechef.atlas.coordinator.constant;

/**
 * @author Ivica Cardic
 */
public class MetadataConstants {

    /**
     * The jobs that ran the same subflow before, see {@code JobFacade#getEarlierJobIds}.
     */
    public static final String EARLIER_JOB_IDS = "__earlierJobIds";

    /**
     * Marks the error of a task whose worker is taken for dead.
     */
    public static final String LOST_TASK = "__lostTask";

    public static final String RESUME_DATA = "__resumeData";

    /**
     * Where the task runs in the job, see {@code TaskExecutionService#getTaskPath}.
     */
    public static final String TASK_PATH = "__taskPath";
}
