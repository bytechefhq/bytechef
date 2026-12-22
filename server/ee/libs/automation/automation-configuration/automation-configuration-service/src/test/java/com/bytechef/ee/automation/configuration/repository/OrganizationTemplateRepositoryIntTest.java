/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.domain.Workspace;
import com.bytechef.automation.configuration.repository.ProjectRepository;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.ee.automation.configuration.config.EmbeddedOwnerContributorsTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = OrganizationTemplateRepositoryIntTest.Config.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
class OrganizationTemplateRepositoryIntTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrganizationTemplateRepository organizationTemplateRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private WorkspaceRepository workspaceRepository;

    private long projectId;

    @BeforeEach
    void beforeEach() {
        organizationTemplateRepository.deleteAll();

        projectId = createProject();
    }

    @Test
    void testSaveAndFindByUuid() {
        UUID uuid = UUID.randomUUID();
        UUID sourceWorkflowUuid = UUID.randomUUID();
        Instant snapshotDate = Instant.parse("2026-12-17T10:15:30Z");
        FileEntry template = new FileEntry("template.zip", "file://organization_templates/template.zip");

        OrganizationTemplate savedOrganizationTemplate = organizationTemplateRepository.save(
            OrganizationTemplate.builder()
                .uuid(uuid)
                .type(TemplateType.WORKFLOW)
                .name("Lead routing")
                .description("Routes leads")
                .categories(List.of("Sales"))
                .sourceProjectId(projectId)
                .sourceWorkflowUuid(sourceWorkflowUuid)
                .sourceProjectVersion(3)
                .snapshotDate(snapshotDate)
                .componentNames(List.of("slack", "hubspot"))
                .workflowCount(1)
                .template(template)
                .build());

        OrganizationTemplate organizationTemplate = organizationTemplateRepository.findByUuid(uuid)
            .orElseThrow();

        assertThat(organizationTemplate.getId()).isEqualTo(savedOrganizationTemplate.getId());
        assertThat(organizationTemplate.getUuid()).isEqualTo(uuid);
        assertThat(organizationTemplate.getType()).isEqualTo(TemplateType.WORKFLOW);
        assertThat(organizationTemplate.getName()).isEqualTo("Lead routing");
        assertThat(organizationTemplate.getDescription()).isEqualTo("Routes leads");
        assertThat(organizationTemplate.getCategories()).containsExactly("Sales");
        assertThat(organizationTemplate.getSourceProjectId()).isEqualTo(projectId);
        assertThat(organizationTemplate.getSourceWorkflowUuid()).isEqualTo(sourceWorkflowUuid);
        assertThat(organizationTemplate.getSourceProjectVersion()).isEqualTo(3);
        assertThat(organizationTemplate.getSnapshotDate()).isEqualTo(snapshotDate);
        assertThat(organizationTemplate.getComponentNames()).containsExactly("slack", "hubspot");
        assertThat(organizationTemplate.getWorkflowCount()).isEqualTo(1);
        assertThat(organizationTemplate.getTemplate()).isEqualTo(template);
        assertThat(organizationTemplate.getCreatedBy()).isEqualTo("system");
        assertThat(organizationTemplate.getCreatedDate()).isNotNull();
        assertThat(organizationTemplate.getLastModifiedBy()).isEqualTo("system");
        assertThat(organizationTemplate.getLastModifiedDate()).isNotNull();
        assertThat(organizationTemplate.getVersion()).isEqualTo(1);

        assertThat(organizationTemplateRepository.findByUuid(UUID.randomUUID())).isEmpty();
    }

    @Test
    void testUpdate() {
        OrganizationTemplate organizationTemplate = saveProjectTemplate(projectId, "Before");

        organizationTemplate.setName("After");
        organizationTemplate.setCategories(List.of("Support"));

        organizationTemplateRepository.save(organizationTemplate);

        OrganizationTemplate updatedOrganizationTemplate = organizationTemplateRepository
            .findByUuid(organizationTemplate.getUuid())
            .orElseThrow();

        assertThat(updatedOrganizationTemplate.getName()).isEqualTo("After");
        assertThat(updatedOrganizationTemplate.getCategories()).containsExactly("Support");
        assertThat(updatedOrganizationTemplate.getVersion()).isEqualTo(2);
    }

    @Test
    void testListColumnsRoundTrip() {
        List<String> categories = List.of("Sales, \"EMEA\"", "It's", "HR");
        List<String> componentNames = List.of("a,b", "c\"d");

        OrganizationTemplate organizationTemplate = createProjectTemplate(projectId, "Lists");

        organizationTemplate.setCategories(categories);
        organizationTemplate.setComponentNames(componentNames);

        organizationTemplate = organizationTemplateRepository.save(organizationTemplate);

        OrganizationTemplate filledOrganizationTemplate = getOrganizationTemplate(organizationTemplate);

        assertThat(filledOrganizationTemplate.getCategories()).isEqualTo(categories);
        assertThat(filledOrganizationTemplate.getComponentNames()).isEqualTo(componentNames);

        organizationTemplate.setCategories(List.of());
        organizationTemplate.setComponentNames(List.of());

        organizationTemplate = organizationTemplateRepository.save(organizationTemplate);

        OrganizationTemplate emptyOrganizationTemplate = getOrganizationTemplate(organizationTemplate);

        assertThat(emptyOrganizationTemplate.getCategories()).isEmpty();
        assertThat(emptyOrganizationTemplate.getComponentNames()).isEmpty();
        assertThat(
            jdbcTemplate.queryForMap(
                "SELECT categories, component_names FROM organization_template WHERE id = ?",
                organizationTemplate.getId()))
                    .containsEntry("categories", "[]")
                    .containsEntry("component_names", "[]");
    }

    @Test
    void testFindBySource() {
        UUID sourceWorkflowUuid = UUID.randomUUID();

        OrganizationTemplate projectTemplate = saveProjectTemplate(projectId, "Project");
        OrganizationTemplate workflowTemplate = saveWorkflowTemplate(projectId, sourceWorkflowUuid, "Workflow");

        assertThat(
            organizationTemplateRepository.findByTypeAndSourceProjectId(TemplateType.PROJECT.name(), projectId))
                .contains(projectTemplate);
        assertThat(
            organizationTemplateRepository.findByTypeAndSourceProjectId(TemplateType.PROJECT.name(), projectId + 1))
                .isEmpty();
        assertThat(
            organizationTemplateRepository.findByTypeAndSourceProjectIdAndSourceWorkflowUuid(
                TemplateType.WORKFLOW.name(), projectId, sourceWorkflowUuid))
                    .contains(workflowTemplate);
        assertThat(
            organizationTemplateRepository.findByTypeAndSourceProjectIdAndSourceWorkflowUuid(
                TemplateType.WORKFLOW.name(), projectId, UUID.randomUUID()))
                    .isEmpty();
    }

    @Test
    void testFindAllByTypeOrderByName() {
        saveProjectTemplate(projectId, "Zebra");
        saveProjectTemplate(createProject(), "Alpha");
        saveWorkflowTemplate(projectId, UUID.randomUUID(), "Middle");

        assertThat(organizationTemplateRepository.findAllByTypeOrderByName(TemplateType.PROJECT.name()))
            .extracting(OrganizationTemplate::getName)
            .containsExactly("Alpha", "Zebra");
        assertThat(organizationTemplateRepository.findAllByTypeOrderByName(TemplateType.WORKFLOW.name()))
            .extracting(OrganizationTemplate::getName)
            .containsExactly("Middle");
    }

    @Test
    void testDuplicateProjectSourceRejected() {
        saveProjectTemplate(projectId, "First");

        assertThatThrownBy(() -> saveProjectTemplate(projectId, "Second"))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasStackTraceContaining("uk_organization_template_project");
    }

    @Test
    void testDuplicateWorkflowSourceRejected() {
        UUID sourceWorkflowUuid = UUID.randomUUID();

        saveWorkflowTemplate(projectId, sourceWorkflowUuid, "First");

        assertThatThrownBy(() -> saveWorkflowTemplate(projectId, sourceWorkflowUuid, "Second"))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasStackTraceContaining("uk_organization_template_workflow");
    }

    @Test
    void testTemplatesOfTheSameProjectCoexist() {
        saveProjectTemplate(projectId, "Project");
        saveWorkflowTemplate(projectId, UUID.randomUUID(), "First workflow");
        saveWorkflowTemplate(projectId, UUID.randomUUID(), "Second workflow");

        assertThat(organizationTemplateRepository.findAll()).hasSize(3);
    }

    @Test
    void testDeletingSourceProjectNullsSource() {
        UUID sourceWorkflowUuid = UUID.randomUUID();

        OrganizationTemplate projectTemplate = saveProjectTemplate(projectId, "Project");
        OrganizationTemplate workflowTemplate = saveWorkflowTemplate(projectId, sourceWorkflowUuid, "Workflow");

        projectRepository.deleteById(projectId);

        assertThat(getOrganizationTemplate(projectTemplate).getSourceProjectId()).isNull();

        OrganizationTemplate orphanedWorkflowTemplate = getOrganizationTemplate(workflowTemplate);

        assertThat(orphanedWorkflowTemplate.getSourceProjectId()).isNull();
        assertThat(orphanedWorkflowTemplate.getSourceWorkflowUuid()).isEqualTo(sourceWorkflowUuid);
    }

    @Test
    void testTwoOrphanedTemplatesDoNotCollide() {
        long secondProjectId = createProject();
        UUID sourceWorkflowUuid = UUID.randomUUID();

        saveProjectTemplate(projectId, "First project");
        saveProjectTemplate(secondProjectId, "Second project");
        saveWorkflowTemplate(projectId, sourceWorkflowUuid, "First workflow");
        saveWorkflowTemplate(secondProjectId, sourceWorkflowUuid, "Second workflow");

        projectRepository.deleteById(projectId);
        projectRepository.deleteById(secondProjectId);

        assertThat(organizationTemplateRepository.findAll())
            .hasSize(4)
            .allSatisfy(organizationTemplate -> assertThat(organizationTemplate.getSourceProjectId()).isNull());
    }

    private long createProject() {
        Workspace workspace = workspaceRepository.save(new Workspace("Workspace " + UUID.randomUUID()));

        Project project = new Project();

        project.setName("Project " + UUID.randomUUID());
        project.setWorkspaceId(workspace.getId());

        project = projectRepository.save(project);

        return project.getId();
    }

    private static OrganizationTemplate createProjectTemplate(long sourceProjectId, String name) {
        return OrganizationTemplate.builder()
            .uuid(UUID.randomUUID())
            .type(TemplateType.PROJECT)
            .name(name)
            .description("")
            .sourceProjectId(sourceProjectId)
            .sourceProjectVersion(1)
            .snapshotDate(Instant.parse("2026-12-17T10:15:30Z"))
            .workflowCount(2)
            .template(new FileEntry("template.zip", "file://organization_templates/template.zip"))
            .build();
    }

    private OrganizationTemplate getOrganizationTemplate(OrganizationTemplate organizationTemplate) {
        return organizationTemplateRepository.findById(organizationTemplate.getId())
            .orElseThrow();
    }

    private OrganizationTemplate saveProjectTemplate(long sourceProjectId, String name) {
        return organizationTemplateRepository.save(createProjectTemplate(sourceProjectId, name));
    }

    private OrganizationTemplate saveWorkflowTemplate(long sourceProjectId, UUID sourceWorkflowUuid, String name) {
        OrganizationTemplate organizationTemplate = createProjectTemplate(sourceProjectId, name);

        organizationTemplate.setType(TemplateType.WORKFLOW);
        organizationTemplate.setSourceWorkflowUuid(sourceWorkflowUuid);
        organizationTemplate.setWorkflowCount(1);

        return organizationTemplateRepository.save(organizationTemplate);
    }

    @EnableAutoConfiguration
    @Import({
        EmbeddedOwnerContributorsTestConfiguration.class, LiquibaseConfiguration.class, ProjectCallback.class,
        OrganizationTemplateRepositoryIntTest.Config.OrganizationTemplateRepositoryIntTestJdbcConfiguration.class
    })
    @SpringBootConfiguration
    static class Config {

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class OrganizationTemplateRepositoryIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            OrganizationTemplateRepositoryIntTestJdbcConfiguration(ObjectMapper objectMapper) {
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
