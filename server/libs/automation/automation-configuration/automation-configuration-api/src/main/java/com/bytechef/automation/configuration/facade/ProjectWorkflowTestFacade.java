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

package com.bytechef.automation.configuration.facade;

import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface ProjectWorkflowTestFacade {

    /**
     * Runs a project workflow in the development environment, stopping the run when the test time limit passes.
     *
     * @param workflowId  the workflow to run; it must belong to a project
     * @param inputs      the workflow inputs
     * @param triggerName the trigger the run starts from; the first trigger when null
     * @return how the run ended, with the steps that finished
     */
    WorkflowTestRunDTO testWorkflow(String workflowId, Map<String, Object> inputs, @Nullable String triggerName);
}
