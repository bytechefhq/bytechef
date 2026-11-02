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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.workflow.test.dto.WorkflowTestRunDTO;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
class ProjectWorkflowTestFacadeTest {

    private static final String WORKFLOW_ID = "workflow-1";

    @Test
    @SuppressWarnings("unchecked")
    void testTestWorkflowRunsInDevelopment() {
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        TestWorkflowExecutor testWorkflowExecutor = mock(TestWorkflowExecutor.class);
        ObjectProvider<TestWorkflowExecutor> objectProvider = mock(ObjectProvider.class);
        WorkflowTestRunDTO workflowTestRunDTO = mock(WorkflowTestRunDTO.class);
        Map<String, Object> inputs = Map.of("key", "value");

        when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(mock(ProjectWorkflow.class)));
        when(objectProvider.getIfAvailable()).thenReturn(testWorkflowExecutor);
        when(testWorkflowExecutor.executeSync(WORKFLOW_ID, inputs, null, Environment.DEVELOPMENT.ordinal(), true))
            .thenReturn(workflowTestRunDTO);

        ProjectWorkflowTestFacade facade = new ProjectWorkflowTestFacadeImpl(projectWorkflowService, objectProvider);

        assertThat(facade.testWorkflow(WORKFLOW_ID, inputs, null)).isSameAs(workflowTestRunDTO);

        verify(testWorkflowExecutor).executeSync(WORKFLOW_ID, inputs, null, Environment.DEVELOPMENT.ordinal(), true);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTestWorkflowRefusesNonProjectWorkflow() {
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        TestWorkflowExecutor testWorkflowExecutor = mock(TestWorkflowExecutor.class);
        ObjectProvider<TestWorkflowExecutor> objectProvider = mock(ObjectProvider.class);

        when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID)).thenReturn(Optional.empty());
        when(objectProvider.getIfAvailable()).thenReturn(testWorkflowExecutor);

        ProjectWorkflowTestFacade facade = new ProjectWorkflowTestFacadeImpl(projectWorkflowService, objectProvider);

        assertThatThrownBy(() -> facade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("testWorkflow tests project workflows only; workflow workflow-1 is not one.");

        verify(testWorkflowExecutor, never()).executeSync(any(), any(), any(), anyLong(), anyBoolean());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testTestWorkflowWithoutExecutor() {
        ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);
        ObjectProvider<TestWorkflowExecutor> objectProvider = mock(ObjectProvider.class);

        when(projectWorkflowService.fetchWorkflowProjectWorkflow(WORKFLOW_ID))
            .thenReturn(Optional.of(mock(ProjectWorkflow.class)));
        when(objectProvider.getIfAvailable()).thenReturn(null);

        ProjectWorkflowTestFacade facade = new ProjectWorkflowTestFacadeImpl(projectWorkflowService, objectProvider);

        assertThatThrownBy(() -> facade.testWorkflow(WORKFLOW_ID, Map.of(), null))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("Workflow test runs are not available on this server.");
    }

    @Test
    void testTestWorkflowRequiresWorkflowEdit() throws NoSuchMethodException {
        PreAuthorize preAuthorize = ProjectWorkflowTestFacadeImpl.class
            .getMethod("testWorkflow", String.class, Map.class, String.class)
            .getAnnotation(PreAuthorize.class);

        assertThat(preAuthorize).isNotNull();
        assertThat(preAuthorize.value()).isEqualTo(
            "hasWorkflowScopeInEnvironment(#workflowId, 'WORKFLOW_EDIT', " +
                "T(com.bytechef.platform.configuration.domain.Environment).DEVELOPMENT)");
        assertThat(ProjectWorkflowTestFacadeImpl.class.isAnnotationPresent(Transactional.class)).isFalse();
    }
}
