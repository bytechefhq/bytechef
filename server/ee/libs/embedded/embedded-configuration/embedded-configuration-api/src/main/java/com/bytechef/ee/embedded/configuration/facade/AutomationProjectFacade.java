/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectCategoryDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectConfigurationReleaseDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectTagDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectVersionDTO;
import com.bytechef.ee.embedded.configuration.dto.AutomationProjectVersionWorkflowDTO;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AutomationProjectFacade {
    long createProject(
        String name, String description, String category, List<String> tags, String permissionExpression);

    String duplicateProjectWorkflow(String workflowUuid);

    long duplicateProject(long projectId);

    Optional<Long> fetchProjectIdByName(String name);

    List<AutomationProjectVersionDTO> getProjectVersions(long projectId);

    VersionWorkflowChange getProjectVersionWorkflowChange(long projectId, int projectVersion, String workflowUuid);

    VersionWorkflowChanges getProjectVersionWorkflowChanges(long projectId, int projectVersion);

    List<AutomationProjectVersionWorkflowDTO> getProjectVersionWorkflows(long projectId, int projectVersion);

    long getProjectWorkflowProjectId(String workflowId);

    List<AutomationProjectCategoryDTO> getCategories();

    List<AutomationProjectTagDTO> getTags();

    String createProjectWorkflow(long projectId, String definition, String permissionExpression);

    void deleteProject(long projectId);

    void deleteProjectWorkflow(String workflowUuid);

    AutomationProjectDTO getProject(long projectId);

    List<AutomationProjectDTO> getProjects();

    /**
     * Lists every automation project, each with the number of its configurations in the environment.
     *
     * @param environmentId the environment whose configurations are counted
     * @return the projects, sorted by name ignoring case
     */
    List<AutomationProjectDTO> getProjects(long environmentId);

    List<AutomationProjectDTO> getPublishedProjects();

    List<AutomationProjectDTO> getPublishedProjects(String externalUserId, Environment environment);

    /**
     * Lists every enabled configuration in the connected user's environment of each published project the connected
     * user may see, whatever the configuration's permission expression says, with the project as that configuration
     * releases it to the connected user. Projects come in name order and each project's configurations in id order.
     *
     * @param externalUserId the connected user's external id
     * @param environment    the connected user's environment
     * @return the project releases, one per configuration
     */
    List<AutomationProjectConfigurationReleaseDTO> getPublishedProjectConfigurations(
        String externalUserId, Environment environment);

    default void publishProject(long projectId) {
        publishProject(projectId, null);
    }

    int publishProject(long projectId, @Nullable String description);

    /**
     * Restores a published project version into the draft: the draft's workflows are replaced by copies of that
     * version's workflows, keeping their workflow UUIDs, and the draft workflows the version lacks are removed.
     *
     * @param projectId      the automation project id
     * @param projectVersion the published version to restore
     */
    void restoreProjectVersion(long projectId, int projectVersion);

    void updateProject(
        long projectId, String name, String description, String category, List<String> tags,
        String permissionExpression);

    void updateProjectWorkflow(String workflowUuid, String label, String description);

    void updateProjectWorkflowMultipleCopiesAllowed(String workflowUuid, boolean multipleCopiesAllowed);

    void updateProjectWorkflowPermissionExpression(String workflowUuid, String permissionExpression);

    void updateProjectWorkflowReferencesAllowed(String workflowUuid, boolean referencesAllowed);
}
