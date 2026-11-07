/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.ai.workspace.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.cache.LocalCaches;
import com.bytechef.cache.config.CacheConfiguration;
import com.bytechef.ee.platform.ai.workspace.JobPrincipalWorkspaceResolver;
import com.bytechef.platform.constant.PlatformType;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiWorkspaceCacheConfigurationTest {

    private final ProjectDeploymentService projectDeploymentService = mock(ProjectDeploymentService.class);
    private final ProjectService projectService = mock(ProjectService.class);

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withPropertyValues("bytechef.edition=ee")
        .withUserConfiguration(CacheConfiguration.class, AiWorkspaceCacheConfiguration.class)
        .withBean(ProjectDeploymentService.class, () -> projectDeploymentService)
        .withBean(ProjectService.class, () -> projectService)
        .withBean(JobPrincipalWorkspaceResolver.class);

    @Test
    void testTheLookupIsCachedPerJobPrincipal() {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);
        Project project = mock(Project.class);

        when(projectDeployment.getProjectId()).thenReturn(7L);
        when(project.getWorkspaceId()).thenReturn(42L);
        when(projectDeploymentService.getProjectDeployment(3L)).thenReturn(projectDeployment);
        when(projectService.getProject(7L)).thenReturn(project);

        contextRunner.run(context -> {
            JobPrincipalWorkspaceResolver resolver = context.getBean(JobPrincipalWorkspaceResolver.class);

            assertThat(resolver.resolve(PlatformType.AUTOMATION, 3L)).isEqualTo(42L);
            assertThat(resolver.resolve(PlatformType.AUTOMATION, 3L)).isEqualTo(42L);

            verify(projectDeploymentService, times(1)).getProjectDeployment(3L);
        });
    }

    @Test
    void testAFailedLookupIsNotCachedSoTheNextCallRetries() {
        ProjectDeployment projectDeployment = mock(ProjectDeployment.class);
        Project project = mock(Project.class);

        when(projectDeployment.getProjectId()).thenReturn(7L);
        when(project.getWorkspaceId()).thenReturn(42L);
        when(projectDeploymentService.getProjectDeployment(3L))
            .thenThrow(new IllegalStateException("database is down"))
            .thenReturn(projectDeployment);
        when(projectService.getProject(7L)).thenReturn(project);

        contextRunner.run(context -> {
            JobPrincipalWorkspaceResolver resolver = context.getBean(JobPrincipalWorkspaceResolver.class);

            assertThat(resolver.resolve(PlatformType.AUTOMATION, 3L)).isNull();
            assertThat(resolver.resolve(PlatformType.AUTOMATION, 3L)).isEqualTo(42L);
            assertThat(resolver.resolve(PlatformType.AUTOMATION, 3L)).isEqualTo(42L);

            verify(projectDeploymentService, times(2)).getProjectDeployment(3L);
        });
    }

    @Test
    void testTheWorkspaceIdsExpireAfterFiveMinutes() {
        contextRunner.run(context -> {
            LocalCaches localCaches = context.getBean(LocalCaches.class);

            assertThat(localCaches.timeToLives())
                .containsEntry(JobPrincipalWorkspaceResolver.CACHE_NAME, Duration.ofMinutes(5));
        });
    }
}
