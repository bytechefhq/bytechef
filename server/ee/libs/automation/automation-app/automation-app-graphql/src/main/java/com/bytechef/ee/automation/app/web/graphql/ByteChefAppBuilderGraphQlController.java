/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededAgent;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanNamesDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.plan.ByteChefAppPlans;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedColumn;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedLink;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppNeedsResponse;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;
import tools.jackson.core.type.TypeReference;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class ByteChefAppBuilderGraphQlController {

    private final ByteChefAppBuilderFacade byteChefAppBuilderFacade;
    private final ByteChefAppPublishFacade byteChefAppPublishFacade;
    private final ByteChefAppSourceFacade byteChefAppSourceFacade;

    @SuppressFBWarnings("EI")
    ByteChefAppBuilderGraphQlController(
        ByteChefAppBuilderFacade byteChefAppBuilderFacade, ByteChefAppPublishFacade byteChefAppPublishFacade,
        ByteChefAppSourceFacade byteChefAppSourceFacade) {

        this.byteChefAppBuilderFacade = byteChefAppBuilderFacade;
        this.byteChefAppPublishFacade = byteChefAppPublishFacade;
        this.byteChefAppSourceFacade = byteChefAppSourceFacade;
    }

    @QueryMapping
    public ByteChefAppBuilderStateResponse byteChefAppBuilderState(@Argument long appId) {
        return toResponse(byteChefAppBuilderFacade.getState(appId));
    }

    @QueryMapping
    public ByteChefAppPlanNamesDTO byteChefAppPlanNames(
        @Argument long workspaceId, @Argument @Nullable Long appId, @Argument Map<String, Object> plan) {

        ByteChefAppPlanDTO byteChefAppPlan = ByteChefAppPlans.parse(plan);

        if (appId != null) {
            try {
                return byteChefAppBuilderFacade.getChangedPlanNames(workspaceId, appId, byteChefAppPlan);
            } catch (ConfigurationException configurationException) {
                if (configurationException.getErrorKey() != AppErrorType.APP_NOT_FOUND.getErrorKey()) {
                    throw configurationException;
                }
            }
        }

        return byteChefAppBuilderFacade.getNewPlanNames(workspaceId, byteChefAppPlan);
    }

    @QueryMapping
    public ByteChefAppPlanReviewDTO byteChefAppPlanReview(
        @Argument long workspaceId, @Argument @Nullable Long appId, @Argument Map<String, Object> plan,
        @Argument @Nullable String expectedPlanSha256) {

        ByteChefAppPlanDTO byteChefAppPlan = ByteChefAppPlans.parse(plan);

        return appId == null
            ? byteChefAppBuilderFacade.reviewNewPlan(workspaceId, byteChefAppPlan)
            : byteChefAppBuilderFacade.reviewChangedPlan(
                workspaceId, appId, byteChefAppPlan, expectedPlanSha256);
    }

    @QueryMapping
    public ByteChefAppPublishSourceResponse byteChefAppPublishSource(@Argument long appId) {
        return toResponse(byteChefAppPublishFacade.getPublishSource(appId));
    }

    @QueryMapping
    public List<ByteChefAppSummaryDTO> byteChefApps(@Argument long workspaceId) {
        return byteChefAppBuilderFacade.getApps(workspaceId);
    }

    @MutationMapping
    public String undoByteChefAppSource(@Argument long appId, @Argument String expectedSha256) {
        return byteChefAppSourceFacade.undo(appId, expectedSha256);
    }

    private static ByteChefAppBuilderStateResponse toResponse(ByteChefAppBuilderStateDTO state) {
        List<NeededTable> tables = state.tables();

        return new ByteChefAppBuilderStateResponse(
            state.appId(), state.previewInstanceId(), state.projectId(), state.name(),
            ConvertUtils.convertValue(state.plan(), new TypeReference<>() {}),
            state.planSha256(), state.pendingWorkflowKeys(),
            tables.stream()
                .map(ByteChefAppBuilderGraphQlController::toResponse)
                .toList(),
            state.workflows(), state.missingNeeds(), state.draftAccepted(), state.needsAccepted(),
            state.acceptedSourceSha256(), state.sourceUnread(), state.sourceUndoable(), state.workflowsDeployed(),
            state.planPublishOpen(), state.planDeploymentOpen(), state.neededAgents());
    }

    private static ByteChefAppNeededTableResponse toResponse(NeededTable table) {
        return new ByteChefAppNeededTableResponse(
            table.key(), table.tableName(),
            AppDraftGraphQlController.toList(table.columns(), AppDataTableNeedColumn::new),
            List.copyOf(new TreeSet<>(table.operations())), table.ownerColumn(), table.writableColumns(),
            table.serverSetColumns(),
            AppDraftGraphQlController.toList(table.links(), AppDraftGraphQlController::toLink));
    }

    private static ByteChefAppPublishSourceResponse toResponse(ByteChefAppPublishSourceDTO publishSource) {
        AppNeeds publishedNeeds = publishSource.publishedNeeds();

        return new ByteChefAppPublishSourceResponse(
            publishSource.appId(), publishSource.appName(), publishSource.publishedProjectVersion(),
            publishSource.publishedSource(), publishSource.publishedSourceMissing(), publishSource.acceptedSource(),
            publishSource.acceptedSha256(),
            publishedNeeds == null ? null : AppDraftGraphQlController.toNeedsResponse(publishedNeeds),
            AppDraftGraphQlController.toNeedsResponse(publishSource.acceptedNeeds()), publishSource.contentKey());
    }

    @SuppressFBWarnings("EI")
    public record ByteChefAppBuilderStateResponse(
        long appId, long previewInstanceId, long projectId, String name, Map<String, Object> plan,
        String planSha256, List<String> pendingWorkflowKeys, List<ByteChefAppNeededTableResponse> tables,
        List<NeededWorkflow> workflows, List<String> missingNeeds, boolean draftAccepted, boolean needsAccepted,
        @Nullable String acceptedSourceSha256, boolean sourceUnread, boolean sourceUndoable,
        @Nullable Boolean workflowsDeployed, boolean planPublishOpen, boolean planDeploymentOpen,
        List<NeededAgent> neededAgents) {
    }

    @SuppressFBWarnings("EI")
    public record ByteChefAppNeededTableResponse(
        String key, String tableName, List<AppDataTableNeedColumn> columns, List<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, List<String> serverSetColumns,
        List<AppDataTableNeedLink> links) {
    }

    public record ByteChefAppPublishSourceResponse(
        long appId, String appName, @Nullable Integer publishedProjectVersion, @Nullable String publishedSource,
        boolean publishedSourceMissing, String acceptedSource, String acceptedSha256,
        @Nullable AppNeedsResponse publishedNeeds, AppNeedsResponse acceptedNeeds, @Nullable String contentKey) {
    }
}
