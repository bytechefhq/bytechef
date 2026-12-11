/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.exception.WorkflowErrorType;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.workflow.execution.facade.ProjectWorkflowExecutionFacade;
import com.bytechef.ee.embedded.configuration.domain.ConnectedUserProject;
import com.bytechef.ee.embedded.configuration.dto.ConnectedUserWorkflowExecutionPageDTO;
import com.bytechef.ee.embedded.configuration.service.ConnectedUserProjectService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserWorkflowExecutionFacadeTest {

    private static final long CONNECTED_USER_ID = 7L;
    private static final String EXTERNAL_USER_ID = "ext-user-1";
    private static final long PROJECT_ID = 3L;
    private static final String WORKFLOW_ID = "workflow-id-1";
    private static final String WORKFLOW_UUID = "workflow-uuid-1";

    private final ConnectedUserProjectService connectedUserProjectService = mock(ConnectedUserProjectService.class);
    private final ProjectWorkflowExecutionFacade projectWorkflowExecutionFacade =
        mock(ProjectWorkflowExecutionFacade.class);
    private final ProjectWorkflowService projectWorkflowService = mock(ProjectWorkflowService.class);

    private ConnectedUserWorkflowExecutionFacade connectedUserWorkflowExecutionFacade;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void beforeEach() {
        ObjectProvider<ProjectWorkflowExecutionFacade> projectWorkflowExecutionFacadeProvider =
            mock(ObjectProvider.class);

        when(projectWorkflowExecutionFacadeProvider.getIfAvailable())
            .thenReturn(projectWorkflowExecutionFacade);

        ObjectProvider<TaskExecutionService> taskExecutionServiceProvider = mock(ObjectProvider.class);

        when(taskExecutionServiceProvider.getObject())
            .thenReturn(mock(TaskExecutionService.class));

        connectedUserWorkflowExecutionFacade = new ConnectedUserWorkflowExecutionFacadeImpl(
            connectedUserProjectService, projectWorkflowExecutionFacadeProvider, projectWorkflowService,
            taskExecutionServiceProvider);
    }

    @Test
    void testUnknownConnectedUserIsNotFound() {
        when(connectedUserProjectService.fetchConnectUserProject(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> connectedUserWorkflowExecutionFacade.getWorkflowExecutions(
            EXTERNAL_USER_ID, Environment.PRODUCTION, WORKFLOW_UUID, 0))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                    configurationException.getErrorKey())
                        .isEqualTo(WorkflowErrorType.WORKFLOW_NOT_FOUND.getErrorKey()));

        verifyNoInteractions(projectWorkflowExecutionFacade);
    }

    @Test
    void testWorkflowOutsideTheConnectedUserProjectIsNotFound() {
        when(connectedUserProjectService.fetchConnectUserProject(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(Optional.of(new ConnectedUserProject(CONNECTED_USER_ID, 1L, PROJECT_ID, 0)));
        when(projectWorkflowService.fetchLastProjectWorkflowId(PROJECT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> connectedUserWorkflowExecutionFacade.getWorkflowExecutions(
            EXTERNAL_USER_ID, Environment.PRODUCTION, WORKFLOW_UUID, 0))
                .isInstanceOfSatisfying(ConfigurationException.class, configurationException -> assertThat(
                    configurationException.getErrorKey())
                        .isEqualTo(WorkflowErrorType.WORKFLOW_NOT_FOUND.getErrorKey()));

        verifyNoInteractions(projectWorkflowExecutionFacade);
    }

    @Test
    void testRunsAreFilteredByConnectedUserAndWorkflow() {
        when(connectedUserProjectService.fetchConnectUserProject(EXTERNAL_USER_ID, Environment.PRODUCTION))
            .thenReturn(Optional.of(new ConnectedUserProject(CONNECTED_USER_ID, 1L, PROJECT_ID, 0)));
        when(projectWorkflowService.fetchLastProjectWorkflowId(PROJECT_ID, WORKFLOW_UUID))
            .thenReturn(Optional.of(WORKFLOW_ID));
        when(projectWorkflowExecutionFacade.getWorkflowExecutions(
            true, (long) Environment.PRODUCTION.ordinal(), null, null, null, null, null, CONNECTED_USER_ID,
            WORKFLOW_ID, null, 0L, 2))
                .thenReturn(Page.empty());

        ConnectedUserWorkflowExecutionPageDTO workflowExecutionPageDTO = connectedUserWorkflowExecutionFacade
            .getWorkflowExecutions(EXTERNAL_USER_ID, Environment.PRODUCTION, WORKFLOW_UUID, 2);

        assertThat(workflowExecutionPageDTO.content()).isEmpty();

        verify(projectWorkflowExecutionFacade).getWorkflowExecutions(
            true, (long) Environment.PRODUCTION.ordinal(), null, null, null, null, null, CONNECTED_USER_ID,
            WORKFLOW_ID, null, 0L, 2);
    }
}
