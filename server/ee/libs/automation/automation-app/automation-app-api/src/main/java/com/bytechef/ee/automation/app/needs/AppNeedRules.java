/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.ConnectionNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.data.table.domain.ColumnType;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class AppNeedRules {

    public static final String AGENT = "agent";
    public static final String API_COLLECTION = "apiCollection";
    public static final String CONNECTION = "connection";
    public static final String TABLE = "table";
    public static final String WORKFLOW = "workflow";

    private AppNeedRules() {
    }

    public static String hash(AppNeeds needs) {
        return toSha256(toCanonicalForm(needs));
    }

    public static String hashWithSchemas(AppNeeds needs) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("needs", toCanonicalForm(needs));
        canonicalForm.put("schemas", toCanonicalMap(needs.workflows(), AppNeedRules::toCanonicalSchemas));

        return toSha256(canonicalForm);
    }

    public static String hash(AgentNeed need) {
        return toSha256(toCanonicalForm(need));
    }

    public static String hash(ApiCollectionNeed need) {
        return toSha256(toCanonicalForm(need));
    }

    public static String hash(ConnectionNeed need) {
        return toSha256(toCanonicalForm(need));
    }

    public static String hash(TableNeed need) {
        return toSha256(toCanonicalForm(need));
    }

    public static String hash(WorkflowNeed need) {
        return toSha256(toCanonicalForm(need));
    }

    public static boolean isWithin(AgentNeed need, AgentNeed confirmedNeed) {
        return Objects.equals(need.projectUuid(), confirmedNeed.projectUuid()) &&
            Objects.equals(need.workflowUuid(), confirmedNeed.workflowUuid());
    }

    public static boolean isWithin(ApiCollectionNeed need, ApiCollectionNeed confirmedNeed) {
        return Objects.equals(need.name(), confirmedNeed.name()) &&
            containsAll(confirmedNeed.endpoints(), need.endpoints());
    }

    public static boolean isWithin(ConnectionNeed need, ConnectionNeed confirmedNeed) {
        return Objects.equals(need.componentName(), confirmedNeed.componentName()) &&
            need.connectionVersion() == confirmedNeed.connectionVersion() &&
            containsAll(confirmedNeed.actionNames(), need.actionNames()) &&
            containsAll(confirmedNeed.toolNames(), need.toolNames()) &&
            (!need.proxyEnabled() || confirmedNeed.proxyEnabled()) &&
            containsAll(confirmedNeed.proxyAllowedMethods(), need.proxyAllowedMethods());
    }

    public static boolean isWithin(TableNeed need, TableNeed confirmedNeed) {
        return Objects.equals(need.tableName(), confirmedNeed.tableName()) &&
            areColumnsWithin(need, confirmedNeed) &&
            containsAll(confirmedNeed.operations(), need.operations()) &&
            isOwnerColumnEqualOrAdded(need, confirmedNeed) &&
            containsAll(confirmedNeed.writableColumns(), need.writableColumns()) &&
            Objects.equals(
                toCanonicalValues(need.serverSetValues()), toCanonicalValues(confirmedNeed.serverSetValues()))
            &&
            areLinksWithin(need.links(), confirmedNeed.links());
    }

    public static boolean isWithin(WorkflowNeed need, WorkflowNeed confirmedNeed) {
        return Objects.equals(need.projectUuid(), confirmedNeed.projectUuid()) &&
            Objects.equals(need.workflowUuid(), confirmedNeed.workflowUuid());
    }

    public static Optional<Confirmed<AgentNeed>> match(
        AgentNeed need, List<Confirmed<AgentNeed>> confirmedNeeds, UUID appProjectUuid) {

        boolean filled = !Objects.equals(need.projectUuid(), appProjectUuid);

        return match(need, filterFilled(confirmedNeeds, filled), AppNeedRules::isWithin);
    }

    public static Optional<Confirmed<ApiCollectionNeed>> match(
        ApiCollectionNeed need, List<Confirmed<ApiCollectionNeed>> confirmedNeeds) {

        return match(need, filterFilled(confirmedNeeds, true), AppNeedRules::isWithin);
    }

    public static Optional<Confirmed<ConnectionNeed>> match(
        ConnectionNeed need, List<Confirmed<ConnectionNeed>> confirmedNeeds) {

        return match(need, filterFilled(confirmedNeeds, true), AppNeedRules::isWithin);
    }

    public static Optional<Confirmed<TableNeed>> match(
        TableNeed need, List<Confirmed<TableNeed>> confirmedNeeds) {

        return match(need, filterFilled(confirmedNeeds, true), AppNeedRules::isWithin);
    }

    public static Optional<Confirmed<WorkflowNeed>> match(
        WorkflowNeed need, List<Confirmed<WorkflowNeed>> confirmedNeeds, UUID appProjectUuid) {

        boolean filled = !Objects.equals(need.projectUuid(), appProjectUuid);

        return match(need, filterFilled(confirmedNeeds, filled), AppNeedRules::isWithin);
    }

    public static Map<String, Long> getLinkedDataTableIds(TableNeed need, Confirmed<TableNeed> confirmed) {
        Map<String, Long> confirmedDataTableIds = confirmed.linkedDataTableIds();
        TableNeed confirmedNeed = confirmed.need();
        Map<String, LinkNeed> confirmedLinks = confirmedNeed.links();
        Map<String, Long> linkedDataTableIds = new HashMap<>();
        Map<String, LinkNeed> links = need.links();

        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            String linkColumn = entry.getKey();
            Long confirmedDataTableId = confirmedDataTableIds.get(linkColumn);

            if (confirmedDataTableId != null && isLinkWithin(entry.getValue(), confirmedLinks.get(linkColumn))) {
                linkedDataTableIds.put(linkColumn, confirmedDataTableId);
            }
        }

        return linkedDataTableIds;
    }

    public static <T> boolean isSameFilling(T need, Confirmed<T> confirmed, Confirmed<T> otherConfirmed) {
        if (!Objects.equals(confirmed.fillingId(), otherConfirmed.fillingId())) {
            return false;
        }

        if (need instanceof TableNeed tableNeed) {
            Map<String, LinkNeed> links = tableNeed.links();
            Map<String, Long> linkedDataTableIds = confirmed.linkedDataTableIds();
            Map<String, Long> otherLinkedDataTableIds = otherConfirmed.linkedDataTableIds();

            for (String linkColumn : links.keySet()) {
                if (!Objects.equals(linkedDataTableIds.get(linkColumn), otherLinkedDataTableIds.get(linkColumn))) {
                    return false;
                }
            }
        }

        return true;
    }

    public static List<MissingNeed> missingNeeds(
        AppNeeds needs, ConfirmedNeeds confirmedNeeds, UUID appProjectUuid,
        BiFunction<TableNeed, Confirmed<TableNeed>, @Nullable String> findMovedLinkColumn) {

        List<MissingNeed> missingNeeds = new ArrayList<>();

        addMissing(
            missingNeeds, WORKFLOW, "workflow", needs.workflows(), confirmedNeeds.workflows(),
            (need, confirmedRows) -> match(need, confirmedRows, appProjectUuid), AppNeedRules::hash,
            (need, confirmed) -> null);
        addMissing(
            missingNeeds, AGENT, "agent", needs.agents(), confirmedNeeds.agents(),
            (need, confirmedRows) -> match(need, confirmedRows, appProjectUuid), AppNeedRules::hash,
            (need, confirmed) -> null);
        addMissing(
            missingNeeds, TABLE, "table", needs.tables(), confirmedNeeds.tables(), AppNeedRules::match,
            AppNeedRules::hash, findMovedLinkColumn);
        addMissing(
            missingNeeds, CONNECTION, "connection", needs.connections(), confirmedNeeds.connections(),
            AppNeedRules::match, AppNeedRules::hash, (need, confirmed) -> null);
        addMissing(
            missingNeeds, API_COLLECTION, "API collection", needs.apiCollections(), confirmedNeeds.apiCollections(),
            AppNeedRules::match, AppNeedRules::hash, (need, confirmed) -> null);

        return missingNeeds;
    }

    private static <T> void addMissing(
        List<MissingNeed> missingNeeds, String kind, String kindLabel, Map<String, T> needs,
        Map<String, List<Confirmed<T>>> confirmedNeeds, BiFunction<T, List<Confirmed<T>>, Optional<Confirmed<T>>> match,
        Function<T, String> hash, BiFunction<T, Confirmed<T>, @Nullable String> findMovedLinkColumn) {

        for (Map.Entry<String, T> entry : new TreeMap<>(needs).entrySet()) {
            String key = entry.getKey();
            T need = entry.getValue();

            Optional<Confirmed<T>> confirmedNeed = match.apply(need, confirmedNeeds.getOrDefault(key, List.of()));

            String movedLinkColumn = confirmedNeed.isEmpty()
                ? null : findMovedLinkColumn.apply(need, confirmedNeed.get());

            if (confirmedNeed.isEmpty() || movedLinkColumn != null) {
                missingNeeds.add(
                    new MissingNeed(kind, key, hash.apply(need), need, kindLabel + " " + key, movedLinkColumn));
            }
        }
    }

    private static boolean areColumnsWithin(TableNeed need, TableNeed confirmedNeed) {
        Set<?> columns = need.columns()
            .entrySet();
        Set<?> confirmedColumns = confirmedNeed.columns()
            .entrySet();

        return containsAll(confirmedColumns, columns);
    }

    private static boolean areLinksWithin(Map<String, LinkNeed> links, Map<String, LinkNeed> confirmedLinks) {
        for (Map.Entry<String, LinkNeed> entry : links.entrySet()) {
            if (!isLinkWithin(entry.getValue(), confirmedLinks.get(entry.getKey()))) {
                return false;
            }
        }

        return true;
    }

    private static boolean containsAll(Collection<?> confirmedValues, Collection<?> values) {
        return new HashSet<>(confirmedValues).containsAll(values);
    }

    private static <T> List<Confirmed<T>> filterFilled(List<Confirmed<T>> confirmedNeeds, boolean filled) {
        return confirmedNeeds.stream()
            .filter(confirmedNeed -> filled ? confirmedNeed.fillingId() != null : confirmedNeed.fillingId() == null)
            .toList();
    }

    private static boolean isLinkWithin(@Nullable LinkNeed link, @Nullable LinkNeed confirmedLink) {
        if (link == null || confirmedLink == null) {
            return false;
        }

        Map<String, ColumnType> columns = link.columns();
        Map<String, ColumnType> confirmedColumns = confirmedLink.columns();

        return Objects.equals(link.tableName(), confirmedLink.tableName()) &&
            Objects.equals(link.labelColumn(), confirmedLink.labelColumn()) &&
            containsAll(confirmedColumns.entrySet(), columns.entrySet());
    }

    private static boolean isOwnerColumnEqualOrAdded(TableNeed need, TableNeed confirmedNeed) {
        String confirmedOwnerColumn = confirmedNeed.ownerColumn();

        return confirmedOwnerColumn == null || confirmedOwnerColumn.equals(need.ownerColumn());
    }

    private static Map<String, Object> toCanonicalForm(Object need) {
        return switch (need) {
            case AgentNeed agentNeed -> toCanonicalForm(agentNeed);
            case ApiCollectionNeed apiCollectionNeed -> toCanonicalForm(apiCollectionNeed);
            case AppNeeds needs -> toCanonicalForm(needs);
            case ConnectionNeed connectionNeed -> toCanonicalForm(connectionNeed);
            case TableNeed tableNeed -> toCanonicalForm(tableNeed);
            case WorkflowNeed workflowNeed -> toCanonicalForm(workflowNeed);
            default -> throw new IllegalArgumentException("Not a need of an app: " + need.getClass());
        };
    }

    private static Map<String, Object> toCanonicalForm(AgentNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("projectUuid", String.valueOf(need.projectUuid()));
        canonicalForm.put("workflowUuid", need.workflowUuid());

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(ApiCollectionNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("endpoints", sort(need.endpoints()));
        canonicalForm.put("name", need.name());

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(AppNeeds needs) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        Map<String, AgentNeed> agents = needs.agents();

        if (!agents.isEmpty()) {
            canonicalForm.put("agents", toCanonicalMap(agents, AppNeedRules::toCanonicalForm));
        }

        canonicalForm.put("apiCollections", toCanonicalMap(needs.apiCollections(), AppNeedRules::toCanonicalForm));
        canonicalForm.put("connections", toCanonicalMap(needs.connections(), AppNeedRules::toCanonicalForm));
        canonicalForm.put("tables", toCanonicalMap(needs.tables(), AppNeedRules::toCanonicalForm));
        canonicalForm.put("workflows", toCanonicalMap(needs.workflows(), AppNeedRules::toCanonicalForm));

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(ConnectionNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("actionNames", sort(need.actionNames()));
        canonicalForm.put("componentName", need.componentName());
        canonicalForm.put("connectionVersion", need.connectionVersion());
        canonicalForm.put("proxyAllowedMethods", sort(need.proxyAllowedMethods()));
        canonicalForm.put("proxyEnabled", need.proxyEnabled());
        canonicalForm.put("toolNames", sort(need.toolNames()));

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(LinkNeed link) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("columns", toCanonicalMap(link.columns(), AppNeedRules::toCanonicalType));

        String labelColumn = link.labelColumn();

        if (labelColumn != null) {
            canonicalForm.put("labelColumn", labelColumn);
        }

        canonicalForm.put("tableName", link.tableName());

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(TableNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("columns", toCanonicalMap(need.columns(), Enum::name));

        Map<String, LinkNeed> links = need.links();

        if (!links.isEmpty()) {
            canonicalForm.put("links", toCanonicalMap(links, AppNeedRules::toCanonicalLink));
        }

        canonicalForm.put(
            "operations",
            sort(
                need.operations()
                    .stream()
                    .map(Enum::name)
                    .toList()));

        String ownerColumn = need.ownerColumn();

        if (ownerColumn != null) {
            canonicalForm.put("ownerColumn", ownerColumn);
        }

        canonicalForm.put("serverSetValues", toCanonicalValues(need.serverSetValues()));
        canonicalForm.put("tableName", need.tableName());
        canonicalForm.put("writableColumns", sort(need.writableColumns()));

        return canonicalForm;
    }

    private static Map<String, Object> toCanonicalForm(WorkflowNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        canonicalForm.put("projectUuid", String.valueOf(need.projectUuid()));
        canonicalForm.put("workflowUuid", need.workflowUuid());

        return canonicalForm;
    }

    private static @Nullable Object toCanonicalLink(@Nullable LinkNeed link) {
        return link == null ? null : toCanonicalForm(link);
    }

    private static <T> Map<String, Object> toCanonicalMap(Map<String, T> values, Function<T, Object> toCanonicalForm) {
        Map<String, Object> canonicalMap = new TreeMap<>();

        for (Map.Entry<String, T> entry : values.entrySet()) {
            canonicalMap.put(entry.getKey(), toCanonicalForm.apply(entry.getValue()));
        }

        return canonicalMap;
    }

    private static @Nullable Object toCanonicalType(@Nullable ColumnType columnType) {
        return columnType == null ? null : columnType.name();
    }

    private static Map<String, Object> toCanonicalValues(Map<String, AppServerSetValue> serverSetValues) {
        return toCanonicalMap(serverSetValues, serverSetValue -> {
            AppServerSetValueType type = serverSetValue.type();
            Object value = serverSetValue.value();

            Map<String, Object> canonicalValue = new TreeMap<>();

            canonicalValue.put("type", type.name());

            if (value != null) {
                canonicalValue.put("value", toCanonicalValue(value));
            }

            return canonicalValue;
        });
    }

    private static @Nullable Object toCanonicalSchema(@Nullable Object schema) {
        if (schema instanceof Map<?, ?> map) {
            Map<String, @Nullable Object> canonicalSchema = new TreeMap<>();

            for (Map.Entry<?, ?> entry : map.entrySet()) {
                canonicalSchema.put(String.valueOf(entry.getKey()), toCanonicalSchema(entry.getValue()));
            }

            return canonicalSchema;
        }

        if (schema instanceof List<?> list) {
            return list.stream()
                .map(AppNeedRules::toCanonicalSchema)
                .toList();
        }

        return schema;
    }

    private static Map<String, Object> toCanonicalSchemas(WorkflowNeed need) {
        Map<String, Object> canonicalForm = new TreeMap<>();

        Object inputSchema = toCanonicalSchema(need.inputSchema());

        if (inputSchema != null) {
            canonicalForm.put("inputSchema", inputSchema);
        }

        Object outputSchema = toCanonicalSchema(need.outputSchema());

        if (outputSchema != null) {
            canonicalForm.put("outputSchema", outputSchema);
        }

        return canonicalForm;
    }

    private static Object toCanonicalValue(Object value) {
        if (value instanceof Number) {
            BigDecimal number = new BigDecimal(String.valueOf(value));
            BigDecimal strippedNumber = number.stripTrailingZeros();

            return Map.of("number", strippedNumber.toPlainString());
        }

        return value;
    }

    private static <T> Optional<Confirmed<T>> match(
        T need, List<Confirmed<T>> confirmedNeeds, BiPredicate<T, T> isWithin) {

        Map<String, Object> canonicalNeed = toCanonicalForm(need);

        List<Confirmed<T>> candidates = confirmedNeeds.stream()
            .filter(confirmed -> canonicalNeed.equals(toCanonicalForm(confirmed.need())))
            .toList();

        if (candidates.isEmpty()) {
            candidates = confirmedNeeds.stream()
                .filter(confirmed -> isWithin.test(need, confirmed.need()))
                .toList();
        }

        if (candidates.isEmpty()) {
            return Optional.empty();
        }

        Confirmed<T> firstCandidate = candidates.getFirst();

        boolean sameFilling = candidates.stream()
            .allMatch(candidate -> isSameFilling(need, firstCandidate, candidate));

        return sameFilling ? Optional.of(firstCandidate) : Optional.empty();
    }

    private static List<String> sort(Collection<String> values) {
        return List.copyOf(new TreeSet<>(values));
    }

    private static String toSha256(Map<String, Object> canonicalForm) {
        String json = JsonUtils.write(canonicalForm);

        return AppHashes.toSha256(json.getBytes(StandardCharsets.UTF_8));
    }

    public record MissingNeed(
        String kind, String key, String needHash, Object need, String label, @Nullable String linkColumn) {

    }
}
