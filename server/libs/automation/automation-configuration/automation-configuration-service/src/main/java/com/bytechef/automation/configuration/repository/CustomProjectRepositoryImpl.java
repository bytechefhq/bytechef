/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.configuration.repository;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.ownership.ProjectDeploymentOwner;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.automation.configuration.service.ProjectOwnershipService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * @author Ivica Cardic
 */
public class CustomProjectRepositoryImpl implements CustomProjectRepository {

    private final JdbcClient jdbcClient;
    private final ProjectOwnershipService projectOwnershipService;

    public CustomProjectRepositoryImpl(JdbcClient jdbcClient, ProjectOwnershipService projectOwnershipService) {
        this.jdbcClient = jdbcClient;
        this.projectOwnershipService = projectOwnershipService;
    }

    @Override
    public List<Project> findAllProjects(
        Boolean apiCollections, Long categoryId, Boolean projectDeployments,
        Set<Long> projectIdsWithDeployableContent, Long tagId, Integer status, Long workspaceId) {

        List<Object> arguments = new ArrayList<>();
        String query = "SELECT DISTINCT project.*, LOWER(project.name) AS lower_name FROM project ";

        if (apiCollections != null || status != null) {
            query += "JOIN project_version ON project.id = project_version.project_id ";
        }

        if (apiCollections != null) {
            query += """
                LEFT JOIN project_workflow ON project.id = project_workflow.project_id
                LEFT JOIN workflow ON project_workflow.workflow_id = workflow.id
                """;
        }

        if (projectDeployments != null && projectDeployments) {
            query += "JOIN project_deployment ON project.id = project_deployment.project_id ";
        }

        if (tagId != null) {
            query += "JOIN project_tag ON project.id = project_tag.project_id ";
        }

        query += "WHERE " + projectOwnershipService.getExcludeProjectsCondition(
            EnumSet.allOf(ProjectOwner.class), "project.id") + " ";

        if (apiCollections != null) {
            if (apiCollections) {
                query += "AND workflow.definition LIKE '%newApiRequest%' ";
            } else {
                query += "AND (project_workflow.id IS NULL OR workflow.definition NOT LIKE '%newApiRequest%'";

                if (!projectIdsWithDeployableContent.isEmpty()) {
                    arguments.addAll(projectIdsWithDeployableContent);

                    String placeholders = String.join(
                        ", ", Collections.nCopies(projectIdsWithDeployableContent.size(), "?"));

                    query += " OR (project.id IN (" + placeholders + ")";

                    if (projectDeployments != null && projectDeployments) {
                        query += " AND " + projectOwnershipService.getExcludeProjectDeploymentsCondition(
                            EnumSet.allOf(ProjectDeploymentOwner.class), "project_deployment.id");
                    }

                    query += ")";
                }

                query += ") ";
            }
        }

        if (projectDeployments != null && !projectDeployments) {
            query += "AND project.id NOT IN (SELECT project_deployment.project_id FROM project_deployment) ";
        }

        List<String> filters = new ArrayList<>();

        if (workspaceId != null) {
            arguments.add(workspaceId);

            filters.add("workspace_id = ?");
        }

        if (categoryId != null) {
            arguments.add(categoryId);

            filters.add("category_id = ?");
        }

        if (tagId != null) {
            arguments.add(tagId);

            filters.add("tag_id = ?");
        }

        if (status != null) {
            arguments.add(status);

            filters.add("project_version.status = ?");
        }

        for (String filter : filters) {
            query += "AND " + filter + " ";
        }

        query += "ORDER BY lower_name ASC";

        List<Project> projects = jdbcClient.sql(query)
            .params(arguments)
            .query(Project.class)
            .list();

        for (Project project : projects) {
            project.setTagIds(
                jdbcClient
                    .sql(
                        "SELECT project_tag.tag_id FROM project_tag WHERE project_id = ?")
                    .param(project.getId())
                    .query(Long.class)
                    .list());

            project.setProjectVersions(
                jdbcClient
                    .sql(
                        "SELECT project_version.version, project_version.status, project_version.published_date, project_version.description FROM project_version WHERE project_id = ?")
                    .param(project.getId())
                    .query(ProjectVersion.class)
                    .list()
                    .stream()
                    .map(projectVersion -> new com.bytechef.automation.configuration.domain.ProjectVersion(
                        projectVersion.version, projectVersion.status, projectVersion.publishedDate,
                        projectVersion.description))
                    .toList());
        }

        return projects;
    }

    @Override
    public List<Long> findProjectIdsByNameIgnoreCaseExcludingOwned(String name, long workspaceId) {
        String query = "SELECT project.id FROM project WHERE LOWER(project.name) = LOWER(?) AND " +
            "project.workspace_id = ? AND " +
            projectOwnershipService.getExcludeProjectsCondition(EnumSet.allOf(ProjectOwner.class), "project.id");

        return jdbcClient.sql(query)
            .param(name)
            .param(workspaceId)
            .query(Long.class)
            .list();
    }

    @Override
    public List<Long> findProjectIdsByWorkspaceIdExcludingOwned(long workspaceId, Set<ProjectOwner> projectOwners) {
        String query = "SELECT project.id FROM project WHERE project.workspace_id = ? AND " +
            projectOwnershipService.getExcludeProjectsCondition(projectOwners, "project.id");

        return jdbcClient.sql(query)
            .param(workspaceId)
            .query(Long.class)
            .list();
    }

    private record ProjectVersion(int version, int status, Instant publishedDate, String description) {
    }
}
