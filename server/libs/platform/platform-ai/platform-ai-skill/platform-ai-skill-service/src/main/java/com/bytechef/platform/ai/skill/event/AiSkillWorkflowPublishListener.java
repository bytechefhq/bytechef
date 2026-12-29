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

package com.bytechef.platform.ai.skill.event;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.ai.skill.domain.AiSkillReference;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.exception.AiSkillErrorType;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.util.AiSkillReferenceCollector;
import com.bytechef.platform.configuration.workflow.WorkflowPublishListener;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AiSkillWorkflowPublishListener implements WorkflowPublishListener {

    private static final Logger log = LoggerFactory.getLogger(AiSkillWorkflowPublishListener.class);

    private final AiSkillVersionService aiSkillVersionService;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AiSkillWorkflowPublishListener(
        AiSkillVersionService aiSkillVersionService, WorkflowService workflowService) {

        this.aiSkillVersionService = aiSkillVersionService;
        this.workflowService = workflowService;
    }

    @Override
    public void onBeforeWorkflowsPublish(List<String> workflowIds, boolean failOnMissingReference) {
        List<WorkflowReferences> workflowReferencesList = getWorkflowReferencesList(workflowIds);

        Set<Long> aiSkillIds = new HashSet<>();

        for (WorkflowReferences workflowReferences : workflowReferencesList) {
            for (AiSkillReference aiSkillReference : workflowReferences.aiSkillReferences()) {
                aiSkillIds.add(aiSkillReference.aiSkillId());
            }
        }

        Set<Long> existingAiSkillIds = aiSkillVersionService.lockExistingAiSkills(aiSkillIds);

        for (WorkflowReferences workflowReferences : workflowReferencesList) {
            for (AiSkillReference aiSkillReference : workflowReferences.aiSkillReferences()) {
                if (!aiSkillReference.disabled()) {
                    checkReference(
                        workflowReferences.workflow(), aiSkillReference, existingAiSkillIds, failOnMissingReference);
                }
            }
        }
    }

    @Override
    public void onWorkflowsPublish(List<String> workflowIds) {
        for (WorkflowReferences workflowReferences : getWorkflowReferencesList(workflowIds)) {
            Workflow workflow = workflowReferences.workflow();

            for (AiSkillReference aiSkillReference : workflowReferences.aiSkillReferences()) {
                aiSkillVersionService.recordVersion(
                    workflow.getId(), aiSkillReference.aiSkillId(), aiSkillReference.pinnedVersion());
            }
        }
    }

    @Override
    public void onPublishedWorkflowsDelete(List<String> workflowIds) {
        aiSkillVersionService.deleteRecordedVersions(workflowIds);
    }

    private void checkReference(
        Workflow workflow, AiSkillReference aiSkillReference, Set<Long> existingAiSkillIds,
        boolean failOnMissingReference) {

        long aiSkillId = aiSkillReference.aiSkillId();

        AiSkillErrorType aiSkillErrorType = AiSkillErrorType.SKILL_NOT_FOUND;

        if (existingAiSkillIds.contains(aiSkillId)) {
            Optional<AiSkillVersion> selectableVersion = aiSkillVersionService.fetchSelectableVersion(
                aiSkillId, aiSkillReference.pinnedVersion());

            if (selectableVersion.isPresent()) {
                return;
            }

            aiSkillErrorType = AiSkillErrorType.SKILL_VERSION_NOT_FOUND;
        }

        if (failOnMissingReference) {
            String label = workflow.getLabel() == null ? workflow.getId() : workflow.getLabel();

            throw new ConfigurationException(
                ("Workflow \"%s\" uses a skill that no longer exists (id %s). Remove it from step \"%s\" and publish " +
                    "again.").formatted(label, aiSkillId, aiSkillReference.workflowNodeName()),
                aiSkillErrorType);
        }

        log.warn(
            "Published workflow {} uses skill {} in step {}, but the skill or its pinned version no longer exists",
            workflow.getId(), aiSkillId, aiSkillReference.workflowNodeName());
    }

    private List<WorkflowReferences> getWorkflowReferencesList(List<String> workflowIds) {
        List<WorkflowReferences> workflowReferencesList = new ArrayList<>();

        for (String workflowId : workflowIds) {
            Workflow workflow = workflowService.getWorkflow(workflowId);

            workflowReferencesList.add(
                new WorkflowReferences(
                    workflow, AiSkillReferenceCollector.collect(workflow.getDefinition(), workflow.getFormat())));
        }

        return workflowReferencesList;
    }

    private record WorkflowReferences(Workflow workflow, List<AiSkillReference> aiSkillReferences) {
    }
}
