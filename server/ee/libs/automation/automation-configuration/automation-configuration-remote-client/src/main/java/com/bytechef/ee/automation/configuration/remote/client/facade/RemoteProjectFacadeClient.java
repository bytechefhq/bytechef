/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.facade;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectVersion.Status;
import com.bytechef.automation.configuration.dto.ProjectDTO;
import com.bytechef.automation.configuration.dto.ProjectPublishResultDTO;
import com.bytechef.automation.configuration.dto.ProjectTemplateDTO;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedProjectDTO;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.listener.ProjectPublishOptions;
import com.bytechef.automation.configuration.ownership.ProjectOwner;
import com.bytechef.ee.automation.configuration.remote.grpc.AutomationConfigurationProtoMapper;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.IdRequest;
import com.bytechef.ee.automation.configuration.remote.grpc.proto.ProjectFacadeRemoteServiceGrpc;
import com.bytechef.ee.remote.grpc.GrpcChannels;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteProjectFacadeClient implements ProjectFacade {

    private static final String CONFIGURATION_APP = "configuration-app";

    private final AutomationConfigurationProtoMapper automationConfigurationProtoMapper;
    private final GrpcChannels grpcChannels;

    public RemoteProjectFacadeClient(GrpcChannels grpcChannels, ObjectMapper objectMapper) {
        this.automationConfigurationProtoMapper = new AutomationConfigurationProtoMapper(objectMapper);
        this.grpcChannels = grpcChannels;
    }

    @Override
    public long createProject(ProjectDTO projectDTO) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteProject(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteSharedProject(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectDTO duplicateProject(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public byte[] exportProject(long id, Integer projectVersion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void exportSharedProject(long id, String description) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Set<Long> getOwnedProjectIds(Collection<Long> projectIds, Set<ProjectOwner> projectOwners) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectTemplateDTO getProjectTemplate(String id, boolean sharedProject) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectDTO getProject(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Project getProjectEntity(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<Project> getNonSystemProjects() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectTemplateDTO> getPreBuiltProjectTemplates(String query, String category) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectDTO> getProjects(Long categoryId, Boolean projectDeployments, Long tagId, Status status) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectVersion> getProjectVersions(long id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SharedProjectDTO getSharedProject(String projectUuid) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectDTO> getWorkspaceProjects(
        Boolean apiCollections, Long categoryId, boolean includeAllFields, Boolean projectDeployments, Status status,
        Long tagId, long workspaceId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectWorkflowDTO> getWorkspaceProjectWorkflows(long workspaceId) {
        ProjectFacadeRemoteServiceGrpc.ProjectFacadeRemoteServiceBlockingStub stub =
            ProjectFacadeRemoteServiceGrpc.newBlockingStub(grpcChannels.getChannel(CONFIGURATION_APP));

        return automationConfigurationProtoMapper.toProjectWorkflowDTOs(
            stub.getWorkspaceProjectWorkflows(
                IdRequest.newBuilder()
                    .setId(workspaceId)
                    .build()));
    }

    @Override
    public long importProject(byte[] projectData, long workspaceId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public long importProjectTemplate(String id, long workspaceId, boolean sharedProject) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteProjectVersion(long id, int projectVersion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int publishProject(long id, String description, boolean syncWithGit) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int publishProject(long id, String description, boolean syncWithGit, ProjectPublishOptions options) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectPublishResultDTO publishProjectWithDraftWorkflows(
        long id, String description, boolean syncWithGit) {

        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectPublishResultDTO publishProjectWithDraftWorkflows(
        long id, String description, boolean syncWithGit, ProjectPublishOptions options) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void restoreProjectVersion(long id, int projectVersion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void updateProject(ProjectDTO projectDTO) {
        throw new UnsupportedOperationException();
    }
}
