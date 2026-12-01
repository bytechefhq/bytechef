/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture.projectDeploymentWorkflow;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestConfiguration;
import com.bytechef.ee.automation.configuration.promotion.config.ProjectDeploymentPromotionIntTestFixture;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.AiServerProjectStore;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.SourceProjectView;
import com.bytechef.ee.automation.configuration.promotion.deployment.AiServerProjectPromoter.TargetProject;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(
    classes = ProjectDeploymentPromotionIntTestConfiguration.class, properties = "bytechef.webhook-url=/webhooks/{id}")
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class AiServerProjectPromoterIntTest {

    private static final String PROJECT_ASSET_TYPE = "MCP_PROJECT";
    private static final String PROJECT_NAME = "Billing";
    private static final long TARGET_SERVER_PROJECT_ID = 300L;
    private static final String WORKFLOW_LABEL = "Notify";

    private final AiServerProjectStore aiServerProjectStore = mock(AiServerProjectStore.class);

    @Autowired
    private AiServerProjectPromoter aiServerProjectPromoter;

    @Autowired
    private ProjectDeploymentPromotionIntTestFixture fixture;

    private long projectId;

    @BeforeEach
    void beforeEach() {
        long workspaceId = fixture.setUp();

        projectId = fixture.createProject(workspaceId, PROJECT_NAME);

        fixture.addWorkflow(projectId, WORKFLOW_LABEL);
        fixture.publish(projectId, "v1");
        fixture.publish(projectId, "v2");

        when(aiServerProjectStore.mappings(TARGET_SERVER_PROJECT_ID)).thenReturn(List.of());
    }

    @AfterEach
    void afterEach() {
        fixture.tearDown();
    }

    @Test
    void testVersionOnlyChangeEmitsProjectUpdate() {
        ProjectDeployment targetProjectDeployment = createDeployment(Environment.STAGING, 1);

        List<PromotionChange> changes =
            predictProjectChanges(createDeployment(Environment.DEVELOPMENT, 2), targetProjectDeployment);

        assertThat(changes).containsExactly(
            new PromotionChange(
                Kind.UPDATE, PROJECT_ASSET_TYPE, projectId + ":" + targetProjectDeployment.getUuid(), null,
                PROJECT_NAME, "v1 → v2", false));
    }

    @Test
    void testSameVersionEmitsNoProjectChange() {
        List<PromotionChange> changes = predictProjectChanges(
            createDeployment(Environment.DEVELOPMENT, 2), createDeployment(Environment.STAGING, 2));

        assertThat(changes).isEmpty();
    }

    private ProjectDeployment createDeployment(Environment environment, int projectVersion) {
        return fixture.createProjectDeployment(
            projectId, projectVersion, environment, environment.name(),
            List.of(
                projectDeploymentWorkflow(
                    fixture.workflowId(projectId, projectVersion, WORKFLOW_LABEL), false, Map.of(), List.of())));
    }

    private List<PromotionChange> predictProjectChanges(
        ProjectDeployment sourceProjectDeployment, ProjectDeployment targetProjectDeployment) {

        Map<Long, Deque<TargetProject>> targetProjectsByProjectId = AiServerProjectPromoter.groupByProjectId(
            List.of(new TargetProject(TARGET_SERVER_PROJECT_ID, targetProjectDeployment)));

        return aiServerProjectPromoter.predictProjectChanges(
            List.of(new SourceProjectView(sourceProjectDeployment, Map.of(), List::of)), targetProjectsByProjectId,
            PROJECT_ASSET_TYPE, curProjectId -> PROJECT_NAME, aiServerProjectStore);
    }
}
