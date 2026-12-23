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
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededTable;
import com.bytechef.ee.automation.app.dto.ByteChefAppBuilderStateDTO.NeededWorkflow;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanReviewDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppPublishSourceDTO;
import com.bytechef.ee.automation.app.dto.ByteChefAppSummaryDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.ByteChefAppBuilderFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppPublishFacade;
import com.bytechef.ee.automation.app.facade.ByteChefAppSourceFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.web.graphql.AppDraftGraphQlController.AppDataTableNeedColumn;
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
import tools.jackson.core.JacksonException;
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
    public ByteChefAppPlanReviewDTO byteChefAppPlanReview(
        @Argument long workspaceId, @Argument @Nullable Long appId, @Argument Map<String, Object> plan) {

        ByteChefAppPlanDTO byteChefAppPlan = toPlan(plan);

        return appId == null
            ? byteChefAppBuilderFacade.reviewNewPlan(workspaceId, byteChefAppPlan)
            : byteChefAppBuilderFacade.reviewChangedPlan(workspaceId, appId, byteChefAppPlan);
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

    private static ByteChefAppPlanDTO toPlan(Map<String, Object> plan) {
        try {
            return ConvertUtils.convertValue(plan, ByteChefAppPlanDTO.class);
        } catch (JacksonException jacksonException) {
            throw new ConfigurationException(
                "The plan is not valid at " + toLocation(jacksonException.getPath()), AppErrorType.APP_PLAN_INVALID);
        }
    }

    private static String toLocation(List<JacksonException.Reference> references) {
        StringBuilder sb = new StringBuilder();

        for (JacksonException.Reference reference : references) {
            String propertyName = reference.getPropertyName();

            if (propertyName == null) {
                sb.append('[')
                    .append(reference.getIndex())
                    .append(']');
            } else {
                sb.append(sb.isEmpty() ? "" : ".")
                    .append(propertyName);
            }
        }

        return sb.toString();
    }

    private static ByteChefAppBuilderStateResponse toResponse(ByteChefAppBuilderStateDTO state) {
        ByteChefAppPlanDTO plan = state.plan();
        List<NeededTable> tables = state.tables();

        return new ByteChefAppBuilderStateResponse(
            state.appId(), state.previewInstanceId(), state.projectId(), state.name(),
            plan == null ? null : ConvertUtils.convertValue(plan, new TypeReference<>() {}),
            state.pendingWorkflowKeys(),
            tables.stream()
                .map(ByteChefAppBuilderGraphQlController::toResponse)
                .toList(),
            state.workflows(), state.missingNeeds(), state.draftAccepted(), state.acceptedSourceSha256(),
            state.sourceUnread(), state.workflowsDeployed());
    }

    private static ByteChefAppNeededTableResponse toResponse(NeededTable table) {
        return new ByteChefAppNeededTableResponse(
            table.key(), table.tableName(),
            AppDraftGraphQlController.toList(table.columns(), AppDataTableNeedColumn::new),
            List.copyOf(new TreeSet<>(table.operations())), table.ownerColumn(), table.writableColumns(),
            table.serverSetColumns());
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
        long appId, long previewInstanceId, long projectId, String name, @Nullable Map<String, Object> plan,
        List<String> pendingWorkflowKeys, List<ByteChefAppNeededTableResponse> tables,
        List<NeededWorkflow> workflows, List<String> missingNeeds, boolean draftAccepted,
        @Nullable String acceptedSourceSha256, boolean sourceUnread, boolean workflowsDeployed) {
    }

    @SuppressFBWarnings("EI")
    public record ByteChefAppNeededTableResponse(
        String key, String tableName, List<AppDataTableNeedColumn> columns, List<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, List<String> serverSetColumns) {
    }

    public record ByteChefAppPublishSourceResponse(
        long appId, String appName, @Nullable Integer publishedProjectVersion, @Nullable String publishedSource,
        boolean publishedSourceMissing, String acceptedSource, String acceptedSha256,
        @Nullable AppNeedsResponse publishedNeeds, AppNeedsResponse acceptedNeeds, @Nullable String contentKey) {
    }
}
