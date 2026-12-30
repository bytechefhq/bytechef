/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppDeploymentProviderType;
import com.bytechef.ee.automation.app.domain.AppDeploymentStatus;
import com.bytechef.ee.automation.app.dto.AppDeploymentDTO;
import com.bytechef.ee.automation.app.dto.AppVersionDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.facade.AppDeploymentFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.web.graphql.AppGraphQlMapper.AppInstanceResponse;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import org.dataloader.DataLoader;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.BatchMapping;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.graphql.execution.BatchLoaderRegistry;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Mono;

/**
 * GraphQL controller exposing the recorded deployments of the instances of an app for the admin UI.
 *
 * <p>
 * {@link AppDeploymentFacade} owns all authorization and lookups, so this controller carries no {@code @PreAuthorize}:
 * it only maps arguments and responses, and every operation makes at most one facade call. A deployment's provider
 * metadata is not exposed.
 *
 * @version ee
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppDeploymentGraphQlController {

    private final AppDeploymentFacade appDeploymentFacade;

    @SuppressFBWarnings("EI")
    AppDeploymentGraphQlController(
        AppDeploymentFacade appDeploymentFacade, BatchLoaderRegistry batchLoaderRegistry) {

        this.appDeploymentFacade = appDeploymentFacade;

        batchLoaderRegistry.forTypePair(AppDeploymentsKey.class, AppDeploymentsResponse.class)
            .registerMappedBatchLoader((appDeploymentsKeys, batchLoaderEnvironment) -> Mono.fromSupplier(
                () -> getDeployments(appDeploymentsKeys)));
    }

    @QueryMapping
    public List<AppDeploymentResponse> appReleases(@Argument long appInstanceId, @Argument @Nullable Integer limit) {
        return toDeploymentResponses(appDeploymentFacade.getDeployments(appInstanceId, resolveLimit(limit)));
    }

    @QueryMapping
    public List<AppVersionResponse> appVersions(@Argument long appId) {
        return appDeploymentFacade.getAppVersions(appId)
            .stream()
            .map(AppDeploymentGraphQlController::toResponse)
            .toList();
    }

    @SchemaMapping(typeName = "AppInstance", field = "deployments")
    public CompletableFuture<List<AppDeploymentResponse>> deployments(
        AppInstanceResponse appInstance, @Argument @Nullable Integer limit,
        DataLoader<AppDeploymentsKey, AppDeploymentsResponse> appDeploymentsDataLoader) {

        CompletableFuture<AppDeploymentsResponse> appDeployments = appDeploymentsDataLoader.load(
            new AppDeploymentsKey(appInstance.id(), resolveLimit(limit)));

        return appDeployments.thenApply(AppDeploymentsResponse::deployments);
    }

    @BatchMapping(typeName = "AppInstance", field = "currentDeployment")
    public Map<AppInstanceResponse, AppDeploymentResponse> currentDeployment(List<AppInstanceResponse> appInstances) {
        List<Long> appInstanceIds = appInstances.stream()
            .filter(appInstance -> appInstance.currentAppDeploymentId() != null)
            .map(AppInstanceResponse::id)
            .toList();

        if (appInstanceIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, AppDeploymentDTO> currentDeployments = appDeploymentFacade.getCurrentDeployments(appInstanceIds);

        Map<AppInstanceResponse, AppDeploymentResponse> appDeploymentResponses = new HashMap<>();

        for (AppInstanceResponse appInstance : appInstances) {
            AppDeploymentDTO currentDeployment = currentDeployments.get(appInstance.id());

            if (currentDeployment != null) {
                appDeploymentResponses.put(appInstance, toResponse(currentDeployment));
            }
        }

        return appDeploymentResponses;
    }

    @BatchMapping(typeName = "AppInstance", field = "movedLinks")
    public Map<AppInstanceResponse, List<AppMovedLinkResponse>> movedLinks(List<AppInstanceResponse> appInstances) {
        List<Long> appInstanceIds = appInstances.stream()
            .map(AppInstanceResponse::id)
            .toList();

        Map<Long, List<MovedLinkDTO>> movedLinks = appDeploymentFacade.getMovedLinks(appInstanceIds);

        Map<AppInstanceResponse, List<AppMovedLinkResponse>> movedLinkResponses = new HashMap<>();

        for (AppInstanceResponse appInstance : appInstances) {
            movedLinkResponses.put(
                appInstance,
                movedLinks.getOrDefault(appInstance.id(), List.of())
                    .stream()
                    .map(movedLink -> new AppMovedLinkResponse(movedLink.key(), movedLink.linkColumn()))
                    .toList());
        }

        return movedLinkResponses;
    }

    @SchemaMapping(typeName = "AppInstance", field = "deploymentProviderAvailable")
    public boolean deploymentProviderAvailable(AppInstanceResponse appInstance) {
        return appDeploymentFacade.isDeploymentProviderAvailable(appInstance.hostingTarget());
    }

    @MutationMapping
    public AppDeploymentResponse cancelAppRelease(@Argument long appInstanceId, @Argument long appReleaseId) {
        return toResponse(appDeploymentFacade.cancel(appInstanceId, appReleaseId));
    }

    @MutationMapping
    public AppDeploymentResponse retryAppRelease(@Argument long appInstanceId) {
        return toResponse(appDeploymentFacade.retry(appInstanceId));
    }

    private Map<AppDeploymentsKey, AppDeploymentsResponse> getDeployments(Set<AppDeploymentsKey> appDeploymentsKeys) {
        Map<Integer, List<Long>> appInstanceIdsByLimit = appDeploymentsKeys.stream()
            .collect(
                Collectors.groupingBy(
                    AppDeploymentsKey::limit,
                    Collectors.mapping(AppDeploymentsKey::appInstanceId, Collectors.toList())));

        Map<AppDeploymentsKey, AppDeploymentsResponse> appDeploymentsResponses = new HashMap<>();

        for (Map.Entry<Integer, List<Long>> entry : appInstanceIdsByLimit.entrySet()) {
            int limit = entry.getKey();

            List<Long> appInstanceIds = entry.getValue()
                .stream()
                .sorted()
                .toList();

            Map<Long, List<AppDeploymentDTO>> deployments = appDeploymentFacade.getDeployments(appInstanceIds, limit);

            for (long appInstanceId : appInstanceIds) {
                appDeploymentsResponses.put(
                    new AppDeploymentsKey(appInstanceId, limit),
                    new AppDeploymentsResponse(
                        toDeploymentResponses(deployments.getOrDefault(appInstanceId, List.of()))));
            }
        }

        return appDeploymentsResponses;
    }

    private static int resolveLimit(@Nullable Integer limit) {
        return limit == null ? AppDeploymentFacade.DEFAULT_LIST_LIMIT : limit;
    }

    private static List<AppDeploymentResponse> toDeploymentResponses(List<AppDeploymentDTO> appDeployments) {
        return appDeployments.stream()
            .map(AppDeploymentGraphQlController::toResponse)
            .toList();
    }

    static AppVersionResponse toResponse(AppVersionDTO appVersion) {
        AppNeeds needs = appVersion.needs();

        Map<String, WorkflowNeed> workflowNeeds = needs.workflows();

        List<AppNeededWorkflow> neededWorkflows = workflowNeeds.values()
            .stream()
            .map(workflowNeed -> new AppNeededWorkflow(
                String.valueOf(workflowNeed.projectUuid()), workflowNeed.workflowUuid()))
            .distinct()
            .toList();

        return new AppVersionResponse(
            appVersion.id(), appVersion.appId(), appVersion.projectVersion(), appVersion.gitRef(),
            appVersion.gitCommitSha(), toNeededAgents(needs.agents()), neededWorkflows, toNeededTables(needs.tables()),
            appVersion.createdBy(),
            AppGraphQlMapper.toDateString(appVersion.createdDate()));
    }

    private static List<AppNeededAgent> toNeededAgents(Map<String, AgentNeed> agentNeeds) {
        return AppDraftGraphQlController.toList(
            agentNeeds, (key, agentNeed) -> new AppNeededAgent(
                key, String.valueOf(agentNeed.projectUuid()), agentNeed.workflowUuid(), agentNeed.label()));
    }

    private static List<AppNeededTable> toNeededTables(Map<String, TableNeed> tableNeeds) {
        return tableNeeds.entrySet()
            .stream()
            .sorted(Map.Entry.comparingByKey())
            .map(entry -> toNeededTable(entry.getKey(), entry.getValue()))
            .toList();
    }

    private static AppNeededTable toNeededTable(String key, TableNeed tableNeed) {
        Set<AppDataTableOperation> tableOperations = tableNeed.operations();

        List<AppDataTableOperation> operations = tableOperations.stream()
            .sorted()
            .toList();

        return new AppNeededTable(key, operations, tableNeed.ownerColumn(), tableNeed.callerIdColumns());
    }

    static AppDeploymentResponse toResponse(AppDeploymentDTO appDeployment) {
        return new AppDeploymentResponse(
            appDeployment.id(), appDeployment.appInstanceId(), toResponse(appDeployment.appVersion()),
            appDeployment.provider(), appDeployment.providerDeploymentId(), appDeployment.url(), appDeployment.status(),
            appDeployment.errorMessage(), appDeployment.current(), appDeployment.createdBy(),
            AppGraphQlMapper.toDateString(appDeployment.createdDate()),
            AppGraphQlMapper.toDateString(appDeployment.finishedDate()), appDeployment.gitCommitSha());
    }

    public record AppMovedLinkResponse(String key, String linkColumn) {
    }

    record AppDeploymentsKey(long appInstanceId, int limit) {
    }

    record AppDeploymentsResponse(List<AppDeploymentResponse> deployments) {
    }

    public record AppNeededAgent(
        String key, String projectUuid, String workflowUuid, @Nullable String label) {
    }

    @SuppressFBWarnings("EI")
    public record AppNeededTable(
        String key, List<AppDataTableOperation> operations, @Nullable String ownerColumn,
        List<String> callerIdColumns) {

    }

    public record AppNeededWorkflow(String projectUuid, String workflowUuid) {
    }

    @SuppressFBWarnings("EI")
    public record AppVersionResponse(
        long id, long appId, int projectVersion, @Nullable String gitRef, @Nullable String gitCommitSha,
        List<AppNeededAgent> neededAgents, List<AppNeededWorkflow> neededWorkflows, List<AppNeededTable> neededTables,
        String createdBy,
        @Nullable String createdDate) {
    }

    public record AppDeploymentResponse(
        long id, long appInstanceId, AppVersionResponse appVersion, AppDeploymentProviderType provider,
        @Nullable String providerDeploymentId, @Nullable String url, AppDeploymentStatus status,
        @Nullable String errorMessage, boolean current, String createdBy, @Nullable String createdDate,
        @Nullable String finishedDate, @Nullable String gitCommitSha) {
    }
}
