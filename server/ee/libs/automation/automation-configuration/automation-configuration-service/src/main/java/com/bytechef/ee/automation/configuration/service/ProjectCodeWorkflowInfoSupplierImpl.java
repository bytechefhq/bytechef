/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.service.ProjectCodeWorkflowInfoSupplier;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.configuration.service.ProjectWorkflowService;
import com.bytechef.ee.automation.configuration.domain.ProjectCodeWorkflow;
import com.bytechef.ee.automation.configuration.facade.ProjectCodeWorkflowFacade;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.ee.platform.codeworkflow.configuration.service.CodeWorkflowContainerService;
import com.bytechef.ee.platform.codeworkflow.file.storage.CodeWorkflowFileStorage;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectCodeWorkflowInfoSupplierImpl implements ProjectCodeWorkflowInfoSupplier {

    private final CodeWorkflowContainerService codeWorkflowContainerService;
    private final CodeWorkflowFileStorage codeWorkflowFileStorage;
    private final ProjectCodeWorkflowFacade projectCodeWorkflowFacade;
    private final ProjectCodeWorkflowService projectCodeWorkflowService;
    private final ProjectService projectService;
    private final ProjectWorkflowService projectWorkflowService;

    @SuppressFBWarnings("EI")
    public ProjectCodeWorkflowInfoSupplierImpl(
        CodeWorkflowContainerService codeWorkflowContainerService, CodeWorkflowFileStorage codeWorkflowFileStorage,
        ProjectCodeWorkflowFacade projectCodeWorkflowFacade,
        ProjectCodeWorkflowService projectCodeWorkflowService, ProjectService projectService,
        ProjectWorkflowService projectWorkflowService) {

        this.codeWorkflowContainerService = codeWorkflowContainerService;
        this.codeWorkflowFileStorage = codeWorkflowFileStorage;
        this.projectCodeWorkflowFacade = projectCodeWorkflowFacade;
        this.projectCodeWorkflowService = projectCodeWorkflowService;
        this.projectService = projectService;
        this.projectWorkflowService = projectWorkflowService;
    }

    @Override
    public boolean containsWorkflowOutsideCodeWorkflowSource(
        long projectId, int projectVersion, Collection<String> workflowUuids) {

        ProjectCodeWorkflow projectCodeWorkflow = projectCodeWorkflowService
            .fetchPublishedProjectCodeWorkflow(projectId, projectVersion + 1)
            .orElse(null);

        if (projectCodeWorkflow == null) {
            return !workflowUuids.isEmpty();
        }

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        Map<String, String> workflowNameIds = codeWorkflowContainer.getWorkflowNameIds();

        Set<String> codeWorkflowIds = Set.copyOf(workflowNameIds.values());

        Project project = projectService.getProject(projectId);

        Optional<ProjectVersion> sourceProjectVersion = project.fetchProjectVersion(
            projectCodeWorkflow.getProjectVersion());

        if (sourceProjectVersion.isEmpty()) {
            return workflowUuids.size() > codeWorkflowIds.size();
        }

        Set<String> codeWorkflowUuids = projectWorkflowService.getProjectWorkflows(projectId)
            .stream()
            .filter(projectWorkflow -> codeWorkflowIds.contains(projectWorkflow.getWorkflowId()))
            .map(ProjectWorkflow::getUuidAsString)
            .collect(Collectors.toSet());

        return !codeWorkflowUuids.containsAll(workflowUuids);
    }

    @Override
    public Optional<CodeWorkflowInfo> fetchCodeWorkflowInfo(long projectId) {
        ProjectCodeWorkflow projectCodeWorkflow;

        try {
            projectCodeWorkflow = projectCodeWorkflowService.getProjectCodeWorkflow(projectId);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        return Optional.of(new CodeWorkflowInfo(codeWorkflowContainer.getLanguage()
            .name()));
    }

    @Override
    public List<Long> getCodeWorkflowProjectIds() {
        return projectCodeWorkflowService.getCodeWorkflowProjectIds();
    }

    @Override
    public Optional<CodeWorkflowSource> fetchCodeWorkflowSource(long projectId) {
        ProjectCodeWorkflow projectCodeWorkflow;

        try {
            projectCodeWorkflow = projectCodeWorkflowService.getProjectCodeWorkflow(projectId);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        return toCodeWorkflowSource(projectCodeWorkflow);
    }

    @Override
    public Optional<CodeWorkflowSource> fetchCodeWorkflowSource(long projectId, int projectVersion) {
        return projectCodeWorkflowService.fetchPublishedProjectCodeWorkflow(projectId, projectVersion + 1)
            .flatMap(this::toCodeWorkflowSource);
    }

    @Override
    public void deployCodeWorkflowSource(long projectId, String language, String source) {
        projectCodeWorkflowFacade.deployCodeWorkflowSource(projectId, Language.valueOf(language), source);
    }

    @Override
    public void renameCodeWorkflowSource(long projectId) {
        projectCodeWorkflowFacade.renameCodeWorkflowSource(projectId);
    }

    @Override
    public void restoreCodeWorkflowSource(long projectId, int projectVersion) {
        projectCodeWorkflowFacade.restoreCodeWorkflowSource(projectId, projectVersion);
    }

    @Override
    public Map<Long, String> getCodeWorkflowLanguages() {
        Map<Long, String> languages = new HashMap<>();

        for (Long projectId : projectCodeWorkflowService.getCodeWorkflowProjectIds()) {
            fetchCodeWorkflowInfo(projectId)
                .ifPresent(codeWorkflowInfo -> languages.put(projectId, codeWorkflowInfo.language()));
        }

        return languages;
    }

    private Optional<CodeWorkflowSource> toCodeWorkflowSource(ProjectCodeWorkflow projectCodeWorkflow) {
        CodeWorkflowContainer codeWorkflowContainer = codeWorkflowContainerService.getCodeWorkflowContainer(
            projectCodeWorkflow.getCodeWorkflowContainerId());

        Language language = codeWorkflowContainer.getLanguage();

        if (language == Language.JAVA) {
            return Optional.empty();
        }

        return Optional.of(
            new CodeWorkflowSource(
                language.name(),
                codeWorkflowFileStorage.readCodeWorkflowFileContent(codeWorkflowContainer.getWorkflows())));
    }
}
