/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.automation.configuration.service.ConnectedUserProjectDeploymentResolver;
import com.bytechef.ee.embedded.configuration.domain.IntegrationInstance;
import com.bytechef.ee.embedded.configuration.service.IntegrationInstanceService;
import com.bytechef.ee.embedded.workflow.execution.ConnectedUserJobResolver.ConnectedUserJob;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException;
import com.bytechef.ee.embedded.workflow.execution.exception.WorkflowExecutionRestartException.Reason;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ConnectedUserJobRestartGuardTest {

    private static final long CONNECTED_USER_ID = 5;
    private static final long JOB_ID = 7;
    private static final long JOB_PRINCIPAL_ID = 9;

    private final ConnectedUserProjectDeploymentResolver connectedUserProjectDeploymentResolver = mock(
        ConnectedUserProjectDeploymentResolver.class);
    private final IntegrationInstanceService integrationInstanceService = mock(IntegrationInstanceService.class);
    private final Job job = new Job(JOB_ID);
    private final WorkflowExecutionRestartValidator workflowExecutionRestartValidator = mock(
        WorkflowExecutionRestartValidator.class);

    private final ConnectedUserJobRestartGuard connectedUserJobRestartGuard = new ConnectedUserJobRestartGuard(
        connectedUserProjectDeploymentResolver, integrationInstanceService, workflowExecutionRestartValidator);

    @ParameterizedTest
    @EnumSource(Reason.class)
    void testIntegrationRunIsRefusedWithTheReasonOfTheValidator(Reason reason) {
        stubIntegrationInstance();

        doThrow(new WorkflowExecutionRestartException(JOB_ID, reason))
            .when(workflowExecutionRestartValidator)
            .validate(new ConnectedUserJob(job, CONNECTED_USER_ID, JOB_PRINCIPAL_ID, PlatformType.EMBEDDED));

        assertThat(
            connectedUserJobRestartGuard.fetchRefusalReason(job, createWorkflowExecutionId(PlatformType.EMBEDDED)))
                .contains(reason.name());
    }

    @Test
    void testValidIntegrationRunIsNotRefused() {
        stubIntegrationInstance();

        assertThat(
            connectedUserJobRestartGuard.fetchRefusalReason(job, createWorkflowExecutionId(PlatformType.EMBEDDED)))
                .isEmpty();

        verify(workflowExecutionRestartValidator).validate(
            new ConnectedUserJob(job, CONNECTED_USER_ID, JOB_PRINCIPAL_ID, PlatformType.EMBEDDED));
    }

    @Test
    void testAutomationRunOfAConnectedUserIsChecked() {
        when(connectedUserProjectDeploymentResolver.getConnectedUserIds(List.of(JOB_PRINCIPAL_ID)))
            .thenReturn(Map.of(JOB_PRINCIPAL_ID, CONNECTED_USER_ID));

        doThrow(new WorkflowExecutionRestartException(JOB_ID, Reason.CONNECTION_INVALID))
            .when(workflowExecutionRestartValidator)
            .validate(new ConnectedUserJob(job, CONNECTED_USER_ID, JOB_PRINCIPAL_ID, PlatformType.AUTOMATION));

        assertThat(
            connectedUserJobRestartGuard.fetchRefusalReason(job, createWorkflowExecutionId(PlatformType.AUTOMATION)))
                .contains("CONNECTION_INVALID");
    }

    @Test
    void testAutomationRunWithoutAConnectedUserIsNotChecked() {
        when(connectedUserProjectDeploymentResolver.getConnectedUserIds(List.of(JOB_PRINCIPAL_ID)))
            .thenReturn(Map.of());

        assertThat(
            connectedUserJobRestartGuard.fetchRefusalReason(job, createWorkflowExecutionId(PlatformType.AUTOMATION)))
                .isEmpty();

        verifyNoInteractions(workflowExecutionRestartValidator);
    }

    private static WorkflowExecutionId createWorkflowExecutionId(PlatformType type) {
        return WorkflowExecutionId.of(type, JOB_PRINCIPAL_ID, "workflow-uuid", "trigger_1");
    }

    private void stubIntegrationInstance() {
        IntegrationInstance integrationInstance = mock(IntegrationInstance.class);

        when(integrationInstance.getConnectedUserId()).thenReturn(CONNECTED_USER_ID);
        when(integrationInstanceService.getIntegrationInstance(JOB_PRINCIPAL_ID)).thenReturn(integrationInstance);
    }
}
