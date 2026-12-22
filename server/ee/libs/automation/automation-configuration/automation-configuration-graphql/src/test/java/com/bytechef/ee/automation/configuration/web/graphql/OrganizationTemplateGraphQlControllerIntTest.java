/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.web.graphql;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import com.bytechef.ee.automation.configuration.facade.OrganizationTemplateFacade;
import com.bytechef.ee.automation.configuration.web.graphql.config.AutomationConfigurationGraphQlTestConfiguration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.graphql.test.autoconfigure.GraphQlTest;
import org.springframework.graphql.test.tester.GraphQlTester;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ContextConfiguration(classes = {
    AutomationConfigurationGraphQlTestConfiguration.class,
    OrganizationTemplateGraphQlController.class
})
@GraphQlTest(
    controllers = OrganizationTemplateGraphQlController.class,
    properties = {
        "bytechef.coordinator.enabled=true",
        "bytechef.edition=ee",
        "spring.graphql.schema.locations=classpath*:/graphql/"
    })
class OrganizationTemplateGraphQlControllerIntTest {

    private static final String ALL_FIELDS = "uuid type name description categories componentNames workflowCount "
        + "sourceProjectId sourceProjectName sourceWorkspaceId sourceWorkspaceName sourceWorkflowUuid "
        + "sourceProjectVersion sourceLastPublishedVersion republishable snapshotDate createdBy lastModifiedDate";

    @Autowired
    private GraphQlTester graphQlTester;

    @MockitoBean
    private OrganizationTemplateFacade organizationTemplateFacade;

    @Test
    void testOrganizationTemplatesQuery() {
        when(organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, "invoice", "Finance"))
            .thenReturn(List.of(createAdminOrganizationTemplateDTO()));

        GraphQlTester.Response response = graphQlTester
            .document(
                "{ organizationTemplates(type: WORKFLOW, query: \"invoice\", category: \"Finance\") { " + ALL_FIELDS
                    + " } }")
            .execute();

        response.path("organizationTemplates[0].uuid")
            .entity(String.class)
            .isEqualTo("abc");
        response.path("organizationTemplates[0].type")
            .entity(String.class)
            .isEqualTo("WORKFLOW");
        response.path("organizationTemplates[0].categories")
            .entityList(String.class)
            .containsExactly("Finance");
        response.path("organizationTemplates[0].componentNames")
            .entityList(String.class)
            .containsExactly("slack");
        response.path("organizationTemplates[0].workflowCount")
            .entity(Integer.class)
            .isEqualTo(1);
        response.path("organizationTemplates[0].sourceProjectId")
            .entity(String.class)
            .isEqualTo("5");
        response.path("organizationTemplates[0].sourceWorkspaceId")
            .entity(String.class)
            .isEqualTo("7");
        response.path("organizationTemplates[0].sourceLastPublishedVersion")
            .entity(Integer.class)
            .isEqualTo(3);
        response.path("organizationTemplates[0].republishable")
            .entity(Boolean.class)
            .isEqualTo(true);
        response.path("organizationTemplates[0].snapshotDate")
            .entity(Long.class)
            .isEqualTo(1_700_000_000_123L);
        response.path("organizationTemplates[0].lastModifiedDate")
            .entity(Long.class)
            .isEqualTo(1_700_000_100_456L);
    }

    @Test
    void testOrganizationTemplateQueryReturnsNullSourceFields() {
        when(organizationTemplateFacade.getOrganizationTemplate("abc"))
            .thenReturn(createMemberOrganizationTemplateDTO());

        GraphQlTester.Response response = graphQlTester
            .document("{ organizationTemplate(uuid: \"abc\") { " + ALL_FIELDS + " } }")
            .execute();

        response.path("organizationTemplate.sourceProjectId")
            .valueIsNull();
        response.path("organizationTemplate.sourceProjectName")
            .valueIsNull();
        response.path("organizationTemplate.sourceWorkspaceId")
            .valueIsNull();
        response.path("organizationTemplate.sourceWorkspaceName")
            .valueIsNull();
        response.path("organizationTemplate.sourceWorkflowUuid")
            .valueIsNull();
        response.path("organizationTemplate.sourceLastPublishedVersion")
            .valueIsNull();
        response.path("organizationTemplate.createdBy")
            .valueIsNull();
    }

    @Test
    void testOrganizationTemplateBySourceQuery() {
        when(organizationTemplateFacade.fetchOrganizationTemplateBySource(TemplateType.WORKFLOW, 5L, "wf"))
            .thenReturn(createAdminOrganizationTemplateDTO());

        graphQlTester
            .document("{ organizationTemplateBySource(type: WORKFLOW, projectId: 5, workflowUuid: \"wf\") { uuid } }")
            .execute()
            .path("organizationTemplateBySource.uuid")
            .entity(String.class)
            .isEqualTo("abc");
    }

    @Test
    void testOrganizationTemplatePublishRefusalQueryWhenAllowed() {
        graphQlTester
            .document("{ organizationTemplatePublishRefusal(type: PROJECT, projectId: 5) }")
            .execute()
            .path("organizationTemplatePublishRefusal")
            .valueIsNull();

        verify(organizationTemplateFacade).getPublishRefusalReason(TemplateType.PROJECT, 5L, null);
    }

    @Test
    void testOrganizationTemplatePublishRefusalQueryWhenRefused() {
        when(organizationTemplateFacade.getPublishRefusalReason(TemplateType.WORKFLOW, 5L, "wf"))
            .thenReturn("Publish the project first");

        graphQlTester
            .document("{ organizationTemplatePublishRefusal(type: WORKFLOW, projectId: 5, workflowUuid: \"wf\") }")
            .execute()
            .path("organizationTemplatePublishRefusal")
            .entity(String.class)
            .isEqualTo("Publish the project first");
    }

    @Test
    void testPublishProjectMutation() {
        when(organizationTemplateFacade.publishProject(5L, "Name", "Description", List.of("Finance", "Sales")))
            .thenReturn("abc");

        graphQlTester
            .document(
                "mutation { publishProjectOrganizationTemplate(projectId: 5, name: \"Name\", "
                    + "description: \"Description\", categories: [\"Finance\", \"Sales\"]) }")
            .execute()
            .path("publishProjectOrganizationTemplate")
            .entity(String.class)
            .isEqualTo("abc");
    }

    @Test
    void testPublishWorkflowMutation() {
        when(organizationTemplateFacade.publishWorkflow(5L, "wf", "Name", "Description", List.of("Finance")))
            .thenReturn("abc");

        graphQlTester
            .document(
                "mutation { publishWorkflowOrganizationTemplate(projectId: 5, workflowUuid: \"wf\", "
                    + "name: \"Name\", description: \"Description\", categories: [\"Finance\"]) }")
            .execute()
            .path("publishWorkflowOrganizationTemplate")
            .entity(String.class)
            .isEqualTo("abc");
    }

    @Test
    void testUpdateMutation() {
        graphQlTester
            .document(
                "mutation { updateOrganizationTemplate(uuid: \"abc\", name: \"Name\", "
                    + "description: \"Description\", categories: [\"Finance\"]) }")
            .execute()
            .path("updateOrganizationTemplate")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(organizationTemplateFacade)
            .updateOrganizationTemplate("abc", "Name", "Description", List.of("Finance"));
    }

    @Test
    void testRepublishMutation() {
        graphQlTester
            .document("mutation { republishOrganizationTemplate(uuid: \"abc\") }")
            .execute()
            .path("republishOrganizationTemplate")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(organizationTemplateFacade).republishOrganizationTemplate("abc");
    }

    @Test
    void testUnpublishMutation() {
        graphQlTester
            .document("mutation { unpublishOrganizationTemplate(uuid: \"abc\") }")
            .execute()
            .path("unpublishOrganizationTemplate")
            .entity(Boolean.class)
            .isEqualTo(true);

        verify(organizationTemplateFacade).unpublishOrganizationTemplate("abc");
    }

    private static OrganizationTemplateDTO createAdminOrganizationTemplateDTO() {
        return new OrganizationTemplateDTO(
            "abc", TemplateType.WORKFLOW, "Name", "Description", List.of("Finance"), List.of("slack"), 1, 5L,
            "Project", 7L, "Workspace", "wf", 2, 3, true, Instant.ofEpochMilli(1_700_000_000_123L),
            "admin@localhost.com", Instant.ofEpochMilli(1_700_000_100_456L));
    }

    private static OrganizationTemplateDTO createMemberOrganizationTemplateDTO() {
        return new OrganizationTemplateDTO(
            "abc", TemplateType.WORKFLOW, "Name", "Description", List.of("Finance"), List.of("slack"), 1, null, null,
            null, null, null, 2, null, false, Instant.ofEpochMilli(1_700_000_000_123L), null,
            Instant.ofEpochMilli(1_700_000_100_456L));
    }
}
