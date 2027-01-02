/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.web.graphql;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsProposalDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.facade.AppDraftFacade;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueInput;
import com.bytechef.ee.automation.app.web.graphql.AppDataTableGraphQlController.AppServerSetValueResponse;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Controller
@ConditionalOnEEVersion
@ConditionalOnCoordinator
class AppDraftGraphQlController {

    private final AppDraftFacade appDraftFacade;

    @SuppressFBWarnings("EI")
    AppDraftGraphQlController(AppDraftFacade appDraftFacade) {
        this.appDraftFacade = appDraftFacade;
    }

    @MutationMapping
    public AppDraftResponse acceptAppDraft(
        @Argument long appId, @Argument @Nullable String sourceSha256,
        @Argument @Nullable String acceptedSourceSha256, @Argument String needsSha256) {

        return toResponse(appDraftFacade.accept(appId, sourceSha256, acceptedSourceSha256, needsSha256));
    }

    @QueryMapping
    public AppDraftResponse appDraft(@Argument long appId) {
        return toResponse(appDraftFacade.getDraft(appId));
    }

    @MutationMapping
    public AppDraftResponse discardAppNeedsProposal(
        @Argument long appId, @Argument String expectedNeedsSha256) {

        return toResponse(appDraftFacade.discardProposal(appId, expectedNeedsSha256));
    }

    @MutationMapping
    public AppCommitDTO setAppCommit(
        @Argument long appId, @Argument @Nullable String gitRef, @Argument String gitCommitSha) {

        return appDraftFacade.setCommit(appId, gitRef, gitCommitSha);
    }

    @MutationMapping
    public AppDraftResponse updateAppNeeds(
        @Argument long appId, @Argument AppNeedsInput needs, @Argument @Nullable String expectedNeedsSha256) {

        if (expectedNeedsSha256 == null) {
            return toResponse(appDraftFacade.updateNeeds(appId, toNeeds(needs)));
        }

        return toResponse(appDraftFacade.updateNeeds(appId, toNeeds(needs), expectedNeedsSha256));
    }

    private static <E, N> Map<String, N> toMap(
        List<E> entries, Function<E, String> getKey, Function<E, N> toNeed) {

        Map<String, N> needs = new LinkedHashMap<>();

        for (E entry : entries) {
            String key = getKey.apply(entry);

            if (needs.put(key, toNeed.apply(entry)) != null) {
                throw new ConfigurationException(
                    "The key '%s' is listed more than once".formatted(key),
                    AppErrorType.APP_BINDING_KEY_ALREADY_EXISTS);
            }
        }

        return needs;
    }

    static AppDataTableNeedLink toLink(String column, LinkNeed link) {
        return new AppDataTableNeedLink(
            column, link.tableName(), toList(link.columns(), AppDataTableNeedColumn::new), link.labelColumn());
    }

    static <E, N> List<E> toList(Map<String, N> needs, BiFunction<String, N, E> toEntry) {
        Map<String, N> sortedNeeds = new TreeMap<>(needs);

        return sortedNeeds.entrySet()
            .stream()
            .map(entry -> toEntry.apply(entry.getKey(), entry.getValue()))
            .toList();
    }

    static Map<String, AgentNeed> toAgentNeeds(List<AppAgentNeedInput> agents) {
        return toMap(
            agents, AppAgentNeedInput::key,
            agent -> new AgentNeed(toProjectUuid(agent.projectUuid()), agent.workflowUuid(), null));
    }

    private static AppNeeds toNeeds(AppNeedsInput needs) {
        return new AppNeeds(
            toMap(
                needs.workflows(), AppWorkflowNeed::key,
                need -> new WorkflowNeed(
                    toProjectUuid(need.projectUuid()), need.workflowUuid(), need.inputSchema(), need.outputSchema())),
            toMap(needs.tables(), AppDataTableNeedInput::key, AppDraftGraphQlController::toTableNeed),
            toMap(
                needs.connections(), AppConnectionNeed::key,
                need -> new ConnectionNeed(
                    need.componentName(), need.connectionVersion(), need.actionNames(), need.toolNames(),
                    need.proxyEnabled(), need.proxyAllowedMethods())),
            toMap(
                needs.apiCollections(), AppApiCollectionNeed::key,
                need -> new ApiCollectionNeed(need.name(), need.endpoints())),
            toAgentNeeds(needs.agents()));
    }

    private static UUID toProjectUuid(String projectUuid) {
        try {
            return UUID.fromString(projectUuid);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ConfigurationException(
                "Project %s not found".formatted(projectUuid), AppErrorType.APP_PROJECT_NOT_FOUND);
        }
    }

    private static AppDraftResponse toResponse(AppDraftDTO appDraft) {
        AppNeeds acceptedNeeds = appDraft.acceptedNeeds();

        return new AppDraftResponse(
            appDraft.appId(), appDraft.kind(), appDraft.accepted(),
            AppGraphQlMapper.toDateString(appDraft.acceptedDate()), toNeedsResponse(appDraft.needs()),
            appDraft.needsSha256(), appDraft.needsWithSchemasSha256(), appDraft.needsAccepted(),
            toProposalResponse(appDraft.proposal()),
            acceptedNeeds == null ? null : toNeedsResponse(acceptedNeeds), appDraft.acceptedNeedsSha256(),
            appDraft.sourceSha256(),
            appDraft.sourceAccepted(), appDraft.acceptedSourceSha256(), appDraft.gitRef(), appDraft.gitCommitSha(),
            appDraft.acceptedGitRef(), appDraft.acceptedGitCommitSha());
    }

    static AppNeedsResponse toNeedsResponse(AppNeeds needs) {
        return new AppNeedsResponse(
            toList(
                needs.workflows(),
                (key, need) -> new AppWorkflowNeed(
                    key, String.valueOf(need.projectUuid()), need.workflowUuid(), need.inputSchema(),
                    need.outputSchema())),
            toList(needs.tables(), AppDraftGraphQlController::toResponse),
            toList(
                needs.connections(),
                (key, need) -> new AppConnectionNeed(
                    key, need.componentName(), need.connectionVersion(), need.actionNames(), need.toolNames(),
                    need.proxyEnabled(), need.proxyAllowedMethods())),
            toList(
                needs.apiCollections(),
                (key, need) -> new AppApiCollectionNeed(key, need.name(), need.endpoints())),
            toList(
                needs.agents(),
                (key, need) -> new AppAgentNeedResponse(
                    key, String.valueOf(need.projectUuid()), need.workflowUuid(), need.label())));
    }

    private static @Nullable AppNeedsProposalResponse toProposalResponse(@Nullable AppNeedsProposalDTO proposal) {
        if (proposal == null) {
            return null;
        }

        return new AppNeedsProposalResponse(
            proposal.proposedBy(), AppGraphQlMapper.toDateString(proposal.proposedDate()));
    }

    private static AppDataTableNeedResponse toResponse(String key, TableNeed need) {
        return new AppDataTableNeedResponse(
            key, need.tableName(), toList(need.columns(), AppDataTableNeedColumn::new),
            List.copyOf(new TreeSet<>(need.operations())), need.ownerColumn(), need.writableColumns(),
            AppDataTableGraphQlController.toServerSetValueResponses(need.serverSetValues()),
            toList(need.links(), AppDraftGraphQlController::toLink));
    }

    private static TableNeed toTableNeed(AppDataTableNeedInput need) {
        return new TableNeed(
            need.tableName(), toMap(need.columns(), AppDataTableNeedColumn::name, AppDataTableNeedColumn::type),
            new LinkedHashSet<>(need.operations()), need.ownerColumn(), need.writableColumns(),
            AppDataTableGraphQlController.toServerSetValues(need.serverSetValues()), toLinkNeeds(need.links()));
    }

    private static Map<String, LinkNeed> toLinkNeeds(@Nullable List<AppDataTableNeedLink> links) {
        if (links == null) {
            return Map.of();
        }

        return toMap(
            links, AppDataTableNeedLink::column,
            link -> new LinkNeed(
                link.tableName(), toMap(link.columns(), AppDataTableNeedColumn::name, AppDataTableNeedColumn::type),
                link.labelColumn()));
    }

    public record AppAgentNeedInput(String key, String projectUuid, String workflowUuid) {
    }

    public record AppAgentNeedResponse(
        String key, String projectUuid, String workflowUuid, @Nullable String label) {
    }

    @SuppressFBWarnings("EI")
    public record AppApiCollectionNeed(String key, String name, List<String> endpoints) {
    }

    @SuppressFBWarnings("EI")
    public record AppConnectionNeed(
        String key, String componentName, int connectionVersion, List<String> actionNames, List<String> toolNames,
        boolean proxyEnabled, List<String> proxyAllowedMethods) {
    }

    public record AppDataTableNeedColumn(String name, ColumnType type) {
    }

    @SuppressFBWarnings("EI")
    public record AppDataTableNeedInput(
        String key, String tableName, List<AppDataTableNeedColumn> columns, List<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, List<AppServerSetValueInput> serverSetValues,
        @Nullable List<AppDataTableNeedLink> links) {
    }

    @SuppressFBWarnings("EI")
    public record AppDataTableNeedLink(
        String column, String tableName, List<AppDataTableNeedColumn> columns, String labelColumn) {
    }

    @SuppressFBWarnings("EI")
    public record AppDataTableNeedResponse(
        String key, String tableName, List<AppDataTableNeedColumn> columns, List<AppDataTableOperation> operations,
        @Nullable String ownerColumn, List<String> writableColumns, List<AppServerSetValueResponse> serverSetValues,
        List<AppDataTableNeedLink> links) {
    }

    @SuppressFBWarnings("EI")
    public record AppDraftResponse(
        long appId, AppKind kind, boolean accepted, @Nullable String acceptedDate, AppNeedsResponse needs,
        String needsSha256, String needsWithSchemasSha256, boolean needsAccepted,
        @Nullable AppNeedsProposalResponse proposal, @Nullable AppNeedsResponse acceptedNeeds,
        String acceptedNeedsSha256,
        @Nullable String sourceSha256, boolean sourceAccepted, @Nullable String acceptedSourceSha256,
        @Nullable String gitRef, @Nullable String gitCommitSha, @Nullable String acceptedGitRef,
        @Nullable String acceptedGitCommitSha) {
    }

    public record AppNeedsProposalResponse(String proposedBy, String proposedDate) {
    }

    @SuppressFBWarnings("EI")
    public record AppNeedsInput(
        List<AppWorkflowNeed> workflows, List<AppDataTableNeedInput> tables, List<AppConnectionNeed> connections,
        List<AppApiCollectionNeed> apiCollections, List<AppAgentNeedInput> agents) {
    }

    @SuppressFBWarnings("EI")
    public record AppNeedsResponse(
        List<AppWorkflowNeed> workflows, List<AppDataTableNeedResponse> tables, List<AppConnectionNeed> connections,
        List<AppApiCollectionNeed> apiCollections, List<AppAgentNeedResponse> agents) {
    }

    @SuppressFBWarnings("EI")
    public record AppWorkflowNeed(
        String key, String projectUuid, String workflowUuid, @Nullable Map<String, ?> inputSchema,
        @Nullable Map<String, ?> outputSchema) {
    }
}
