/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.promotion;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.service.ProjectDeploymentService;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.domain.AppUserAuthMode;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.facade.AppDataTableBindingRules;
import com.bytechef.ee.automation.app.facade.AppLinkedTables;
import com.bytechef.ee.automation.app.facade.AppNeedFillings;
import com.bytechef.ee.automation.app.facade.AppProjectDeployments;
import com.bytechef.ee.automation.app.needs.AppDataTableOperation;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds;
import com.bytechef.ee.automation.app.needs.ConfirmedNeeds.Confirmed;
import com.bytechef.ee.automation.app.security.AppInstanceClients;
import com.bytechef.ee.automation.app.service.AppInstanceService;
import com.bytechef.ee.automation.app.service.AppService;
import com.bytechef.ee.automation.app.service.AppVersionService;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.ee.automation.promotion.contributor.ProjectDeploymentPromotionExtension;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.util.PromotionEnvironmentUtils;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class AppProjectDeploymentPromotionExtension implements ProjectDeploymentPromotionExtension {

    private static final String AGENT = "agent";
    private static final String API_COLLECTION = "API collection";
    private static final String APP = "App";
    private static final String CONNECTION = "connection";
    private static final String DATA_TABLE_RESOURCE_TYPE = "DATA_TABLE";
    private static final String TABLE = "table";
    private static final String WORKFLOW = "workflow";

    private final AppInstanceClients appInstanceClients;
    private final AppInstanceService appInstanceService;
    private final AppLinkedTables appLinkedTables;
    private final AppNeedFillings appNeedFillings;
    private final AppProjectDeployments appProjectDeployments;
    private final AppService appService;
    private final AppVersionService appVersionService;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;
    private final ProjectDeploymentService projectDeploymentService;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public AppProjectDeploymentPromotionExtension(
        AppInstanceClients appInstanceClients, AppInstanceService appInstanceService, AppLinkedTables appLinkedTables,
        AppNeedFillings appNeedFillings,
        AppProjectDeployments appProjectDeployments, AppService appService, AppVersionService appVersionService,
        ObjectProvider<DataTableService> dataTableServiceProvider, ProjectDeploymentService projectDeploymentService,
        ProjectService projectService) {

        this.appInstanceClients = appInstanceClients;
        this.appInstanceService = appInstanceService;
        this.appLinkedTables = appLinkedTables;
        this.appNeedFillings = appNeedFillings;
        this.appProjectDeployments = appProjectDeployments;
        this.appService = appService;
        this.appVersionService = appVersionService;
        this.dataTableServiceProvider = dataTableServiceProvider;
        this.projectDeploymentService = projectDeploymentService;
        this.projectService = projectService;
    }

    @Override
    public List<String> getDataTableNames(
        long projectId, int projectVersion, @Nullable Long sourceProjectDeploymentId) {

        Set<String> dataTableNames = new LinkedHashSet<>();

        for (AppVersion appVersion : appVersionService.getProjectAppVersions(projectId, projectVersion)) {
            AppNeeds needs = appVersion.getNeeds();
            ConfirmedNeeds confirmedNeeds = sourceProjectDeploymentId == null
                ? emptyConfirmedNeeds() : getConfirmedNeeds(appVersion.getAppId(), sourceProjectDeploymentId);

            for (Map.Entry<String, TableNeed> entry : new TreeMap<>(needs.tables()).entrySet()) {
                TableNeed need = entry.getValue();
                Map<String, List<Confirmed<TableNeed>>> confirmedTables = confirmedNeeds.tables();

                dataTableNames.add(
                    AppNeedRules.match(need, confirmedTables.getOrDefault(entry.getKey(), List.of()))
                        .flatMap(confirmed -> fetchDataTableName(confirmed.fillingId(), sourceProjectDeploymentId))
                        .orElse(need.tableName()));
            }
        }

        return List.copyOf(dataTableNames);
    }

    @Override
    public Preview preview(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion, List<PromotionDependency> dependencies) {

        ProjectDeployment source = projectDeploymentService.getProjectDeployment(sourceProjectDeploymentId);
        long projectId = Objects.requireNonNull(source.getProjectId(), "projectId");

        List<AppVersion> appVersions = appVersionService.getProjectAppVersions(projectId, projectVersion);
        List<AppInstance> targetAppInstances = getAppInstances(targetProjectDeploymentId);

        if ((appVersions.isEmpty() && targetAppInstances.isEmpty())
            || appProjectDeployments.isFeatureOwned(projectId)) {
            return Preview.empty();
        }

        Integer targetProjectVersion = getProjectVersion(targetProjectDeploymentId);
        Project project = projectService.getProject(projectId);
        String environmentName = PromotionEnvironmentUtils.displayName(targetEnvironment);

        List<PromotionChange> changes = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        if (appProjectDeployments.isAppDeployMissing(projectId, targetProjectVersion, projectVersion,
            targetEnvironment)) {

            warnings.add(
                "The version or the one it replaces has apps, so promoting it needs APP_DEPLOY in %s."
                    .formatted(environmentName));
        }

        Map<Long, AppInstance> targetAppInstancesByAppId = new HashMap<>();

        targetAppInstances.forEach(appInstance -> targetAppInstancesByAppId.put(appInstance.getAppId(), appInstance));

        Map<Long, AppNeeds> targetNeedsByAppId = getNeedsByAppId(projectId, targetProjectVersion);
        NeedContext needContext = new NeedContext(
            source, targetEnvironment, UUID.fromString(Objects.requireNonNull(project.getUuid(), "uuid")),
            project.getWorkspaceId(), getDataTableIds(dependencies, true),
            getDataTableIds(dependencies, false));

        for (AppVersion appVersion : appVersions) {
            App app = appService.getApp(appVersion.getAppId());
            AppInstance targetAppInstance = targetAppInstancesByAppId.get(app.getId());

            NeedStates needStates = getNeedStates(
                appVersion.getNeeds(), targetNeedsByAppId.getOrDefault(app.getId(), AppNeeds.empty()),
                getConfirmedNeeds(app.getId(), sourceProjectDeploymentId),
                targetAppInstance == null ? emptyConfirmedNeeds() : appNeedFillings.getConfirmedNeeds(
                    targetAppInstance.getId()),
                needContext, getTableVisitors(app, targetAppInstance));

            if (targetAppInstance == null || !Objects.equals(targetProjectVersion, projectVersion)) {
                changes.add(
                    new PromotionChange(
                        targetAppInstance == null ? Kind.CREATE : Kind.UPDATE, APP, app.getUuid(), project.getName(),
                        app.getName(), toDetail(targetAppInstance == null, needStates, environmentName), false));
            }

            if (needStates.hasMissingNeeds()) {
                warnings.add(
                    "App \"%s\" needs what is not confirmed in %s: %s. Someone with APP_MANAGE confirms it there."
                        .formatted(
                            app.getName(), environmentName,
                            String.join(", ", needStates.suggestedMissingNeeds())));
            }

            String conflict = needStates.conflict();

            if (conflict != null) {
                warnings.add(
                    "App \"%s\" cannot use the tables confirmed for it in %s: %s".formatted(
                        app.getName(), environmentName, conflict));
            }
        }

        if (!Objects.equals(targetProjectVersion, projectVersion)) {
            addDroppedApps(changes, appVersions, targetAppInstances, targetNeedsByAppId, project.getName());
        }

        return new Preview(changes, warnings, getFingerprints(targetAppInstances));
    }

    @Override
    public void validate(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion) {

        ProjectDeployment source = projectDeploymentService.getProjectDeployment(sourceProjectDeploymentId);

        appProjectDeployments.checkAppDeploy(
            Objects.requireNonNull(source.getProjectId(), "projectId"), getProjectVersion(targetProjectDeploymentId),
            projectVersion, targetProjectDeploymentId, targetEnvironment,
            PromotionEnvironmentUtils.displayName(targetEnvironment));
    }

    private void addDroppedApps(
        List<PromotionChange> changes, List<AppVersion> appVersions, List<AppInstance> targetAppInstances,
        Map<Long, AppNeeds> targetNeedsByAppId, String projectName) {

        Set<Long> appIds = new HashSet<>();

        appVersions.forEach(appVersion -> appIds.add(appVersion.getAppId()));

        for (AppInstance appInstance : targetAppInstances) {
            long appId = appInstance.getAppId();

            if (appIds.contains(appId) || !targetNeedsByAppId.containsKey(appId)) {
                continue;
            }

            App app = appService.getApp(appId);

            changes.add(
                new PromotionChange(
                    Kind.UPDATE, APP, app.getUuid(), projectName, app.getName(), "No longer in this version", false));
        }
    }

    private Optional<String> fetchDataTableName(
        @Nullable Long dataTableId, @Nullable Long sourceProjectDeploymentId) {

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (dataTableService == null || dataTableId == null || sourceProjectDeploymentId == null) {
            return Optional.empty();
        }

        ProjectDeployment source = projectDeploymentService.getProjectDeployment(sourceProjectDeploymentId);

        Environment sourceEnvironment = source.getEnvironment();

        return dataTableService.fetchDataTableInfo(dataTableId, sourceEnvironment.ordinal())
            .map(DataTableInfo::name);
    }

    private List<AppInstance> getAppInstances(@Nullable Long projectDeploymentId) {
        if (projectDeploymentId == null) {
            return List.of();
        }

        return appInstanceService.getProjectDeploymentAppInstances(projectDeploymentId);
    }

    private ConfirmedNeeds getConfirmedNeeds(long appId, long projectDeploymentId) {
        return appInstanceService.fetchAppInstance(appId, projectDeploymentId)
            .map(appInstance -> appNeedFillings.getConfirmedNeeds(appInstance.getId()))
            .orElseGet(AppProjectDeploymentPromotionExtension::emptyConfirmedNeeds);
    }

    private List<String> getFingerprints(List<AppInstance> targetAppInstances) {
        List<String> fingerprints = new ArrayList<>();

        for (AppInstance appInstance : targetAppInstances) {
            App app = appService.getApp(appInstance.getAppId());

            fingerprints.add(
                "%s|%s|enabled=%s|inVersion=%s|userAuth=%s|live=%s/%s|confirmed=%s".formatted(
                    APP, app.getUuid(), appInstance.isEnabled(), appInstance.isInVersion(),
                    appInstance.getUserAuthMode(), appInstance.getProjectVersion(),
                    appInstance.getCurrentAppDeploymentId(),
                    hashConfirmedNeeds(appNeedFillings.getConfirmedNeeds(appInstance.getId()))));
        }

        return fingerprints;
    }

    private Map<Long, AppNeeds> getNeedsByAppId(long projectId, @Nullable Integer projectVersion) {
        Map<Long, AppNeeds> needsByAppId = new HashMap<>();

        if (projectVersion != null) {
            for (AppVersion appVersion : appVersionService.getProjectAppVersions(projectId, projectVersion)) {
                needsByAppId.put(appVersion.getAppId(), appVersion.getNeeds());
            }
        }

        return needsByAppId;
    }

    private NeedStates getNeedStates(
        AppNeeds needs, AppNeeds targetNeeds, ConfirmedNeeds sourceConfirmedNeeds,
        ConfirmedNeeds targetConfirmedNeeds, NeedContext needContext, AppTableVisitors tableVisitors) {

        UUID appProjectUuid = needContext.appProjectUuid();
        Environment targetEnvironment = needContext.targetEnvironment();
        List<String> missingNeeds;

        try {
            missingNeeds = appNeedFillings.getMissingNeeds(
                targetConfirmedNeeds, needs, appProjectUuid, needContext.workspaceId(),
                targetEnvironment.ordinal());
        } catch (ConfigurationException configurationException) {
            return new NeedStates(
                List.of(), List.of(), List.of(), List.of(), List.of(), configurationException.getMessage());
        }

        NeedStates needStates = new NeedStates(
            missingNeeds, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), null);

        addNeedStates(
            needStates, WORKFLOW, needs.workflows(), targetNeeds.workflows(), AppNeedRules::isWithin,
            sourceConfirmedNeeds.workflows(),
            (need, confirmedNeeds) -> AppNeedRules.match(need, confirmedNeeds, appProjectUuid),
            (need, sourceFilling) -> suggestDeployment(need.projectUuid(), sourceFilling.fillingId(), needContext),
            tableVisitors);
        addNeedStates(
            needStates, AGENT, needs.agents(), targetNeeds.agents(), AppNeedRules::isWithin,
            sourceConfirmedNeeds.agents(),
            (need, confirmedNeeds) -> AppNeedRules.match(need, confirmedNeeds, appProjectUuid),
            (need, sourceFilling) -> suggestDeployment(need.projectUuid(), sourceFilling.fillingId(), needContext),
            tableVisitors);
        addNeedStates(
            needStates, TABLE, needs.tables(), targetNeeds.tables(), AppNeedRules::isWithin,
            sourceConfirmedNeeds.tables(), AppNeedRules::match,
            (need, sourceFilling) -> suggestTable(need, sourceFilling, needContext), tableVisitors);
        addNeedStates(
            needStates, CONNECTION, needs.connections(), targetNeeds.connections(), AppNeedRules::isWithin,
            sourceConfirmedNeeds.connections(), AppNeedRules::match, (need, sourceFilling) -> null, tableVisitors);
        addNeedStates(
            needStates, API_COLLECTION, needs.apiCollections(), targetNeeds.apiCollections(), AppNeedRules::isWithin,
            sourceConfirmedNeeds.apiCollections(), AppNeedRules::match, (need, sourceFilling) -> null, tableVisitors);

        return needStates;
    }

    private AppTableVisitors getTableVisitors(App app, @Nullable AppInstance targetAppInstance) {
        AppUserAuthMode userAuthMode = targetAppInstance == null
            ? appInstanceClients.getDefaultUserAuthMode() : targetAppInstance.getUserAuthMode();

        return new AppTableVisitors(app.getKind() == AppKind.STANDALONE, userAuthMode == AppUserAuthMode.NONE);
    }

    private @Nullable Integer getProjectVersion(@Nullable Long projectDeploymentId) {
        if (projectDeploymentId == null) {
            return null;
        }

        ProjectDeployment projectDeployment = projectDeploymentService.getProjectDeployment(projectDeploymentId);

        return projectDeployment.getProjectVersion();
    }

    private @Nullable String suggestDeployment(
        UUID projectUuid, @Nullable Long sourceProjectDeploymentId, NeedContext needContext) {

        if (Objects.equals(projectUuid, needContext.appProjectUuid()) || sourceProjectDeploymentId == null) {
            return null;
        }

        Optional<ProjectDeployment> sourceProjectDeployment = projectDeploymentService.fetchProjectDeployment(
            sourceProjectDeploymentId);

        if (sourceProjectDeployment.isEmpty()) {
            return null;
        }

        ProjectDeployment projectDeployment = sourceProjectDeployment.get();

        Optional<ProjectDeployment> counterpart = projectDeploymentService.fetchProjectDeployment(
            projectDeployment.getUuid(), needContext.targetEnvironment());

        return counterpart
            .map(curProjectDeployment -> "suggested deployment \"%s\"".formatted(curProjectDeployment.getName()))
            .orElseGet(() -> "deployment \"%s\" has no counterpart in %s".formatted(
                projectDeployment.getName(), PromotionEnvironmentUtils.displayName(needContext.targetEnvironment())));
    }

    private @Nullable String suggestTable(
        TableNeed need, Confirmed<TableNeed> sourceFilling, NeedContext needContext) {

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();
        Long sourceDataTableId = sourceFilling.fillingId();

        if (dataTableService == null || sourceDataTableId == null) {
            return null;
        }

        ProjectDeployment source = needContext.source();

        Environment sourceEnvironment = source.getEnvironment();

        Optional<DataTableInfo> sourceDataTableInfo = dataTableService.fetchDataTableInfo(
            sourceDataTableId, sourceEnvironment.ordinal());

        if (sourceDataTableInfo.isEmpty()) {
            return null;
        }

        DataTableInfo sourceDataTable = sourceDataTableInfo.get();

        String tableName = sourceDataTable.name();
        Map<String, ColumnType> columns = need.columns();

        Environment targetEnvironment = needContext.targetEnvironment();
        Set<Long> createdDataTableIds = needContext.createdDataTableIds();

        if (createdDataTableIds.contains(sourceDataTableId)) {
            return "table \"%s\" will be created in %s by this promotion".formatted(
                tableName, PromotionEnvironmentUtils.displayName(targetEnvironment));
        }

        Optional<DataTableInfo> targetDataTableInfo = dataTableService
            .listTables(needContext.workspaceId(), targetEnvironment.ordinal())
            .stream()
            .filter(dataTableInfo -> isSameName(dataTableInfo.name(), tableName))
            .filter(dataTableInfo -> hasColumns(dataTableInfo, columns))
            .filter(dataTableInfo -> hasLinkedTables(dataTableInfo, need, needContext))
            .findFirst();

        Set<Long> updatedDataTableIds = needContext.updatedDataTableIds();

        if (targetDataTableInfo.isEmpty() && updatedDataTableIds.contains(sourceDataTableId)) {
            return "table \"%s\" will be updated in %s by this promotion".formatted(
                tableName, PromotionEnvironmentUtils.displayName(targetEnvironment));
        }

        return targetDataTableInfo
            .map(dataTableInfo -> "suggested table \"%s\"".formatted(dataTableInfo.name()))
            .orElseGet(() -> "no table \"%s\" with its columns in %s".formatted(
                tableName, PromotionEnvironmentUtils.displayName(targetEnvironment)));
    }

    private static <T> void addNeedStates(
        NeedStates needStates, String kind, Map<String, T> needs, Map<String, T> targetNeeds,
        BiPredicate<T, T> isWithin, Map<String, List<Confirmed<T>>> sourceConfirmedNeeds,
        BiFunction<T, List<Confirmed<T>>, Optional<Confirmed<T>>> match,
        BiFunction<T, Confirmed<T>, @Nullable String> suggest, AppTableVisitors tableVisitors) {

        for (Map.Entry<String, T> entry : new TreeMap<>(needs).entrySet()) {
            T need = entry.getValue();
            String label = kind + " " + entry.getKey();
            String description = need instanceof TableNeed tableNeed
                ? describeTableNeed(label, tableNeed, tableVisitors) : label;

            if (needStates.isMissing(label)) {
                Optional<Confirmed<T>> sourceFilling = match.apply(
                    need, sourceConfirmedNeeds.getOrDefault(entry.getKey(), List.of()));

                String suggestion = sourceFilling
                    .map(confirmed -> suggest.apply(need, confirmed))
                    .orElse(null);

                needStates.addMissingNeed(label, description, suggestion);

                continue;
            }

            T targetNeed = targetNeeds.get(entry.getKey());

            if (targetNeed != null && isWithin.test(need, targetNeed)) {
                needStates.addFilledNeed(description);
            } else {
                needStates.addGainedNeed(description);
            }
        }
    }

    private static Set<Long> getDataTableIds(List<PromotionDependency> dependencies, boolean missingInTarget) {
        return dependencies.stream()
            .filter(dependency -> DATA_TABLE_RESOURCE_TYPE.equals(dependency.resourceType()))
            .filter(dependency -> Objects.nonNull(dependency.missingInTargetWarning()) == missingInTarget)
            .map(PromotionDependency::sourceId)
            .collect(Collectors.toSet());
    }

    private static ConfirmedNeeds emptyConfirmedNeeds() {
        return new ConfirmedNeeds(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }

    static String hashConfirmedNeeds(ConfirmedNeeds confirmedNeeds) {
        List<String> lines = new ArrayList<>();

        addLines(lines, AGENT, confirmedNeeds.agents(), AppNeedRules::hash);
        addLines(lines, API_COLLECTION, confirmedNeeds.apiCollections(), AppNeedRules::hash);
        addLines(lines, CONNECTION, confirmedNeeds.connections(), AppNeedRules::hash);
        addLines(lines, TABLE, confirmedNeeds.tables(), AppNeedRules::hash);
        addLines(lines, WORKFLOW, confirmedNeeds.workflows(), AppNeedRules::hash);

        List<String> sortedLines = lines.stream()
            .sorted()
            .toList();

        String joinedLines = String.join("\n", sortedLines);

        return AppHashes.toSha256(joinedLines.getBytes(StandardCharsets.UTF_8));
    }

    private static <T> void addLines(
        List<String> lines, String kind, Map<String, List<Confirmed<T>>> confirmedNeeds,
        Function<T, String> hash) {

        for (Map.Entry<String, List<Confirmed<T>>> entry : confirmedNeeds.entrySet()) {
            for (Confirmed<T> confirmed : entry.getValue()) {
                String line = "%s|%s|%s|%s".formatted(
                    kind, entry.getKey(), hash.apply(confirmed.need()), confirmed.fillingId());

                Map<String, Long> linkedDataTableIds = confirmed.linkedDataTableIds();

                lines.add(linkedDataTableIds.isEmpty() ? line : line + "|" + new TreeMap<>(linkedDataTableIds));
            }
        }
    }

    private static boolean hasColumns(DataTableInfo dataTableInfo, Map<String, ColumnType> columns) {
        Map<String, ColumnType> columnTypes = new HashMap<>();

        for (ColumnSpec columnSpec : dataTableInfo.columns()) {
            columnTypes.put(AppDataTableBindingRules.toColumnKey(columnSpec.name()), columnSpec.type());
        }

        for (Map.Entry<String, ColumnType> column : columns.entrySet()) {
            if (columnTypes.get(AppDataTableBindingRules.toColumnKey(column.getKey())) != column.getValue()) {
                return false;
            }
        }

        return true;
    }

    private boolean hasLinkedTables(DataTableInfo dataTableInfo, TableNeed need, NeedContext needContext) {
        Environment targetEnvironment = needContext.targetEnvironment();

        try {
            appLinkedTables.resolve(
                needContext.workspaceId(), targetEnvironment.ordinal(), dataTableInfo, need, null, false);
        } catch (ConfigurationException configurationException) {
            return false;
        }

        return true;
    }

    private static boolean isSameName(String name, String otherName) {
        String lowerCaseName = name.toLowerCase(Locale.ROOT);

        return lowerCaseName.equals(otherName.toLowerCase(Locale.ROOT));
    }

    static String describeTableNeed(String label, TableNeed need, AppTableVisitors tableVisitors) {
        Set<AppDataTableOperation> operations = need.operations();
        List<String> openings = new ArrayList<>(tableVisitors.describeRows(need));

        for (Map.Entry<String, LinkNeed> entry : new TreeMap<>(need.links()).entrySet()) {
            String linkColumn = entry.getKey();
            LinkNeed link = entry.getValue();

            String linkedColumns = joinLinkedColumns(link);

            if (operations.contains(AppDataTableOperation.READ)) {
                openings.add(
                    "column %s also shows %s of its entry in \"%s\"".formatted(
                        linkColumn, linkedColumns, link.tableName()));
            }

            if (AppDataTableBindingRules.isWritable(need, linkColumn)) {
                openings.add(
                    "%s can search and see every entry in \"%s\": %s".formatted(
                        tableVisitors.describeSearchers(need), link.tableName(), linkedColumns));
            }
        }

        return openings.isEmpty() ? label : "%s (%s)".formatted(label, String.join("; ", openings));
    }

    private static String joinLinkedColumns(LinkNeed link) {
        String labelColumn = link.labelColumn();
        Map<String, ColumnType> columns = link.columns();

        Set<String> linkedColumns = new LinkedHashSet<>();

        linkedColumns.add(labelColumn);
        linkedColumns.addAll(new TreeSet<>(columns.keySet()));

        return String.join(", ", linkedColumns);
    }

    private static String toDetail(boolean created, NeedStates needStates, String environmentName) {
        List<String> parts = new ArrayList<>();

        if (created) {
            parts.add("Starts switched off in %s".formatted(environmentName));
        }

        addDetailPart(parts, "Filled in %s: %s", environmentName, needStates.filledNeeds());
        addDetailPart(
            parts, "Newly uses in %s without anyone being asked, as it is already confirmed there: %s",
            environmentName, needStates.gainedNeeds());
        addDetailPart(parts, "May newly use in %s once confirmed there: %s", environmentName,
            needStates.describedMissingNeeds());

        return String.join(". ", parts);
    }

    private static void addDetailPart(List<String> parts, String format, String environmentName, List<String> needs) {
        if (!needs.isEmpty()) {
            parts.add(format.formatted(environmentName, String.join(", ", needs)));
        }
    }

    private record NeedContext(
        ProjectDeployment source, Environment targetEnvironment, UUID appProjectUuid, long workspaceId,
        Set<Long> createdDataTableIds, Set<Long> updatedDataTableIds) {
    }

    private record NeedStates(
        List<String> missingNeeds, List<String> filledNeeds, List<String> gainedNeeds,
        List<String> describedMissingNeeds, List<String> suggestedMissingNeeds, @Nullable String conflict) {

        void addFilledNeed(String label) {
            filledNeeds.add(label);
        }

        void addGainedNeed(String label) {
            gainedNeeds.add(label);
        }

        void addMissingNeed(String label, String description, @Nullable String suggestion) {
            describedMissingNeeds.add(description);
            suggestedMissingNeeds.add(suggestion == null ? label : "%s (%s)".formatted(label, suggestion));
        }

        boolean hasMissingNeeds() {
            return !missingNeeds.isEmpty();
        }

        boolean isMissing(String label) {
            return missingNeeds.contains(label);
        }
    }
}
