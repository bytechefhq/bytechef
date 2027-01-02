/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.config.AppIntTestConfiguration;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppAgentRepositoryIntTest {

    private static final String OTHER_WORKFLOW_UUID = "0b0f3a3e-0000-4000-8000-000000000002";
    private static final UUID PROJECT_UUID = UUID.randomUUID();
    private static final String WORKFLOW_UUID = "0b0f3a3e-0000-4000-8000-000000000001";

    @Autowired
    private AppAgentRepository appAgentRepository;

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testSaveAndFindByKey() {
        AppInstance appInstance = saveAppInstance();

        appAgentRepository.save(newAppAgent(appInstance, "helper", 11L, WORKFLOW_UUID));

        AppAgent appAgent = appAgentRepository
            .findAllByAppInstanceIdAndAgentKeyOrderById(appInstance.getId(), "helper")
            .getFirst();

        assertThat(appAgent.getId()).isNotNull();
        assertThat(appAgent.getAppInstanceId()).isEqualTo(appInstance.getId());
        assertThat(appAgent.getAgentKey()).isEqualTo("helper");
        assertThat(appAgent.getProjectDeploymentId()).isEqualTo(11L);
        assertThat(appAgent.getProjectUuid()).isEqualTo(PROJECT_UUID);
        assertThat(appAgent.getWorkflowUuid()).isEqualTo(WORKFLOW_UUID);
        assertThat(appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(appInstance.getId(), "missing"))
            .isEmpty();
    }

    @Test
    void testRowsAreInTheOrderOfTheirIds() {
        AppInstance appInstance = saveAppInstance();

        appAgentRepository.save(newAppAgent(appInstance, "second", 11L, WORKFLOW_UUID));
        appAgentRepository.save(newAppAgent(appInstance, "first", null, WORKFLOW_UUID));

        assertThat(appAgentRepository.findAllByAppInstanceIdOrderById(appInstance.getId()))
            .extracting(AppAgent::getAgentKey)
            .containsExactly("second", "first");
    }

    @Test
    void testSameNeedUnderTheSameKeyIsRejected() {
        AppInstance appInstance = saveAppInstance();

        appAgentRepository.save(newAppAgent(appInstance, "helper", 11L, WORKFLOW_UUID));

        AppAgent duplicate = newAppAgent(appInstance, "helper", 12L, WORKFLOW_UUID);

        assertThatThrownBy(() -> appAgentRepository.save(duplicate))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testAnotherNeedUnderTheSameKeyIsAllowed() {
        AppInstance appInstance = saveAppInstance();

        appAgentRepository.save(newAppAgent(appInstance, "helper", 11L, WORKFLOW_UUID));
        appAgentRepository.save(newAppAgent(appInstance, "helper", 11L, OTHER_WORKFLOW_UUID));

        assertThat(appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(appInstance.getId(), "helper"))
            .extracting(AppAgent::getWorkflowUuid)
            .containsExactly(WORKFLOW_UUID, OTHER_WORKFLOW_UUID);
    }

    @Test
    void testDeletingTheInstanceDeletesItsAgents() {
        AppInstance appInstance = saveAppInstance();

        appAgentRepository.save(newAppAgent(appInstance, "helper", 11L, WORKFLOW_UUID));

        appInstanceRepository.deleteById(appInstance.getId());

        assertThat(appAgentRepository.findAllByAppInstanceIdOrderById(appInstance.getId())).isEmpty();
    }

    private static AppAgent newAppAgent(
        AppInstance appInstance, String agentKey, Long projectDeploymentId, String workflowUuid) {

        AppAgent appAgent = new AppAgent();

        appAgent.setAgentKey(agentKey);
        appAgent.setAppInstanceId(appInstance.getId());
        appAgent.setProjectDeploymentId(projectDeploymentId);

        AgentNeed need = new AgentNeed(PROJECT_UUID, workflowUuid, "Helper");

        appAgent.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));

        return appAgent;
    }

    private AppInstance saveAppInstance() {
        App app = appRepository.save(AppRepositoryIntTest.newApp("crm-dashboard"));

        return appInstanceRepository.save(AppInstanceRepositoryIntTest.newAppInstance(app.getId(), null, null));
    }
}
