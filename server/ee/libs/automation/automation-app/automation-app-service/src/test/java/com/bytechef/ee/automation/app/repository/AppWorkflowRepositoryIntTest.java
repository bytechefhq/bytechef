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
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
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
 */
@ActiveProfiles("testint")
@SpringBootTest(classes = AppIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AppWorkflowRepositoryIntTest {

    private static final UUID PROJECT_UUID = UUID.randomUUID();

    @Autowired
    private AppInstanceRepository appInstanceRepository;

    @Autowired
    private AppRepository appRepository;

    @Autowired
    private AppWorkflowRepository appWorkflowRepository;

    @AfterEach
    void afterEach() {
        appRepository.deleteAll();
    }

    @Test
    void testSaveAndFindByAppInstanceIdAndWorkflowKey() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");
        String workflowUuid = UUID.randomUUID()
            .toString();

        appWorkflowRepository.save(newBinding(appInstance, "approve_refund", 11L, workflowUuid));

        AppWorkflow found = appWorkflowRepository
            .findAllByAppInstanceIdAndWorkflowKeyOrderById(appInstance.getId(), "approve_refund")
            .getFirst();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getAppInstanceId()).isEqualTo(appInstance.getId());
        assertThat(found.getWorkflowKey()).isEqualTo("approve_refund");
        assertThat(found.getProjectDeploymentId()).isEqualTo(11L);
        assertThat(found.getWorkflowUuid()).isEqualTo(workflowUuid);
        assertThat(appWorkflowRepository.findAllByAppInstanceIdAndWorkflowKeyOrderById(appInstance.getId(), "missing"))
            .isEmpty();
    }

    @Test
    void testFindAllByAppInstanceIdIsOrderedById() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");

        appWorkflowRepository.save(newBinding(appInstance, "b", 11L, UUID.randomUUID()
            .toString()));
        appWorkflowRepository.save(newBinding(appInstance, "a", 12L, UUID.randomUUID()
            .toString()));

        assertThat(appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstance.getId()))
            .extracting(AppWorkflow::getWorkflowKey)
            .containsExactly("b", "a");
    }

    @Test
    void testDuplicateNeedOfAWorkflowKeyPerAppIsRejected() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");

        appWorkflowRepository.save(newBinding(appInstance, "approve_refund", 11L, UUID.randomUUID()
            .toString()));

        AppWorkflow first = appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstance.getId())
            .getFirst();

        AppWorkflow duplicate = newBinding(appInstance, "approve_refund", 12L, first.getWorkflowUuid());

        assertThatThrownBy(() -> appWorkflowRepository.save(duplicate))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testDeletingTheAppDeletesItsWorkflowBindings() {
        AppInstance appInstance = saveAppInstance("crm-dashboard");

        appWorkflowRepository.save(newBinding(appInstance, "approve_refund", 11L, UUID.randomUUID()
            .toString()));

        appRepository.deleteById(appInstance.getAppId());

        assertThat(appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstance.getId())).isEmpty();
    }

    private static AppWorkflow
        newBinding(AppInstance appInstance, String workflowKey, long projectDeploymentId, String workflowUuid) {
        AppWorkflow appWorkflow = new AppWorkflow();

        appWorkflow.setAppInstanceId(appInstance.getId());
        appWorkflow.setWorkflowKey(workflowKey);
        appWorkflow.setProjectDeploymentId(projectDeploymentId);

        WorkflowNeed need = new WorkflowNeed(PROJECT_UUID, workflowUuid, null, null);

        appWorkflow.setNeed(JsonUtils.write(need), AppNeedRules.hash(need));

        return appWorkflow;
    }

    private AppInstance saveAppInstance(String name) {
        App app = appRepository.save(AppRepositoryIntTest.newApp(name));

        return appInstanceRepository.save(AppInstanceRepositoryIntTest.newAppInstance(app.getId(), null, null));
    }
}
