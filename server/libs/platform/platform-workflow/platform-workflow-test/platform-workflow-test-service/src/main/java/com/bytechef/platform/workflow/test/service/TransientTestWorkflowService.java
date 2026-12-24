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

package com.bytechef.platform.workflow.test.service;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.domain.Workflow.Format;
import com.bytechef.atlas.configuration.domain.Workflow.SourceType;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.workflow.test.registry.TransientTestWorkflows;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public class TransientTestWorkflowService implements WorkflowService {

    private final TransientTestWorkflows transientTestWorkflows;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public TransientTestWorkflowService(
        TransientTestWorkflows transientTestWorkflows, WorkflowService workflowService) {

        this.transientTestWorkflows = transientTestWorkflows;
        this.workflowService = workflowService;
    }

    @Override
    public Workflow create(String definition, Format format, SourceType sourceType) {
        return workflowService.create(definition, format, sourceType);
    }

    @Override
    public void delete(String id) {
        workflowService.delete(id);
    }

    @Override
    public void delete(List<String> ids) {
        workflowService.delete(ids);
    }

    @Override
    public Workflow duplicateWorkflow(String id) {
        return workflowService.duplicateWorkflow(id);
    }

    @Override
    public Workflow duplicateWorkflowPreservingAudit(String id) {
        return workflowService.duplicateWorkflowPreservingAudit(id);
    }

    @Override
    public Optional<Workflow> fetchWorkflow(String id) {
        if (TransientTestWorkflows.isTransientId(id)) {
            return transientTestWorkflows.fetch(id);
        }

        return workflowService.fetchWorkflow(id);
    }

    @Override
    public List<Workflow> getWorkflows() {
        return workflowService.getWorkflows();
    }

    @Override
    public Workflow getWorkflow(String id) {
        if (TransientTestWorkflows.isTransientId(id)) {
            return transientTestWorkflows.fetch(id)
                .orElseThrow(() -> new IllegalArgumentException("Workflow not found: " + id));
        }

        return workflowService.getWorkflow(id);
    }

    @Override
    public List<Workflow> getWorkflows(List<String> workflowIds) {
        List<Workflow> workflows = new ArrayList<>();
        List<String> savedWorkflowIds = new ArrayList<>();

        for (String workflowId : workflowIds) {
            if (TransientTestWorkflows.isTransientId(workflowId)) {
                transientTestWorkflows.fetch(workflowId)
                    .ifPresent(workflows::add);
            } else {
                savedWorkflowIds.add(workflowId);
            }
        }

        if (!savedWorkflowIds.isEmpty()) {
            workflows.addAll(workflowService.getWorkflows(savedWorkflowIds));
        }

        return workflows;
    }

    @Override
    public void refreshCache(String id) {
        workflowService.refreshCache(id);
    }

    @Override
    public Workflow update(String id, String definition, int version) {
        return workflowService.update(id, definition, version);
    }
}
