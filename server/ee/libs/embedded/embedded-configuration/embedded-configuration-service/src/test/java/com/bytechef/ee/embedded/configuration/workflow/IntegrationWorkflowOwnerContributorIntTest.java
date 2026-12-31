/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.ee.embedded.configuration.config.IntegrationIntTestConfiguration;
import com.bytechef.ee.embedded.configuration.config.IntegrationIntTestConfigurationSharedMocks;
import com.bytechef.ee.embedded.configuration.domain.Integration;
import com.bytechef.ee.embedded.configuration.repository.IntegrationRepository;
import com.bytechef.ee.embedded.configuration.repository.IntegrationWorkflowRepository;
import com.bytechef.ee.embedded.configuration.service.IntegrationService;
import com.bytechef.ee.embedded.configuration.service.IntegrationWorkflowService;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import org.apache.commons.lang3.Validate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = IntegrationIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@IntegrationIntTestConfigurationSharedMocks
class IntegrationWorkflowOwnerContributorIntTest {

    @Autowired
    private IntegrationRepository integrationRepository;

    @Autowired
    private IntegrationService integrationService;

    @Autowired
    private IntegrationWorkflowRepository integrationWorkflowRepository;

    @Autowired
    private IntegrationWorkflowService integrationWorkflowService;

    private IntegrationWorkflowOwnerContributor integrationWorkflowOwnerContributor;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        integrationWorkflowRepository.deleteAll();
        integrationRepository.deleteAll();
    }

    @BeforeEach
    void beforeEach() {
        Integration integration = integrationRepository.save(
            Integration.builder()
                .componentName("componentName")
                .name("Billing")
                .build());

        long integrationId = Validate.notNull(integration.getId(), "id");

        integrationWorkflowService.addWorkflow(integrationId, 1, "published");
        integrationService.publishIntegration(integrationId, "v1");
        integrationWorkflowService.addWorkflow(integrationId, 2, "draft");

        Workflow publishedWorkflow = mock(Workflow.class);

        when(publishedWorkflow.getId()).thenReturn("published");
        when(publishedWorkflow.getLabel()).thenReturn("Send invoice");

        WorkflowService workflowService = mock(WorkflowService.class);

        when(workflowService.getWorkflows(anyList())).thenReturn(List.of(publishedWorkflow));

        integrationWorkflowOwnerContributor = new IntegrationWorkflowOwnerContributor(
            integrationService, integrationWorkflowRepository, workflowService);
    }

    @Test
    void testDraftWorkflowIdsLeaveOutPublishedVersions() {
        assertThat(integrationWorkflowOwnerContributor.getDraftWorkflowIds()).containsExactly("draft");
    }

    @Test
    void testOwnersAreVisibleToAnAdmin() {
        authenticate(AuthorityConstants.ADMIN);

        List<WorkflowOwner> workflowOwners = integrationWorkflowOwnerContributor.getWorkflowOwners(
            List.of("published", "draft", "unknown"));

        assertThat(workflowOwners).containsExactlyInAnyOrder(
            new WorkflowOwner("published", "Send invoice", "INTEGRATION", "Billing", 1, false, true),
            new WorkflowOwner("draft", "draft", "INTEGRATION", "Billing", 2, true, true));
    }

    @Test
    void testOwnersAreNotVisibleToAUser() {
        authenticate(AuthorityConstants.USER);

        assertThat(integrationWorkflowOwnerContributor.getWorkflowOwners(List.of("published")))
            .extracting(WorkflowOwner::visible)
            .containsExactly(false);
    }

    private static void authenticate(String authority) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken("user", null, AuthorityUtils.createAuthorityList(authority)));

        SecurityContextHolder.setContext(securityContext);
    }
}
