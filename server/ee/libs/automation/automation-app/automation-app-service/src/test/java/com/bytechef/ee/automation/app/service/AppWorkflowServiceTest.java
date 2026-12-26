/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.domain.AppWorkflowRun;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.repository.AppWorkflowRepository;
import com.bytechef.ee.automation.app.repository.AppWorkflowRunRepository;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class AppWorkflowServiceTest {

    private static final String UUID = "0b0f3a3e-0000-4000-8000-000000000001";

    @Mock
    private AppWorkflowRepository appWorkflowRepository;

    @Mock
    private AppWorkflowRunRepository appWorkflowRunRepository;

    private AppWorkflowServiceImpl appWorkflowService;

    @BeforeEach
    void beforeEach() {
        appWorkflowService = new AppWorkflowServiceImpl(appWorkflowRepository, appWorkflowRunRepository);
    }

    @Test
    void testCreateRunAssignsAFreshRunId() {
        when(appWorkflowRunRepository.save(any(AppWorkflowRun.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        AppWorkflowRun first = appWorkflowService.createRun(1L, "approve_refund", 99L, null);
        AppWorkflowRun second = appWorkflowService.createRun(1L, "approve_refund", 99L, null);

        assertThat(first.getRunId()).hasSize(36);
        assertThat(java.util.UUID.fromString(first.getRunId())).isNotNull();
        assertThat(first.getAppInstanceId()).isEqualTo(1L);
        assertThat(first.getWorkflowKey()).isEqualTo("approve_refund");
        assertThat(first.getJobId()).isEqualTo(99L);
        assertThat(first.getCreatedDate()).isNotNull();
        assertThat(second.getRunId()).isNotEqualTo(first.getRunId());
    }

    @Test
    void testFetchRunIsScopedToTheApp() {
        AppWorkflowRun appWorkflowRun = new AppWorkflowRun();

        when(appWorkflowRunRepository.findByAppInstanceIdAndRunId(1L, "r")).thenReturn(Optional.of(appWorkflowRun));

        assertThat(appWorkflowService.fetchRun(1L, "r")).containsSame(appWorkflowRun);
        assertThat(appWorkflowService.fetchRun(2L, "r")).isEmpty();
    }

    @Test
    void testCreateRunStoresTheUser() {
        when(appWorkflowRunRepository.save(any(AppWorkflowRun.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        AppWorkflowRun appWorkflowRun = appWorkflowService.createRun(1L, "approve_refund", 99L, 7L);

        assertThat(appWorkflowRun.getUserId()).isEqualTo(7L);
    }

    @Test
    void testFetchRunOfAUserIsScopedToTheUser() {
        AppWorkflowRun appWorkflowRun = new AppWorkflowRun();

        when(appWorkflowRunRepository.findByAppInstanceIdAndRunIdAndUserId(1L, "r", 7L))
            .thenReturn(Optional.of(appWorkflowRun));

        assertThat(appWorkflowService.fetchRun(1L, "r", 7L)).containsSame(appWorkflowRun);
        assertThat(appWorkflowService.fetchRun(1L, "r", 8L)).isEmpty();
    }

    @Test
    void testDeleteRunsCreatedBeforeDelegates() {
        Instant instant = Instant.parse("2026-01-01T00:00:00Z");

        when(appWorkflowRunRepository.deleteByCreatedDateBefore(instant)).thenReturn(4);

        assertThat(appWorkflowService.deleteRunsCreatedBefore(instant)).isEqualTo(4);
    }

    @Test
    void testDeleteBindingsDeletesEveryBindingOfTheInstance() {
        List<AppWorkflow> bindings = List.of(appWorkflow(5L, "approve_refund", 11L, UUID));

        when(appWorkflowRepository.findAllByAppInstanceIdOrderById(1L)).thenReturn(bindings);

        appWorkflowService.deleteBindings(1L);

        verify(appWorkflowRepository).deleteAll(bindings);
    }

    private static AppWorkflow appWorkflow(long id, String workflowKey, long projectDeploymentId, String workflowUuid) {
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setAppInstanceId(1L);
        appWorkflow.setId(id);
        appWorkflow.setProjectDeploymentId(projectDeploymentId);
        appWorkflow.setWorkflowKey(workflowKey);

        WorkflowNeed need = new WorkflowNeed(java.util.UUID.randomUUID(), workflowUuid, null, null);

        appWorkflow.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));

        return appWorkflow;
    }
}
