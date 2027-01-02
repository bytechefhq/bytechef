/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.repository.AppAgentRepository;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
class AppAgentServiceTest {

    private static final AgentNeed NEED = new AgentNeed(
        UUID.fromString("0b0f3a3e-0000-4000-8000-000000000001"), "0b0f3a3e-0000-4000-8000-000000000002",
        "Order helper");
    private static final AgentNeed OTHER_NEED = new AgentNeed(
        UUID.fromString("0b0f3a3e-0000-4000-8000-000000000001"), "0b0f3a3e-0000-4000-8000-000000000003",
        "Other helper");

    @Mock
    private AppAgentRepository appAgentRepository;

    private AppAgentService appAgentService;

    @BeforeEach
    void beforeEach() {
        appAgentService = new AppAgentServiceImpl(appAgentRepository);

        lenient().when(appAgentRepository.save(any(AppAgent.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void testConfirmStoresTheNeedWithItsLabel() {
        AppAgent appAgent = appAgentService.confirm(1L, "helper", NEED, null);

        assertThat(appAgent.getAppInstanceId()).isEqualTo(1L);
        assertThat(appAgent.getAgentKey()).isEqualTo("helper");
        assertThat(appAgent.getNeedHash()).isEqualTo(AppNeedRules.hash(NEED));
        assertThat(appAgent.getProjectDeploymentId()).isNull();
        assertThat(appAgent.getProjectUuid()).isEqualTo(NEED.projectUuid());
        assertThat(appAgent.getWorkflowUuid()).isEqualTo(NEED.workflowUuid());
        assertThat(JsonUtils.read(appAgent.getNeed(), AgentNeed.class)).isEqualTo(NEED);
    }

    @Test
    void testConfirmAgainChangesTheSameRow() {
        AppAgent existingAppAgent = newAppAgent(5L, "helper", 11L, NEED);

        when(
            appAgentRepository.findByAppInstanceIdAndAgentKeyAndNeedHash(1L, "helper", AppNeedRules.hash(NEED)))
                .thenReturn(Optional.of(existingAppAgent));

        AppAgent appAgent = appAgentService.confirm(1L, "helper", NEED, 12L);

        assertThat(appAgent).isSameAs(existingAppAgent);
        assertThat(appAgent.getId()).isEqualTo(5L);
        assertThat(appAgent.getProjectDeploymentId()).isEqualTo(12L);
    }

    @Test
    void testFetchBindingGivesTheNewestRow() {
        AppAgent newestAppAgent = newAppAgent(6L, "helper", 12L, OTHER_NEED);

        when(appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(1L, "helper"))
            .thenReturn(List.of(newAppAgent(5L, "helper", 11L, NEED), newestAppAgent));

        assertThat(appAgentService.fetchBinding(1L, "helper")).containsSame(newestAppAgent);
        assertThat(appAgentService.fetchBinding(1L, "missing")).isEmpty();
    }

    @Test
    void testGetBindingsGivesTheNewestRowOfEachKey() {
        AppAgent oldAppAgent = newAppAgent(5L, "helper", 11L, NEED);
        AppAgent otherAppAgent = newAppAgent(6L, "assistant", 11L, NEED);
        AppAgent newestAppAgent = newAppAgent(7L, "helper", 12L, OTHER_NEED);

        List<AppAgent> appAgents = List.of(oldAppAgent, otherAppAgent, newestAppAgent);

        when(appAgentRepository.findAllByAppInstanceIdOrderById(1L)).thenReturn(appAgents);

        assertThat(appAgentService.getBindings(1L))
            .extracting(AppAgent::getId)
            .containsExactly(6L, 7L);
        assertThat(appAgentService.getConfirmedRows(1L)).isEqualTo(appAgents);
    }

    @Test
    void testWithdrawDeletesOnlyTheRowOfTheHash() {
        AppAgent appAgent = newAppAgent(5L, "helper", 11L, NEED);

        when(appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(1L, "helper"))
            .thenReturn(List.of(appAgent, newAppAgent(6L, "helper", 11L, OTHER_NEED)));

        assertThat(appAgentService.withdraw(1L, "helper", AppNeedRules.hash(NEED))).isTrue();

        verify(appAgentRepository).deleteAll(List.of(appAgent));
    }

    @Test
    void testWithdrawWithAnotherHashDeletesNothing() {
        when(appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(1L, "helper"))
            .thenReturn(List.of(newAppAgent(5L, "helper", 11L, NEED)));

        assertThat(appAgentService.withdraw(1L, "helper", AppNeedRules.hash(OTHER_NEED))).isFalse();

        verify(appAgentRepository).deleteAll(List.of());
    }

    private static AppAgent newAppAgent(long id, String agentKey, long projectDeploymentId, AgentNeed need) {
        AppAgent appAgent = new AppAgent();

        appAgent.setAgentKey(agentKey);
        appAgent.setAppInstanceId(1L);
        appAgent.setId(id);
        appAgent.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));
        appAgent.setProjectDeploymentId(projectDeploymentId);

        return appAgent;
    }
}
