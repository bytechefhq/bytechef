/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.ee.automation.configuration.dto.CodeWorkflowSourceDTO;
import com.bytechef.ee.platform.codeworkflow.configuration.domain.CodeWorkflowContainer.Language;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ProjectCodeWorkflowFacade {

    Project createEmptyCodeWorkflow(long workspaceId, String name, Language language);

    Project createEmptyCodeWorkflow(
        long workspaceId, String name, Language language, @Nullable String description, @Nullable Long categoryId,
        @Nullable List<String> tags);

    Optional<Language> fetchCodeWorkflowLanguage(long projectId);

    List<Project> getCodeWorkflowProjects();

    CodeWorkflowSourceDTO getCodeWorkflowSource(long projectId);

    void save(long workspaceId, byte[] bytes, Language language);

    void save(long workspaceId, byte[] bytes, Language language, ProjectPublishOptions options);

    void save(long workspaceId, byte[] bytes, Language language, Environment environment, boolean enable);

    void save(
        long workspaceId, byte[] bytes, Language language, Environment environment, boolean enable,
        ProjectPublishOptions options);

    int updateCodeWorkflowSource(long projectId, String content, @Nullable Integer version);

    void deployCodeWorkflowSource(long projectId, Language language, String content);

    void renameCodeWorkflowSource(long projectId);

    void restoreCodeWorkflowSource(long projectId, int projectVersion);
}
