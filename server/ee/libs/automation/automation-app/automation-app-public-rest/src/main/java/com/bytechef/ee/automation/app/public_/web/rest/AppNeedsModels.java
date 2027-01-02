/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.public_.web.rest;

import com.bytechef.ee.automation.app.domain.AppColumnTypes;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsUpdateDTO;
import com.bytechef.ee.automation.app.dto.AppPreviewDTO;
import com.bytechef.ee.automation.app.dto.AppPublishReviewDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.AppServerSetValue;
import com.bytechef.ee.automation.app.needs.AppServerSetValueType;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppApiCollectionNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppCommitModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConfirmedNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConfirmedNeedsModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConnectionNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDataTableOperationModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDraftModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppKindModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppLinkNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppMissingNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedChoicesModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedKindModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPreviewModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPublishReviewModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppPublishReviewStateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppServerSetValueModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppTableNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppWorkflowNeedModel;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class AppNeedsModels {

    private AppNeedsModels() {
    }

    static AppNeedChoices toChoices(@Nullable AppNeedChoicesModel appNeedChoicesModel) {
        if (appNeedChoicesModel == null) {
            return AppNeedChoices.empty();
        }

        return new AppNeedChoices(
            orEmpty(appNeedChoicesModel.getTables()), orEmpty(appNeedChoicesModel.getConnections()),
            orEmpty(appNeedChoicesModel.getProjectDeployments()), orEmpty(appNeedChoicesModel.getApiCollections()),
            orEmpty(appNeedChoicesModel.getAgentProjectDeploymentIds()));
    }

    static AppNeeds toNeeds(AppNeedsModel appNeedsModel) {
        return new AppNeeds(
            toNeeds(appNeedsModel.getWorkflows(), AppNeedsModels::toWorkflowNeed),
            toNeeds(appNeedsModel.getTables(), AppNeedsModels::toTableNeed),
            toNeeds(appNeedsModel.getConnections(), AppNeedsModels::toConnectionNeed),
            toNeeds(
                appNeedsModel.getApiCollections(),
                need -> new ApiCollectionNeed(need.getName(), toList("endpoints", need.getEndpoints()))),
            toNeeds(
                getAgents(appNeedsModel),
                need -> new AgentNeed(toProjectUuid(need.getProjectUuid()), need.getWorkflowUuid(), null)));
    }

    static boolean isWithoutAgents(AppNeedsModel appNeedsModel) {
        return getAgents(appNeedsModel) == null;
    }

    static AppDraftModel toModel(AppNeedsUpdateDTO appNeedsUpdate) {
        return toModel(appNeedsUpdate.draft()).keptAgents(List.copyOf(appNeedsUpdate.keptAgents()));
    }

    static AppCommitModel toModel(AppCommitDTO appCommit) {
        return new AppCommitModel()
            .gitRef(appCommit.gitRef())
            .gitCommitSha(appCommit.gitCommitSha())
            .needsAccepted(appCommit.needsAccepted());
    }

    static AppDraftModel toModel(AppDraftDTO appDraft) {
        AppKind kind = appDraft.kind();
        AppNeeds acceptedNeeds = appDraft.acceptedNeeds();

        return new AppDraftModel()
            .appId(appDraft.appId())
            .kind(AppKindModel.valueOf(kind.name()))
            .accepted(appDraft.accepted())
            .acceptedDate(AppManagementModels.toOffsetDateTime(appDraft.acceptedDate()))
            .needs(toModel(appDraft.needs()))
            .needsSha256(appDraft.needsSha256())
            .needsAccepted(appDraft.needsAccepted())
            .acceptedNeeds(acceptedNeeds == null ? null : toModel(acceptedNeeds))
            .acceptedNeedsSha256(appDraft.acceptedNeedsSha256())
            .sourceSha256(appDraft.sourceSha256())
            .sourceAccepted(appDraft.sourceAccepted())
            .acceptedSourceSha256(appDraft.acceptedSourceSha256())
            .gitRef(appDraft.gitRef())
            .gitCommitSha(appDraft.gitCommitSha())
            .acceptedGitRef(appDraft.acceptedGitRef())
            .acceptedGitCommitSha(appDraft.acceptedGitCommitSha())
            .keptAgents(null);
    }

    static AppConfirmedNeedsModel toModel(ConfirmedNeedsDTO confirmedNeeds) {
        return new AppConfirmedNeedsModel()
            .appInstanceId(confirmedNeeds.appInstanceId())
            .needs(
                confirmedNeeds.needs()
                    .stream()
                    .map(AppNeedsModels::toModel)
                    .toList());
    }

    static AppMissingNeedModel toModel(MissingNeedDTO missingNeed) {
        return new AppMissingNeedModel()
            .kind(toKindModel(missingNeed.kind()))
            .key(missingNeed.key())
            .needHash(missingNeed.needHash())
            .need(new HashMap<>(missingNeed.need()))
            .label(missingNeed.label())
            .linkColumn(missingNeed.linkColumn());
    }

    static AppPreviewModel toModel(AppPreviewDTO appPreview) {
        return new AppPreviewModel()
            .appInstance(AppManagementModels.toModel(appPreview.appInstance()))
            .workflowProjectDeploymentId(appPreview.workflowProjectDeploymentId())
            .choices(toModel(appPreview.choices()))
            .missingNeeds(List.copyOf(appPreview.missingNeeds()));
    }

    static AppPublishReviewModel toModel(AppPublishReviewDTO appPublishReview) {
        AppPublishReviewDTO.State state = appPublishReview.state();

        return new AppPublishReviewModel()
            .appId(appPublishReview.appId())
            .name(appPublishReview.name())
            .state(AppPublishReviewStateModel.valueOf(state.name()))
            .details(appPublishReview.details())
            .needsAcceptedAfterSource(appPublishReview.needsAcceptedAfterSource())
            .contentKey(state == AppPublishReviewDTO.State.SOURCE_UNREAD ? null : appPublishReview.contentKey());
    }

    private static AppConfirmedNeedModel toModel(ConfirmedNeedDTO confirmedNeed) {
        return new AppConfirmedNeedModel()
            .kind(toKindModel(confirmedNeed.kind()))
            .key(confirmedNeed.key())
            .needHash(confirmedNeed.needHash())
            .need(new HashMap<>(confirmedNeed.need()))
            .fillingId(confirmedNeed.fillingId())
            .usedByLiveVersion(confirmedNeed.usedByLiveVersion())
            .liveNeeds(
                confirmedNeed.liveNeeds()
                    .stream()
                    .<Map<String, Object>>map(HashMap::new)
                    .toList());
    }

    private static AppNeedsModel toModel(AppNeeds needs) {
        AppNeedsModel appNeedsModel = new AppNeedsModel()
            .workflows(toModels(needs.workflows(), AppNeedsModels::toModel))
            .tables(toModels(needs.tables(), AppNeedsModels::toModel))
            .connections(toModels(needs.connections(), AppNeedsModels::toModel))
            .apiCollections(
                toModels(
                    needs.apiCollections(),
                    need -> new AppApiCollectionNeedModel()
                        .name(need.name())
                        .endpoints(List.copyOf(need.endpoints()))));

        Map<String, AgentNeed> agents = needs.agents();

        if (!agents.isEmpty()) {
            appNeedsModel.agents(toModels(agents, AppNeedsModels::toModel));
        }

        return appNeedsModel;
    }

    private static AppAgentNeedModel toModel(AgentNeed need) {
        return new AppAgentNeedModel()
            .projectUuid(String.valueOf(need.projectUuid()))
            .workflowUuid(need.workflowUuid())
            .label(need.label());
    }

    private static AppConnectionNeedModel toModel(ConnectionNeed need) {
        return new AppConnectionNeedModel()
            .componentName(need.componentName())
            .connectionVersion(need.connectionVersion())
            .actionNames(List.copyOf(need.actionNames()))
            .toolNames(List.copyOf(need.toolNames()))
            .proxyEnabled(need.proxyEnabled())
            .proxyAllowedMethods(List.copyOf(need.proxyAllowedMethods()));
    }

    private static AppTableNeedModel toModel(TableNeed need) {
        Map<String, String> columns = toColumnModels(need.columns());

        Map<String, LinkNeed> links = need.links();

        Map<String, AppServerSetValueModel> serverSetValues = new TreeMap<>();

        need.serverSetValues()
            .forEach((column, serverSetValue) -> serverSetValues.put(column, toModel(serverSetValue)));

        return new AppTableNeedModel()
            .tableName(need.tableName())
            .columns(columns)
            .operations(
                new TreeSet<>(need.operations())
                    .stream()
                    .map(operation -> AppDataTableOperationModel.valueOf(operation.name()))
                    .toList())
            .ownerColumn(need.ownerColumn())
            .writableColumns(List.copyOf(need.writableColumns()))
            .serverSetValues(serverSetValues)
            .links(toModels(links, AppNeedsModels::toModel));
    }

    private static AppLinkNeedModel toModel(LinkNeed link) {
        return new AppLinkNeedModel()
            .tableName(link.tableName())
            .columns(toColumnModels(link.columns()))
            .labelColumn(link.labelColumn());
    }

    private static Map<String, String> toColumnModels(Map<String, ColumnType> columns) {
        Map<String, String> columnModels = new TreeMap<>();

        columns.forEach((name, columnType) -> columnModels.put(name, columnType.name()));

        return columnModels;
    }

    private static AppServerSetValueModel toModel(AppServerSetValue serverSetValue) {
        AppServerSetValueType type = serverSetValue.type();

        return new AppServerSetValueModel()
            .type(AppServerSetValueModel.TypeEnum.valueOf(type.name()))
            .value(serverSetValue.value());
    }

    private static AppWorkflowNeedModel toModel(WorkflowNeed need) {
        Map<String, ?> inputSchema = need.inputSchema();
        Map<String, ?> outputSchema = need.outputSchema();

        return new AppWorkflowNeedModel()
            .projectUuid(String.valueOf(need.projectUuid()))
            .workflowUuid(need.workflowUuid())
            .inputSchema(inputSchema == null ? null : new HashMap<>(inputSchema))
            .outputSchema(outputSchema == null ? null : new HashMap<>(outputSchema));
    }

    private static <M, N> Map<String, M> toModels(Map<String, N> needs, Function<N, M> toModel) {
        Map<String, M> models = new TreeMap<>();

        needs.forEach((key, need) -> models.put(key, toModel.apply(need)));

        return models;
    }

    private static <M, N> Map<String, N> toNeeds(@Nullable Map<String, M> models, Function<M, N> toNeed) {
        Map<String, N> needs = new LinkedHashMap<>();

        if (models != null) {
            models.forEach((key, model) -> {
                if (model == null) {
                    throw newInvalidNeedsException("The need '%s' is empty".formatted(key));
                }

                needs.put(key, toNeed.apply(model));
            });
        }

        return needs;
    }

    private static @Nullable Map<String, AppAgentNeedModel> getAgents(AppNeedsModel appNeedsModel) {
        JsonNullable<Map<String, AppAgentNeedModel>> agents = appNeedsModel.getAgents();

        return agents == null ? null : agents.orElse(null);
    }

    private static AppNeedKindModel toKindModel(String kind) {
        StringBuilder sb = new StringBuilder();

        for (char character : kind.toCharArray()) {
            if (Character.isUpperCase(character)) {
                sb.append('_');
            }

            sb.append(Character.toUpperCase(character));
        }

        return AppNeedKindModel.valueOf(sb.toString());
    }

    private static ConfigurationException newInvalidNeedsException(String message) {
        return new ConfigurationException(message, AppErrorType.APP_NEEDS_INVALID);
    }

    private static Map<String, ColumnType> toColumnTypes(
        @Nullable Map<String, String> columnModels, UnaryOperator<String> toMissingTypeMessage,
        BinaryOperator<String> toUnknownTypeMessage) {

        Map<String, ColumnType> columns = new LinkedHashMap<>();

        if (columnModels != null) {
            columnModels.forEach((column, type) -> {
                if (type == null) {
                    throw newInvalidNeedsException(toMissingTypeMessage.apply(column));
                }

                String columnTypeName = type.toUpperCase(Locale.ROOT);

                ColumnType columnType = AppColumnTypes.TYPES.stream()
                    .filter(appColumnType -> columnTypeName.equals(appColumnType.name()))
                    .findFirst()
                    .orElseThrow(() -> newInvalidNeedsException(toUnknownTypeMessage.apply(column, type)));

                columns.put(column, columnType);
            });
        }

        return columns;
    }

    private static Map<String, LinkNeed> toLinkNeeds(
        String tableName, @Nullable Map<String, AppLinkNeedModel> linkModels) {

        Map<String, LinkNeed> links = new LinkedHashMap<>();

        if (linkModels != null) {
            linkModels.forEach((linkColumn, link) -> {
                if (link == null) {
                    throw newInvalidNeedsException(
                        "The link column '%s' of table '%s' has an empty entry in links".formatted(
                            linkColumn, tableName));
                }

                Map<String, ColumnType> columns = toColumnTypes(
                    link.getColumns(),
                    column -> "The link column '%s' lists '%s' without a type".formatted(linkColumn, column),
                    (column, type) -> "The link column '%s' lists '%s' with the unknown type '%s'".formatted(
                        linkColumn, column, type));

                links.put(linkColumn, new LinkNeed(link.getTableName(), columns, link.getLabelColumn()));
            });
        }

        return links;
    }

    private static ConnectionNeed toConnectionNeed(AppConnectionNeedModel need) {
        Boolean proxyEnabled = need.getProxyEnabled();

        return new ConnectionNeed(
            need.getComponentName(), need.getConnectionVersion(), toList("actionNames", need.getActionNames()),
            toList("toolNames", need.getToolNames()), Boolean.TRUE.equals(proxyEnabled),
            toList("proxyAllowedMethods", need.getProxyAllowedMethods()));
    }

    private static <T> List<T> toList(String name, @Nullable List<T> values) {
        if (values == null) {
            return List.of();
        }

        if (values.stream()
            .anyMatch(Objects::isNull)) {

            throw newInvalidNeedsException("The list '%s' has an empty value".formatted(name));
        }

        return List.copyOf(values);
    }

    private static UUID toProjectUuid(String projectUuid) {
        try {
            return UUID.fromString(projectUuid);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw newInvalidNeedsException("The projectUuid '%s' is not a UUID".formatted(projectUuid));
        }
    }

    private static @Nullable Map<String, Object> toSchema(@Nullable Map<String, Object> schema) {
        return schema == null || schema.isEmpty() ? null : schema;
    }

    private static AppServerSetValue toServerSetValue(AppServerSetValueModel serverSetValue) {
        AppServerSetValueModel.TypeEnum type = serverSetValue.getType();
        JsonNullable<Object> value = serverSetValue.getValue();

        return new AppServerSetValue(
            AppServerSetValueType.valueOf(type.name()), value != null && value.isPresent() ? value.get() : null);
    }

    private static TableNeed toTableNeed(AppTableNeedModel need) {
        String tableName = need.getTableName();
        Map<String, ColumnType> columns = toColumnTypes(
            need.getColumns(), column -> "Column '%s' of table '%s' has no type".formatted(column, tableName),
            (column, type) -> "Column '%s' of table '%s' has the unknown type '%s'".formatted(column, tableName, type));

        Set<AppDataTableOperation> operations = new LinkedHashSet<>();

        for (AppDataTableOperationModel operation : toList("operations", need.getOperations())) {
            operations.add(AppDataTableOperation.valueOf(operation.name()));
        }

        Map<String, AppServerSetValue> serverSetValues = new LinkedHashMap<>();
        Map<String, AppServerSetValueModel> serverSetValueModels = need.getServerSetValues();

        if (serverSetValueModels != null) {
            serverSetValueModels.forEach((column, value) -> {
                if (value == null) {
                    throw newInvalidNeedsException(
                        "Column '%s' of table '%s' has no server-set value".formatted(column, tableName));
                }

                serverSetValues.put(column, toServerSetValue(value));
            });
        }

        return new TableNeed(
            tableName, columns, operations, need.getOwnerColumn(), toList("writableColumns", need.getWritableColumns()),
            serverSetValues, toLinkNeeds(tableName, need.getLinks()));
    }

    private static WorkflowNeed toWorkflowNeed(AppWorkflowNeedModel need) {
        return new WorkflowNeed(
            toProjectUuid(need.getProjectUuid()), need.getWorkflowUuid(), toSchema(need.getInputSchema()),
            toSchema(need.getOutputSchema()));
    }

    private static Map<String, Long> orEmpty(@Nullable Map<String, Long> values) {
        return values == null ? Map.of() : Map.copyOf(values);
    }
}
