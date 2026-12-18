/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.embedded.configuration.service.AutomationProjectConfigurationService;
import com.bytechef.ee.embedded.configuration.tool.exception.EmbeddedAutomationToolErrorType;
import com.bytechef.ee.embedded.configuration.tool.model.EmbeddedAutomationInfo;
import com.bytechef.exception.ExecutionException;
import com.bytechef.platform.configuration.domain.Environment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedAutomationToolsIntTest extends AbstractEmbeddedConfigurationToolIntTest {

    @Autowired
    private AutomationProjectConfigurationService automationProjectConfigurationService;

    @Autowired
    private ProjectService projectService;

    private EmbeddedAutomationTools embeddedAutomationTools;

    @BeforeEach
    void beforeEach() {
        embeddedAutomationTools = new EmbeddedAutomationTools(automationProjectFacade);
    }

    @Test
    void testListEmbeddedAutomationsMapsThePublicationState() {
        long projectId = automationProjectFacade.createProject("Sync", "Syncs", null, null, null);

        automationProjectFacade.publishProject(projectId, null);

        Project project = projectService.getProject(projectId);

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        int publishedVersion = lastPublishedProjectVersion.getVersion();

        automationProjectConfigurationService.create(
            projectId, Environment.PRODUCTION.ordinal(), "Default", null, publishedVersion, true, true);

        assertThat(embeddedAutomationTools.listEmbeddedAutomations())
            .containsExactly(
                new EmbeddedAutomationInfo(
                    projectId, "Sync", "Syncs", true, publishedVersion, project.getLastPublishedDate(), false, 1));
        assertThat(project.getLastPublishedDate()).isNotNull();
    }

    @Test
    void testCreateEmbeddedAutomationAnswersWithoutReadingTheProjectBack() {
        EmbeddedAutomationInfo embeddedAutomationInfo = embeddedAutomationTools.createEmbeddedAutomation("Sync", null);

        Project project = projectService.getProject(embeddedAutomationInfo.id());

        assertThat(embeddedAutomationInfo)
            .isEqualTo(new EmbeddedAutomationInfo(project.getId(), "Sync", null, false, null, null, true, 0));
        assertThat(project.getName()).isEqualTo("Sync");
        verify(automationProjectFacade, never()).getProject(anyLong());
    }

    @Test
    void testPublishEmbeddedAutomationPassesABlankDescriptionAsNone() {
        long projectId = automationProjectFacade.createProject("Sync", "", null, null, null);

        String result = embeddedAutomationTools.publishEmbeddedAutomation(projectId, "  ");

        Project project = projectService.getProject(projectId);

        verify(automationProjectFacade).publishProject(projectId, null);
        assertThat(result)
            .isEqualTo(
                "Embedded automation (ID: " + projectId + ") has been published as version 1.");
        assertThat(project.getLastPublishedProjectVersion())
            .extracting(ProjectVersion::getVersion)
            .isEqualTo(1);
    }

    @Test
    void testAnUnknownEmbeddedAutomationIsReportedByItsMessage() {
        assertThatThrownBy(() -> embeddedAutomationTools.getEmbeddedAutomation(Long.MAX_VALUE))
            .isInstanceOf(ExecutionException.class)
            .hasMessage("Failed to get Embedded automation: Project " + Long.MAX_VALUE + " not found")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(EmbeddedAutomationToolErrorType.GET.getErrorKey());
    }

    @Test
    void testAWorkspaceProjectCannotBePublishedAsAnEmbeddedAutomation() {
        Project project = new Project();

        project.setName("Workspace project");
        project.setWorkspaceId(Workspace.DEFAULT_WORKSPACE_ID);

        project = projectService.create(project);

        long projectId = project.getId();

        assertThatThrownBy(() -> embeddedAutomationTools.publishEmbeddedAutomation(projectId, null))
            .isInstanceOf(ExecutionException.class)
            .hasMessage(
                "Failed to publish Embedded automation: Project with id " + projectId +
                    " is not an automation project")
            .extracting(throwable -> ((ExecutionException) throwable).getErrorKey())
            .isEqualTo(EmbeddedAutomationToolErrorType.PUBLISH.getErrorKey());
    }
}
