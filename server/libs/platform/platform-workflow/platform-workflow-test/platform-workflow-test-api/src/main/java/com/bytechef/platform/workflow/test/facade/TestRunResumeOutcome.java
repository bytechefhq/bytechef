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

/**
 * How a request to resume a paused test run ended.
 *
 * @author Ivica Cardic
 */
public enum TestRunResumeOutcome {

    /**
     * The run was resumed and streams the rest of its execution.
     */
    RESUMED,

    /**
     * The run is not paused in this tenant: it ended, was stopped, expired, or another request resumed it first.
     */
    GONE,

    /**
     * The current user did not start the run.
     */
    FORBIDDEN
}
