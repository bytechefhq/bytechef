/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.remote.client.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.automation.configuration.domain.ProjectVersion;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.dto.ProjectWorkflowDTO;
import com.bytechef.automation.configuration.dto.SharedWorkflowDTO;
import com.bytechef.automation.configuration.dto.WorkflowApplyResultDTO;
import com.bytechef.automation.configuration.dto.WorkflowTemplateDTO;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.workflow.WorkflowKind;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.dto.VersionWorkflowChange;
import com.bytechef.platform.configuration.dto.VersionWorkflowChanges;
import com.bytechef.platform.configuration.facade.WorkflowNodeTestOutputFacade.SampleOutputSaveResult;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class RemoteProjectWorkflowFacadeClient implements ProjectWorkflowFacade {

    @Override
    public ProjectWorkflow addWorkflow(long projectId, String definition) {
        throw new UnsupportedOperationException();
    }

    @Override
    public WorkflowApplyResultDTO applyWorkflow(
        String workflowId, String definition, int version, @Nullable WorkflowKind kind, long environmentId,
        @Nullable Set<String> allowedComponentNames) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void checkDraft(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteSharedWorkflow(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void deleteWorkflow(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String duplicateWorkflow(long projectId, String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Workflow exportWorkflow(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void exportSharedWorkflow(String workflowId, String description) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<WorkflowTemplateDTO> getPreBuiltWorkflowTemplates(String query, String category) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectWorkflowDTO getProjectWorkflow(long projectWorkflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectWorkflowDTO getProjectWorkflow(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public long getWorkflowProjectId(String workflowId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectWorkflowDTO> getProjectWorkflows() {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectWorkflowDTO> getProjectWorkflows(long projectId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectWorkflowDTO> getProjectVersionWorkflows(
        long projectId, int projectVersion, boolean includeAllFields) {

        throw new UnsupportedOperationException();
    }

    @Override
    public VersionWorkflowChange getProjectVersionWorkflowChange(
        long projectId, int projectVersion, String workflowUuid) {

        throw new UnsupportedOperationException();
    }

    @Override
    public VersionWorkflowChanges getProjectVersionWorkflowChanges(long projectId, int projectVersion) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<ProjectVersion> getProjectWorkflowVersions(long projectId, String workflowUuid) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void restoreProjectVersionWorkflow(long projectId, int projectVersion, String workflowUuid) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SharedWorkflowDTO getSharedWorkflow(String workflowUuid) {
        throw new UnsupportedOperationException();
    }

    @Override
    public WorkflowTemplateDTO getWorkflowTemplate(String id, boolean sharedWorkflow) {
        throw new UnsupportedOperationException();
    }

    @Override
    public SampleOutputSaveResult saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public void saveWorkflowTestConnection(
        String workflowId, String workflowNodeName, String connectionKey, long connectionId, long environmentId) {

        throw new UnsupportedOperationException();
    }

    @Override
    public long importWorkflowTemplate(long projectId, String id, boolean sharedWorkflow) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ProjectWorkflowDTO updateWorkflow(String workflowId, String definition, int version) {
        throw new UnsupportedOperationException();
    }
}
