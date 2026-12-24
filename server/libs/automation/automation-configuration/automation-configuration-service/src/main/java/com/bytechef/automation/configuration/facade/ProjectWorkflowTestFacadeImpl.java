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

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.exception.ProjectWorkflowErrorType;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class ProjectWorkflowTestFacadeImpl implements ProjectWorkflowTestFacade {

    private static final String DEVELOPMENT = "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT";

    private final ProjectWorkflowService projectWorkflowService;
    private final ObjectProvider<TestWorkflowExecutor> testWorkflowExecutorProvider;

    @SuppressFBWarnings("EI")
    public ProjectWorkflowTestFacadeImpl(
        ProjectWorkflowService projectWorkflowService,
        ObjectProvider<TestWorkflowExecutor> testWorkflowExecutorProvider) {

        this.projectWorkflowService = projectWorkflowService;
        this.testWorkflowExecutorProvider = testWorkflowExecutorProvider;
    }

    @Override
    @PreAuthorize("hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " + DEVELOPMENT + ")")
    public WorkflowTestRunDTO testWorkflow(
        String workflowId, Map<String, Object> inputs, @Nullable String triggerName) {

        Optional<ProjectWorkflow> projectWorkflowOptional = projectWorkflowService.fetchWorkflowProjectWorkflow(
            workflowId);

        if (projectWorkflowOptional.isEmpty()) {

            throw new ConfigurationException(
                "testWorkflow tests project workflows only; workflow %s is not one.".formatted(workflowId),
                ProjectWorkflowErrorType.TEST_WORKFLOW);
        }

        TestWorkflowExecutor testWorkflowExecutor = testWorkflowExecutorProvider.getIfAvailable();

        if (testWorkflowExecutor == null) {
            throw new ConfigurationException(
                "Workflow test runs are not available on this server.", ProjectWorkflowErrorType.TEST_WORKFLOW);
        }

        return testWorkflowExecutor.executeSync(
            workflowId, inputs, triggerName, Environment.DEVELOPMENT.ordinal(), true);
    }
}
