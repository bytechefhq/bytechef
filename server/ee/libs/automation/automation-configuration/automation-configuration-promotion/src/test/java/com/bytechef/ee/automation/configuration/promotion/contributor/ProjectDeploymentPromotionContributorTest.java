/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.configuration.promotion.connection.WorkspaceConnectionEnvironmentMapper;
import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ProjectDeploymentPromotionContributorTest {

    @Test
    void testPreviewWithoutTheKnowledgeBaseFeatureSkipsItsWarnings() {
        ProjectDeploymentPromoter projectDeploymentPromoter = mock(ProjectDeploymentPromoter.class);

        EnvironmentPromotionPreview preview = preview(projectDeploymentPromoter);

        assertThat(preview.warnings()).hasSize(1);

        verify(projectDeploymentPromoter, never()).collectKnowledgeBaseIds(any());
    }

    private static EnvironmentPromotionPreview preview(ProjectDeploymentPromoter projectDeploymentPromoter) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();

        ObjectProvider<KnowledgeBaseService> knowledgeBaseServiceProvider = beanFactory.getBeanProvider(
            KnowledgeBaseService.class);

        ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
        ProjectService projectService = mock(ProjectService.class);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setId(1L);
        projectDeployment.setProjectId(2L);
        projectDeployment.setProjectVersion(1);
        projectDeployment.setUuid(UUID.randomUUID());

        when(projectDeploymentService.getProjectDeployment(1L)).thenReturn(projectDeployment);
        when(projectService.getProject(2L)).thenReturn(
            Project.builder()
                .id(2L)
                .name("Support")
                .workspaceId(3L)
                .build());

        ProjectDeploymentPromotionContributor projectDeploymentPromotionContributor =
            new ProjectDeploymentPromotionContributor(
                mock(WorkspaceConnectionEnvironmentMapper.class), mock(ConnectionService.class),
                knowledgeBaseServiceProvider, mock(ProjectDeploymentFacade.class), projectDeploymentPromoter,
                projectDeploymentService, projectService, mock(WorkspaceDataTableFacade.class));

        return projectDeploymentPromotionContributor.preview(1L, Environment.DEVELOPMENT, Environment.STAGING);
    }
}
