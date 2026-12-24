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

import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * @author Ivica Cardic
 */
@Repository
public interface ProjectDeploymentWorkflowRepository extends ListCrudRepository<ProjectDeploymentWorkflow, Long> {

    List<ProjectDeploymentWorkflow> findAllByProjectDeploymentId(long projectDeploymentId);

    List<ProjectDeploymentWorkflow> findAllByProjectDeploymentIdIn(List<Long> projectDeploymentIds);

    List<ProjectDeploymentWorkflow> findAllByWorkflowId(String workflowId);

    @Query("""
            SELECT DISTINCT project_deployment_workflow.* FROM project_deployment_workflow
            JOIN project_deployment_workflow_connection ON project_deployment_workflow.id = project_deployment_workflow_connection.project_deployment_workflow_id
            WHERE project_deployment_workflow_connection.connection_id = :connectionId
        """)
    List<ProjectDeploymentWorkflow> findAllByProjectDeploymentWorkflowConnectionId(Long connectionId);

    Optional<ProjectDeploymentWorkflow>
        findByProjectDeploymentIdAndWorkflowId(long projectDeploymentId, String workflowId);

    @Query("""
            SELECT project_deployment_workflow.* FROM project_deployment_workflow
            JOIN project_workflow deployed_project_workflow
                ON deployed_project_workflow.workflow_id = project_deployment_workflow.workflow_id
            JOIN project_workflow requested_project_workflow
                ON requested_project_workflow.uuid = deployed_project_workflow.uuid
                AND requested_project_workflow.project_id = deployed_project_workflow.project_id
                AND requested_project_workflow.project_version < deployed_project_workflow.project_version
            WHERE project_deployment_workflow.project_deployment_id = :projectDeploymentId
            AND requested_project_workflow.workflow_id = :workflowId
        """)
    Optional<ProjectDeploymentWorkflow> findByProjectDeploymentIdAndWorkflowUuidOfEarlierWorkflowId(
        @Param("projectDeploymentId") long projectDeploymentId, @Param("workflowId") String workflowId);

    @Query("""
            SELECT COUNT(*) connectionCount FROM project_deployment_workflow_connection
            WHERE connection_id = :connectionId
        """)
    Long countByConnectionId(@Param("connectionId") long connectionId);

    @Query("""
            SELECT DISTINCT project_deployment_workflow.id FROM project_deployment_workflow
            JOIN project_deployment_workflow_connection ON project_deployment_workflow.id = project_deployment_workflow_connection.project_deployment_workflow_id
            WHERE project_deployment_workflow_connection.connection_id = :connectionId
        """)
    List<Long> findAllIdsByConnectionId(@Param("connectionId") long connectionId);

    @Query("""
            SELECT DISTINCT project_deployment_workflow.id FROM project_deployment_workflow
            JOIN project_deployment_workflow_connection ON project_deployment_workflow.id = project_deployment_workflow_connection.project_deployment_workflow_id
            WHERE project_deployment_workflow_connection.connection_id IN (:connectionIds)
        """)
    List<Long> findAllIdsByConnectionIdIn(@Param("connectionIds") List<Long> connectionIds);
}
