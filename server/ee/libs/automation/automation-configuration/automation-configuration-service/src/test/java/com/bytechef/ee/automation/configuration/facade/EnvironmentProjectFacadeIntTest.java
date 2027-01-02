/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectFacadeImpl;
import com.bytechef.automation.configuration.facade.ProjectVersionWorkflowChangeFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.automation.configuration.security.ProjectVisibilityFilter;
import com.bytechef.automation.configuration.security.ProjectVisibilityPolicy;
import com.bytechef.automation.configuration.service.PreBuiltTemplateService;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectServiceImpl;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.automation.configuration.service.SharedTemplateService;
import com.bytechef.automation.configuration.util.ComponentDefinitionHelper;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.config.EmbeddedOwnerContributorsTestConfiguration;
import com.bytechef.ee.automation.configuration.repository.ProjectCodeWorkflowRepository;
import com.bytechef.ee.automation.configuration.repository.WorkspaceRepository;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowServiceImpl;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.repository.CodeWorkflowContainerRepository;
import com.bytechef.encryption.Encryption;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.platform.category.service.CategoryService;
import com.bytechef.platform.configuration.service.WorkflowNodeTestOutputService;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.file.storage.SharedTemplateFileStorage;
import com.bytechef.platform.security.domain.ResourceVisibilityPolicyRegistry;
import com.bytechef.platform.tag.service.TagService;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = EnvironmentProjectFacadeIntTest.Config.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
class EnvironmentProjectFacadeIntTest {

    @Autowired
    private CodeWorkflowContainerRepository codeWorkflowContainerRepository;

    @Autowired
    private EnvironmentProjectFacade environmentProjectFacade;

    @Autowired
    private ProjectCodeWorkflowService projectCodeWorkflowService;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    @Test
    void testGetProjectsMarksTheCodeWorkflowProject() {
        Workspace workspace = workspaceRepository.save(new Workspace("Environment Projects"));

        Project codeProject = createProject("Code Orders", workspace);
        Project visualProject = createProject("Visual Orders", workspace);

        projectCodeWorkflowService.create(createCodeWorkflowContainer(), codeProject);

        assertThat(environmentProjectFacade.getProjects(workspace.getId()))
            .extracting(ProjectDTO::id, ProjectDTO::name, ProjectDTO::codeWorkflow)
            .containsExactlyInAnyOrder(
                tuple(codeProject.getId(), "Code Orders", true), tuple(visualProject.getId(), "Visual Orders", false));
    }

    private CodeWorkflowContainer createCodeWorkflowContainer() {
        CodeWorkflowContainer codeWorkflowContainer = new CodeWorkflowContainer(UUID.randomUUID());

        codeWorkflowContainer.setExternalVersion("1");
        codeWorkflowContainer.setLanguage(Language.JAVASCRIPT);
        codeWorkflowContainer.setName("Code Orders");
        codeWorkflowContainer.setWorkflows(new FileEntry("orders.js", "file:///code_workflows/orders.js"));

        return codeWorkflowContainerRepository.save(codeWorkflowContainer);
    }

    private Project createProject(String name, Workspace workspace) {
        Project project = new Project();

        project.setName(name);
        project.setWorkspaceId(workspace.getId());

        return projectService.create(project);
    }

    @EnableAutoConfiguration
    @Import({
        EmbeddedOwnerContributorsTestConfiguration.class, LiquibaseConfiguration.class, ProjectCallback.class,
        Config.EnvironmentProjectJdbcConfiguration.class
    })
    static class Config {

        @Bean
        Encryption encryption() {
            return mock(Encryption.class);
        }

        @Bean
        EnvironmentProjectFacade environmentProjectFacade(
            ProjectCodeWorkflowService projectCodeWorkflowService, ProjectFacade projectFacade,
            ProjectService projectService) {

            return new EnvironmentProjectFacadeImpl(
                projectCodeWorkflowService, mock(ProjectDeploymentService.class), projectFacade,
                mock(ProjectOwnershipService.class), projectService, mock(ProjectWorkflowFacade.class),
                mock(ProjectWorkflowService.class));
        }

        @Bean
        ProjectCodeWorkflowService projectCodeWorkflowService(
            ProjectCodeWorkflowRepository projectCodeWorkflowRepository) {

            return new ProjectCodeWorkflowServiceImpl(projectCodeWorkflowRepository);
        }

        @Bean
        ProjectFacade projectFacade(
            ObjectProvider<ProjectCodeWorkflowInfoSupplier> projectCodeWorkflowInfoSupplierProvider,
            ProjectService projectService) {

            ProjectVisibilityFilter projectVisibilityFilter = mock(ProjectVisibilityFilter.class);

            when(projectVisibilityFilter.filterVisible(any())).thenAnswer(invocation -> invocation.getArgument(0));

            return new ProjectFacadeImpl(
                "EE", new ApplicationProperties(), mock(CategoryService.class), mock(ComponentDefinitionHelper.class),
                mock(PreBuiltTemplateService.class), projectCodeWorkflowInfoSupplierProvider,
                mock(ProjectWorkflowService.class), mock(ProjectDeploymentService.class),
                mock(ProjectOwnershipService.class), projectService, mock(ProjectVersionWorkflowChangeFacade.class),
                projectVisibilityFilter, new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy())),
                mock(ProjectDeploymentFacade.class), mock(ProjectWorkflowFacade.class),
                mock(SharedTemplateFileStorage.class), mock(SharedTemplateService.class), mock(TagService.class),
                mock(WorkflowService.class), mock(WorkflowTestConfigurationService.class),
                mock(WorkflowNodeTestOutputService.class), List.of(), List.of(), List.of());
        }

        @Bean
        ProjectService projectService(ApplicationContext applicationContext, ProjectRepository projectRepository) {
            return new ProjectServiceImpl(
                applicationContext, projectRepository,
                new ResourceVisibilityPolicyRegistry(List.of(new ProjectVisibilityPolicy())));
        }

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class EnvironmentProjectJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            EnvironmentProjectJdbcConfiguration(ObjectMapper objectMapper) {
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return List.of(
                    new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                    new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
            }
        }
    }
}
