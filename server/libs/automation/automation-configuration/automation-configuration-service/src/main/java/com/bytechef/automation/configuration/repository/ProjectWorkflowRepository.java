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

import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface ProjectWorkflowRepository extends ListCrudRepository<ProjectWorkflow, Long> {

    int countByProjectIdAndProjectVersion(long projectId, int projectVersion);

    List<ProjectWorkflow> findAllByProjectId(Long projectId);

    List<ProjectWorkflow> findAllByProjectIdAndProjectVersion(Long projectId, int projectVersion);

    List<ProjectWorkflow> findAllByProjectIdAndUuid(Long projectId, UUID uuid);

    List<ProjectWorkflow> findAllByUuid(UUID uuid);

    List<ProjectWorkflow> findAllByProjectIdIn(List<Long> projectIds);

    List<ProjectWorkflow> findAllByWorkflowIdIn(List<String> workflowIds);

    @Query("""
        SELECT project_workflow.workflow_id FROM project_workflow
        JOIN project_version ON project_version.project_id = project_workflow.project_id
        AND project_version.version = project_workflow.project_version
        WHERE project_version.status = 0
        """)
    List<String> findAllDraftWorkflowIds();

    @Query("""
        SELECT pw.* FROM project_workflow pw
        INNER JOIN (
            SELECT uuid, MAX(project_version) AS max_version
            FROM project_workflow
            GROUP BY uuid
        ) latest ON pw.uuid = latest.uuid AND pw.project_version = latest.max_version
        """)
    List<ProjectWorkflow> findAllLatestPerUuid();

    Optional<ProjectWorkflow> findByProjectIdAndProjectVersionAndWorkflowId(
        long projectId, int projectVersion, String workflowId);

    Optional<ProjectWorkflow> findByWorkflowId(String workflowId);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        JOIN project_deployment ON project_deployment.project_id = project_workflow.project_id
        AND project_deployment.project_version = project_workflow.project_version
        WHERE project_workflow.workflow_id = :workflowId
        AND project_deployment.id = :projectDeploymentId
        """)
    Optional<ProjectWorkflow> findByProjectDeploymentIdAndWorkflowId(
        @Param("projectDeploymentId") long projectDeploymentId, @Param("workflowId") String workflowId);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        JOIN project_deployment ON project_deployment.project_id = project_workflow.project_id
        AND project_deployment.project_version = project_workflow.project_version
        WHERE project_workflow.uuid = :uuid
        AND project_deployment.id = :projectDeploymentId
        """)
    Optional<ProjectWorkflow> findByProjectDeploymentIdAndUuid(
        @Param("projectDeploymentId") long projectDeploymentId, @Param("uuid") UUID uuid);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        WHERE project_workflow.project_id = :projectId
        AND project_workflow.project_version = :projectVersion
        AND project_workflow.uuid = :uuid
        """)
    Optional<ProjectWorkflow> findByProjectIdAndProjectVersionAndUuid(
        @Param("projectId") long projectId, @Param("projectVersion") int projectVersion, @Param("uuid") UUID uuid);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        WHERE project_workflow.project_id = :projectId
        AND project_workflow.uuid = :uuid
        ORDER BY project_workflow.project_version DESC
        LIMIT 1
        """)
    Optional<ProjectWorkflow> findLastByProjectIdAndUuid(@Param("projectId") long projectId, @Param("uuid") UUID uuid);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        WHERE project_workflow.uuid = :uuid
        ORDER BY project_workflow.project_version DESC
        LIMIT 1
        """)
    Optional<ProjectWorkflow> findLastByUuid(@Param("uuid") UUID uuid);

    @Query("""
        SELECT project_workflow.* FROM project_workflow
        JOIN project_version ON project_version.project_id = project_workflow.project_id
        AND project_version.version = project_workflow.project_version
        WHERE project_workflow.uuid = :uuid
        AND project_version.status = 1
        ORDER BY project_workflow.project_version DESC
        LIMIT 1
        """)
    Optional<ProjectWorkflow> findLastPublishedByUuid(@Param("uuid") UUID uuid);
}
