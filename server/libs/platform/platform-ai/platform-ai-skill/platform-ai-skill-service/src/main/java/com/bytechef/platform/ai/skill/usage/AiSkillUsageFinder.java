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

package com.bytechef.platform.ai.skill.usage;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.platform.ai.skill.domain.AiSkillReference;
import com.bytechef.platform.ai.skill.domain.AiSkillVersion;
import com.bytechef.platform.ai.skill.domain.WorkflowAiSkillVersion;
import com.bytechef.platform.ai.skill.dto.AiSkillUsageDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUsagesDTO;
import com.bytechef.platform.ai.skill.repository.WorkflowAiSkillVersionRepository;
import com.bytechef.platform.ai.skill.service.AiSkillVersionService;
import com.bytechef.platform.ai.skill.util.AiSkillReferenceCollector;
import com.bytechef.platform.configuration.workflow.WorkflowOwner;
import com.bytechef.platform.configuration.workflow.WorkflowOwnerContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class AiSkillUsageFinder {

    private static final Logger log = LoggerFactory.getLogger(AiSkillUsageFinder.class);

    private static final Comparator<AiSkillUsageDTO> USAGE_COMPARATOR = Comparator
        .comparing(AiSkillUsageDTO::ownerName, String.CASE_INSENSITIVE_ORDER)
        .thenComparing(AiSkillUsageDTO::ownerVersion, Comparator.reverseOrder())
        .thenComparing(AiSkillUsageDTO::workflowLabel, String.CASE_INSENSITIVE_ORDER)
        .thenComparing(AiSkillUsageDTO::aiSkillVersion, Comparator.reverseOrder());

    private final AiSkillVersionService aiSkillVersionService;
    private final WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository;
    private final List<WorkflowOwnerContributor> workflowOwnerContributors;
    private final WorkflowService workflowService;

    @SuppressFBWarnings("EI")
    public AiSkillUsageFinder(
        AiSkillVersionService aiSkillVersionService, WorkflowAiSkillVersionRepository workflowAiSkillVersionRepository,
        ObjectProvider<WorkflowOwnerContributor> workflowOwnerContributorProvider, WorkflowService workflowService) {

        this.aiSkillVersionService = aiSkillVersionService;
        this.workflowAiSkillVersionRepository = workflowAiSkillVersionRepository;
        this.workflowOwnerContributors = workflowOwnerContributorProvider.orderedStream()
            .toList();
        this.workflowService = workflowService;
    }

    public AiSkillUsagesDTO findUsages(long aiSkillId, @Nullable Integer version) {
        int latestVersion = aiSkillVersionService.fetchLatestVersion(aiSkillId)
            .map(AiSkillVersion::getVersion)
            .orElse(0);

        Usages published = toUsages(getPublishedReferences(aiSkillId), version, latestVersion);
        Usages drafts = toUsages(getDraftReferences(aiSkillId, latestVersion), version, latestVersion);

        return new AiSkillUsagesDTO(
            published.visible(), published.hiddenCount(), drafts.visible(), drafts.hiddenCount());
    }

    private List<AiSkillReference> getAiSkillReferences(Workflow workflow) {
        try {
            return AiSkillReferenceCollector.collect(workflow.getDefinition(), workflow.getFormat());
        } catch (RuntimeException exception) {
            log.warn("Unable to look for skills in the draft workflow {}", workflow.getId(), exception);

            return List.of();
        }
    }

    private Set<WorkflowReference> getDraftReferences(long aiSkillId, int latestVersion) {
        List<String> workflowIds = new ArrayList<>();

        for (WorkflowOwnerContributor workflowOwnerContributor : workflowOwnerContributors) {
            workflowIds.addAll(workflowOwnerContributor.getDraftWorkflowIds());
        }

        if (workflowIds.isEmpty()) {
            return Set.of();
        }

        Set<WorkflowReference> workflowReferences = new LinkedHashSet<>();

        for (Workflow workflow : workflowService.getWorkflows(workflowIds)) {
            for (AiSkillReference aiSkillReference : getAiSkillReferences(workflow)) {
                if (aiSkillReference.aiSkillId() != aiSkillId || aiSkillReference.disabled()) {
                    continue;
                }

                Integer pinnedVersion = aiSkillReference.pinnedVersion();

                workflowReferences.add(
                    new WorkflowReference(
                        workflow.getId(), pinnedVersion == null ? latestVersion : pinnedVersion,
                        pinnedVersion != null));
            }
        }

        return workflowReferences;
    }

    private Set<WorkflowReference> getPublishedReferences(long aiSkillId) {
        Map<Long, Integer> versions = new HashMap<>();

        for (AiSkillVersion aiSkillVersion : aiSkillVersionService.getVersions(aiSkillId)) {
            versions.put(aiSkillVersion.getId(), aiSkillVersion.getVersion());
        }

        Set<WorkflowReference> workflowReferences = new LinkedHashSet<>();

        for (WorkflowAiSkillVersion workflowAiSkillVersion : workflowAiSkillVersionRepository.findAllByAiSkillId(
            aiSkillId)) {

            workflowReferences.add(
                new WorkflowReference(
                    workflowAiSkillVersion.getWorkflowId(), versions.get(workflowAiSkillVersion.getAiSkillVersionId()),
                    workflowAiSkillVersion.getPinnedVersion() != 0));
        }

        return workflowReferences;
    }

    private Map<String, WorkflowOwner> getWorkflowOwners(Set<String> workflowIds) {
        Map<String, WorkflowOwner> workflowOwners = new HashMap<>();

        for (WorkflowOwnerContributor workflowOwnerContributor : workflowOwnerContributors) {
            for (WorkflowOwner workflowOwner : workflowOwnerContributor.getWorkflowOwners(workflowIds)) {
                workflowOwners.put(workflowOwner.workflowId(), workflowOwner);
            }
        }

        return workflowOwners;
    }

    private Usages toUsages(
        Set<WorkflowReference> workflowReferences, @Nullable Integer version, int latestVersion) {

        List<WorkflowReference> matchingReferences = workflowReferences.stream()
            .filter(workflowReference -> version == null || workflowReference.version() == version)
            .toList();

        Set<String> workflowIds = new LinkedHashSet<>();

        for (WorkflowReference workflowReference : matchingReferences) {
            workflowIds.add(workflowReference.workflowId());
        }

        if (workflowIds.isEmpty()) {
            return new Usages(List.of(), 0);
        }

        Map<String, WorkflowOwner> workflowOwners = getWorkflowOwners(workflowIds);

        Set<String> hiddenWorkflowIds = new HashSet<>();
        List<AiSkillUsageDTO> visibleUsages = new ArrayList<>();

        for (WorkflowReference workflowReference : matchingReferences) {
            WorkflowOwner workflowOwner = workflowOwners.get(workflowReference.workflowId());

            if (workflowOwner == null || !workflowOwner.visible()) {
                hiddenWorkflowIds.add(workflowReference.workflowId());

                continue;
            }

            visibleUsages.add(
                new AiSkillUsageDTO(
                    workflowOwner.workflowId(), workflowOwner.workflowLabel(), workflowOwner.ownerType(),
                    workflowOwner.ownerName(), workflowOwner.ownerVersion(), workflowReference.version(),
                    workflowReference.pinned(), workflowReference.version() < latestVersion));
        }

        visibleUsages.sort(USAGE_COMPARATOR);

        return new Usages(visibleUsages, hiddenWorkflowIds.size());
    }

    private record Usages(List<AiSkillUsageDTO> visible, int hiddenCount) {
    }

    private record WorkflowReference(String workflowId, int version, boolean pinned) {
    }
}
