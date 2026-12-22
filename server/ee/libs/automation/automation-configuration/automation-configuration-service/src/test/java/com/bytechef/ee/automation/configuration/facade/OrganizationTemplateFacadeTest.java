/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflowType;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.TemplateArchiveDTO;
import com.bytechef.automation.configuration.service.PermissionService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.TemplateArchiveService;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.dto.OrganizationTemplateDTO;
import com.bytechef.ee.automation.configuration.service.OrganizationTemplateService;
import com.bytechef.ee.automation.configuration.service.WorkspaceService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith({
    MockitoExtension.class, ObjectMapperSetupExtension.class
})
class OrganizationTemplateFacadeTest {

    private static final long FIRST_PROJECT_ID = 11L;
    private static final long SECOND_PROJECT_ID = 12L;
    private static final long WORKSPACE_ID = 21L;

    @Mock
    private OrganizationTemplateService organizationTemplateService;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ProjectService projectService;

    @Mock
    private ProjectWorkflowService projectWorkflowService;

    @Mock
    private TemplateArchiveService templateArchiveService;

    @Mock
    private WorkspaceService workspaceService;

    private OrganizationTemplateFacade organizationTemplateFacade;

    @BeforeEach
    void beforeEach() {
        organizationTemplateFacade = new OrganizationTemplateFacadeImpl(
            organizationTemplateService, permissionService, projectService, projectWorkflowService,
            templateArchiveService, workspaceService);
    }

    @Test
    void testGetOrganizationTemplatesByNonAdminDoesNotLookUpSources() {
        OrganizationTemplate organizationTemplate = createWorkflowTemplate(FIRST_PROJECT_ID, UUID.randomUUID());

        when(organizationTemplateService.getOrganizationTemplates(TemplateType.WORKFLOW))
            .thenReturn(List.of(organizationTemplate));
        when(organizationTemplateService.fetchOrganizationTemplate(organizationTemplate.getUuid()))
            .thenReturn(Optional.of(organizationTemplate));

        assertThat(organizationTemplateFacade.getOrganizationTemplates(TemplateType.WORKFLOW, null, null)).hasSize(1);
        assertThat(organizationTemplateFacade.getOrganizationTemplate(String.valueOf(organizationTemplate.getUuid())))
            .isNotNull();

        verifyNoInteractions(projectService, projectWorkflowService, workspaceService);
    }

    @Test
    void testGetOrganizationTemplatesByAdminLoadsSourcesInBulk() {
        UUID firstWorkflowUuid = UUID.randomUUID();
        UUID secondWorkflowUuid = UUID.randomUUID();
        UUID missingWorkflowUuid = UUID.randomUUID();

        when(permissionService.isTenantAdmin()).thenReturn(true);
        when(organizationTemplateService.getOrganizationTemplates(TemplateType.WORKFLOW)).thenReturn(
            List.of(
                createWorkflowTemplate(FIRST_PROJECT_ID, firstWorkflowUuid),
                createWorkflowTemplate(FIRST_PROJECT_ID, missingWorkflowUuid),
                createWorkflowTemplate(SECOND_PROJECT_ID, secondWorkflowUuid)));

        List<Long> projectIds = List.of(FIRST_PROJECT_ID, SECOND_PROJECT_ID);

        when(projectService.getProjects(projectIds))
            .thenReturn(List.of(createPublishedProject(FIRST_PROJECT_ID), createPublishedProject(SECOND_PROJECT_ID)));
        when(projectWorkflowService.getProjectWorkflows(projectIds)).thenReturn(
            List.of(
                createProjectWorkflow(FIRST_PROJECT_ID, 1, firstWorkflowUuid),
                createProjectWorkflow(FIRST_PROJECT_ID, 2, missingWorkflowUuid),
                createProjectWorkflow(SECOND_PROJECT_ID, 1, secondWorkflowUuid)));
        when(workspaceService.getWorkspaces()).thenReturn(List.of(new Workspace(WORKSPACE_ID, "Sales")));

        List<OrganizationTemplateDTO> organizationTemplateDTOs = organizationTemplateFacade.getOrganizationTemplates(
            TemplateType.WORKFLOW, null, null);

        assertThat(organizationTemplateDTOs)
            .extracting(OrganizationTemplateDTO::republishable)
            .containsExactly(true, false, true);
        assertThat(organizationTemplateDTOs)
            .extracting(OrganizationTemplateDTO::sourceWorkspaceName)
            .containsOnly("Sales");

        verify(projectService).getProjects(projectIds);
        verify(projectWorkflowService).getProjectWorkflows(projectIds);
        verify(workspaceService).getWorkspaces();
        verifyNoMoreInteractions(projectService, projectWorkflowService, workspaceService);
    }

    @Test
    void testPublishOfASourcePublishedMeanwhileIsRefused() {
        when(projectService.fetchProject(FIRST_PROJECT_ID))
            .thenReturn(Optional.of(createPublishedProject(FIRST_PROJECT_ID)));
        when(templateArchiveService.createProjectArchive(FIRST_PROJECT_ID, 1, "Description"))
            .thenReturn(new TemplateArchiveDTO(new byte[0], List.of(), 0, false, false));
        when(organizationTemplateService.create(any(), any())).thenThrow(new DuplicateKeyException("sql detail"));

        assertThatThrownBy(
            () -> organizationTemplateFacade.publishProject(FIRST_PROJECT_ID, "Name", "Description", List.of()))
                .isInstanceOf(ConfigurationException.class)
                .hasMessage(
                    "Someone else has just published this source as a template. Reload the page and publish again to " +
                        "replace it");
    }

    @Test
    void testPublishWithInvalidDetailsReadsNothing() {
        assertThatThrownBy(
            () -> organizationTemplateFacade.publishProject(FIRST_PROJECT_ID, " ", "Description", List.of()))
                .isInstanceOf(ConfigurationException.class);

        verifyNoInteractions(projectService, templateArchiveService);
        verify(organizationTemplateService, never()).replaceSnapshot(
            anyLong(), any(), anyInt(), any(), anyInt());
        verify(organizationTemplateService, never()).updateDetails(anyLong(), anyString(), any(), any());
    }

    private static ProjectWorkflow createProjectWorkflow(long projectId, int projectVersion, UUID uuid) {
        return new ProjectWorkflow(projectId, projectVersion, "workflow", uuid, ProjectWorkflowType.WORKFLOW);
    }

    private static Project createPublishedProject(long projectId) {
        Project project = Project.builder()
            .id(projectId)
            .name("Project " + projectId)
            .workspaceId(WORKSPACE_ID)
            .build();

        project.publish("first");

        return project;
    }

    private static OrganizationTemplate createWorkflowTemplate(long projectId, UUID workflowUuid) {
        return OrganizationTemplate.builder()
            .id(1L)
            .uuid(UUID.randomUUID())
            .type(TemplateType.WORKFLOW)
            .name("Lead routing")
            .description("Routes leads")
            .sourceProjectId(projectId)
            .sourceWorkflowUuid(workflowUuid)
            .sourceProjectVersion(1)
            .snapshotDate(Instant.now())
            .workflowCount(1)
            .build();
    }
}
