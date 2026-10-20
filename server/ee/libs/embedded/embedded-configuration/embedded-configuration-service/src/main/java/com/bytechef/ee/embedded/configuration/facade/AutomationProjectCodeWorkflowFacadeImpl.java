/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowDraftFacade;
import com.bytechef.ee.automation.configuration.service.ProjectCodeWorkflowService;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowSourceDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCodeWorkflowStateDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.exception.CodeWorkflowErrorType;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.ee.platform.codeworkflow.loader.automation.ProjectHandlerLoader;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.workflow.definition.TriggerDefinition;
import com.bytechef.workflow.definition.WorkflowDefinition;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AutomationProjectCodeWorkflowFacadeImpl implements AutomationProjectCodeWorkflowFacade {

    private static final Logger log = LoggerFactory.getLogger(AutomationProjectCodeWorkflowFacadeImpl.class);

    private final AutomationProjectConfigurationFacade automationProjectConfigurationFacade;
    private final AutomationProjectFacade automationProjectFacade;
    private final CacheManager cacheManager;
    private final CodeWorkflowContainerService codeWorkflowContainerService;
    private final CodeWorkflowFileStorage codeWorkflowFileStorage;
    private final boolean javaEnabled;
    private final ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade;
    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AutomationProjectCodeWorkflowFacadeImpl(
        ApplicationProperties applicationProperties,
        AutomationProjectConfigurationFacade automationProjectConfigurationFacade,
        AutomationProjectFacade automationProjectFacade, CacheManager cacheManager,
        CodeWorkflowContainerService codeWorkflowContainerService,
        CodeWorkflowFileStorage codeWorkflowFileStorage,
        ProjectCodeWorkflowDraftFacade projectCodeWorkflowDraftFacade,
        ProjectCodeWorkflowService projectCodeWorkflowService, ProjectService projectService) {

        this.automationProjectConfigurationFacade = automationProjectConfigurationFacade;
        this.automationProjectFacade = automationProjectFacade;
        this.cacheManager = cacheManager;
        this.codeWorkflowContainerService = codeWorkflowContainerService;
        this.codeWorkflowFileStorage = codeWorkflowFileStorage;
        ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow codeWorkflow = workflow.getCodeWorkflow();

        ApplicationProperties.Workflow.CodeWorkflow.Java java = codeWorkflow.getJava();

        this.javaEnabled = java.isEnabled();
        this.projectCodeWorkflowDraftFacade = projectCodeWorkflowDraftFacade;
        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.projectService = projectService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<AutomationProjectDTO> getPublishedProjects() {
        return automationProjectFacade.getPublishedProjects();
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<String> save(byte[] bytes, Language language, Environment environment, boolean release) {
        if (language == Language.RUBY) {
            throw new ConfigurationException(
                "Uploading of Ruby code workflows is temporarily disabled",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }

        if (!javaEnabled && language == Language.JAVA) {
            throw new ConfigurationException(
                "Uploading of Java code workflows is disabled",
                CodeWorkflowErrorType.JAVA_CODE_WORKFLOW_UPLOAD_DISABLED);
        }

        ProjectDefinition projectDefinition;

        try {
            projectDefinition = loadProjectDefinition(language, bytes);
        } catch (RuntimeException exception) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + exception.getMessage(),
                CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        long projectId = automationProjectFacade.fetchProjectIdByName(projectDefinition.getName())
            .orElseGet(() -> automationProjectFacade.createProject(
                projectDefinition.getName(), projectDefinition.getDescription()
                    .orElse(null),
                null, List.of(), null));

        Project project = projectService.getProject(projectId);

        projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);

        automationProjectFacade.publishProject(projectId, null);

        if (release) {
            releaseToEnvironment(projectId, environment);
        }

        List<String> warnings = new ArrayList<>();

        for (WorkflowDefinition workflowDefinition : projectDefinition.getWorkflows()) {
            warnIfNotPubliclyInvocable(projectDefinition.getName(), workflowDefinition, warnings);
        }

        return warnings;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public long createEmptyCodeWorkflow(
        String name, Language language, @Nullable String description, @Nullable String category,
        @Nullable List<String> tags, @Nullable String permissionExpression) {

        validateName(name);
        validateEditableLanguage(language);

        if (automationProjectFacade.fetchProjectIdByName(name)
            .isPresent()) {

            throw new ConfigurationException(
                "A catalog project named '" + name + "' already exists",
                CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }

        byte[] bytes = readTemplate(language).replace("__NAME__", name)
            .getBytes(StandardCharsets.UTF_8);

        ProjectDefinition projectDefinition = loadProjectDefinition(language, bytes);

        long projectId = automationProjectFacade.createProject(
            name,
            description == null || description.isBlank() ? projectDefinition.getDescription()
                .orElse(null) : description,
            category, tags == null ? List.of() : tags, permissionExpression);

        projectCodeWorkflowDraftFacade.saveDraft(
            projectService.getProject(projectId), projectDefinition, bytes, language);

        return projectId;
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public AutomationProjectCodeWorkflowSourceDTO getCodeWorkflowSource(long automationProjectId) {
        CodeWorkflowContainer codeWorkflowContainer = getEditableCodeWorkflowContainer(automationProjectId);

        return new AutomationProjectCodeWorkflowSourceDTO(
            codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows()),
            codeWorkflowContainer.getLanguage());
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Optional<AutomationProjectCodeWorkflowStateDTO> getCodeWorkflowState(
        long automationProjectId) {

        Project project = projectService.getProject(automationProjectId);

        return projectCodeWorkflowService.fetchProjectCodeWorkflow(automationProjectId)
            .map(projectCodeWorkflow -> {
                CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
                    projectCodeWorkflow.getCodeWorkflowContainerId());

                return new AutomationProjectCodeWorkflowStateDTO(
                    codeWorkflowContainer.getLanguage(),
                    projectCodeWorkflow.getProjectVersion() == project.getLastProjectVersion());
            });
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void updateCodeWorkflowSource(long automationProjectId, String content) {
        CodeWorkflowContainer codeWorkflowContainer = getEditableCodeWorkflowContainer(automationProjectId);

        Language language = codeWorkflowContainer.getLanguage();
        byte[] bytes = content.getBytes(StandardCharsets.UTF_8);

        ProjectDefinition projectDefinition;

        try {
            projectDefinition = loadProjectDefinition(language, bytes);
        } catch (RuntimeException exception) {
            throw new ConfigurationException(
                "Failed to load code workflow source: " + exception.getMessage(),
                CodeWorkflowErrorType.SOURCE_LOAD_FAILED);
        }

        Project project = projectService.getProject(automationProjectId);

        if (!Objects.equals(projectDefinition.getName(), project.getName())) {
            project = renameProject(project, projectDefinition.getName());
        }

        projectCodeWorkflowDraftFacade.saveDraft(project, projectDefinition, bytes, language);
    }

    private void releaseToEnvironment(long projectId, Environment environment) {
        Project project = projectService.getProject(projectId);

        ProjectVersion lastPublishedProjectVersion = project.getLastPublishedProjectVersion();

        int projectVersion = Objects.requireNonNull(lastPublishedProjectVersion)
            .getVersion();

        List<AutomationProjectConfigurationDTO> environmentConfigurations =
            automationProjectConfigurationFacade.getConfigurations(projectId)
                .stream()
                .filter(configuration -> configuration.environmentId() == environment.ordinal())
                .toList();

        if (environmentConfigurations.isEmpty()) {
            automationProjectConfigurationFacade.createConfiguration(
                projectId, environment.ordinal(), environment.name(), null, projectVersion, true, true);

            return;
        }

        for (AutomationProjectConfigurationDTO environmentConfiguration : environmentConfigurations) {
            automationProjectConfigurationFacade.updateConfiguration(
                environmentConfiguration.id(), environmentConfiguration.name(),
                environmentConfiguration.permissionExpression(), projectVersion, environmentConfiguration.enabled(),
                environmentConfiguration.automationHubVisible());
        }
    }

    private CodeWorkflowContainer getEditableCodeWorkflowContainer(long automationProjectId) {
        automationProjectFacade.getProject(automationProjectId);

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflowService
            .fetchProjectCodeWorkflow(automationProjectId)
            .orElseThrow(() -> new ConfigurationException(
                "Catalog project " + automationProjectId + " is not a code project",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED));

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        validateEditableLanguage(codeWorkflowContainer.getLanguage());

        return codeWorkflowContainer;
    }

    private static void validateEditableLanguage(Language language) {
        if (language != Language.JAVASCRIPT && language != Language.PYTHON) {
            throw new ConfigurationException(
                "Only JavaScript and Python code projects can be created and edited in the app",
                CodeWorkflowErrorType.LANGUAGE_NOT_SUPPORTED);
        }
    }

    private Project renameProject(Project project, String name) {
        validateName(name);

        Long projectId = project.getId();

        boolean nameTaken = automationProjectFacade.fetchProjectIdByName(name)
            .filter(existingProjectId -> !Objects.equals(existingProjectId, projectId))
            .isPresent();

        if (nameTaken) {
            throw new ConfigurationException(
                "A catalog project named '" + name + "' already exists",
                CodeWorkflowErrorType.CODE_WORKFLOW_ALREADY_EXISTS);
        }

        project.setName(name);

        return projectService.update(project);
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.startsWith("__EMBEDDED") || name.indexOf('"') >= 0 ||
            name.indexOf('\\') >= 0 || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {

            throw new ConfigurationException(
                "Invalid code project name: must not be blank, start with '__EMBEDDED', or contain quotes, " +
                    "backslashes, or newlines",
                CodeWorkflowErrorType.INVALID_CODE_WORKFLOW_NAME);
        }
    }

    private static String readTemplate(Language language) {
        String resource = "automation-project-code-workflow-templates/starter." + language.getExtension();

        try (InputStream inputStream = AutomationProjectCodeWorkflowFacadeImpl.class.getClassLoader()
            .getResourceAsStream(resource)) {

            if (inputStream == null) {
                throw new IllegalStateException("Missing starter template: " + resource);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private void warnIfNotPubliclyInvocable(
        String projectName, WorkflowDefinition workflowDefinition, List<String> warnings) {

        List<? extends TriggerDefinition> triggerDefinitions = workflowDefinition.getTriggers()
            .orElseGet(List::of);

        boolean startable = triggerDefinitions.stream()
            .anyMatch(AutomationProjectCodeWorkflowFacadeImpl::isStartableTrigger);

        if (!startable) {
            String warning = ("Workflow '%s' in deployed automation code workflow project '%s' has no trigger that "
                + "can start it; add a request, app-event, or component trigger")
                    .formatted(workflowDefinition.getName(), projectName);

            log.warn(warning);

            warnings.add(warning);
        }
    }

    private static boolean isStartableTrigger(TriggerDefinition triggerDefinition) {
        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(triggerDefinition.getType());

        return !Objects.equals(workflowNodeType.name(), "manual");
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private ProjectDefinition loadProjectDefinition(Language language, byte[] bytes) {
        try {
            Path path = Files.createTempFile("embedded_automation_code_workflow", language.getExtension());

            Files.write(path, bytes);

            URI uri = path.toUri();

            try {
                ProjectHandler projectHandler = ProjectHandlerLoader.loadProjectHandler(
                    uri.toURL(), language, uri + UUID.randomUUID()
                        .toString(),
                    cacheManager);

                return projectHandler.getDefinition();
            } finally {
                Files.delete(path);
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}
