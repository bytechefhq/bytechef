/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.domain.AppInstance;
import com.bytechef.ee.automation.app.domain.AppVersion;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO.ConfirmedNeedDTO;
import com.bytechef.ee.automation.app.dto.MovedLinkDTO;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds.LinkNeed;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.reach.AppLiveVersions;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.data.table.configuration.domain.DataTableLinkColumn;
import com.bytechef.platform.data.table.configuration.service.DataTableService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Finds the moved links of many instances at once. One query reads the confirmed tables and one per environment reads
 * where their link columns point; only an instance where the two differ goes through the full check of its confirmed
 * needs.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
class AppMovedLinks {

    private static final Logger log = LoggerFactory.getLogger(AppMovedLinks.class);

    private final AppDataTableService appDataTableService;
    private final AppLiveVersions appLiveVersions;
    private final AppNeedFillings appNeedFillings;
    private final ObjectProvider<DataTableService> dataTableServiceProvider;

    @SuppressFBWarnings("EI")
    AppMovedLinks(
        AppDataTableService appDataTableService, AppLiveVersions appLiveVersions, AppNeedFillings appNeedFillings,
        ObjectProvider<DataTableService> dataTableServiceProvider) {

        this.appDataTableService = appDataTableService;
        this.appLiveVersions = appLiveVersions;
        this.appNeedFillings = appNeedFillings;
        this.dataTableServiceProvider = dataTableServiceProvider;
    }

    Map<Long, List<MovedLinkDTO>> getMovedLinks(List<AppInstance> appInstances) {
        Map<Integer, List<AppInstance>> appInstancesByEnvironmentId = appInstances.stream()
            .filter(appInstance -> appInstance.getProjectVersion() != null)
            .collect(Collectors.groupingBy(AppInstance::getEnvironmentId));

        Map<Long, List<MovedLinkDTO>> movedLinks = new HashMap<>();

        for (Map.Entry<Integer, List<AppInstance>> entry : appInstancesByEnvironmentId.entrySet()) {
            List<AppInstance> environmentAppInstances = entry.getValue();

            Set<Long> changedAppInstanceIds = getChangedAppInstanceIds(environmentAppInstances, entry.getKey());

            for (AppInstance appInstance : environmentAppInstances) {
                if (!changedAppInstanceIds.contains(appInstance.getId())) {
                    continue;
                }

                List<MovedLinkDTO> appInstanceMovedLinks = getMovedLinks(appInstance);

                if (!appInstanceMovedLinks.isEmpty()) {
                    movedLinks.put(appInstance.getId(), appInstanceMovedLinks);
                }
            }
        }

        return movedLinks;
    }

    private Set<Long> getChangedAppInstanceIds(List<AppInstance> appInstances, long environmentId) {
        List<Long> appInstanceIds = appInstances.stream()
            .map(AppInstance::getId)
            .toList();

        List<AppDataTable> linkedRows = appDataTableService.getConfirmedRows(appInstanceIds)
            .stream()
            .filter(row -> !row.getLinkedDataTableIds()
                .isEmpty())
            .toList();

        DataTableService dataTableService = dataTableServiceProvider.getIfAvailable();

        if (linkedRows.isEmpty() || dataTableService == null) {
            return Set.of();
        }

        Set<Long> dataTableIds = linkedRows.stream()
            .map(AppDataTable::getDataTableId)
            .collect(Collectors.toSet());

        Map<Long, Map<String, Long>> targetDataTableIds = new HashMap<>();

        try {
            for (DataTableLinkColumn linkColumn : dataTableService.getLinkColumns(dataTableIds, environmentId)) {
                targetDataTableIds.computeIfAbsent(linkColumn.getDataTableId(), dataTableId -> new HashMap<>())
                    .put(
                        AppDataTableBindingRules.toColumnKey(linkColumn.getColumnName()),
                        linkColumn.getTargetDataTableId());
            }
        } catch (UnsupportedOperationException unsupportedOperationException) {
            log.warn("The links of the data tables could not be compared", unsupportedOperationException);

            return Set.of();
        }

        return linkedRows.stream()
            .filter(row -> hasChangedLink(row, targetDataTableIds.getOrDefault(row.getDataTableId(), Map.of())))
            .map(AppDataTable::getAppInstanceId)
            .collect(Collectors.toSet());
    }

    private static boolean hasChangedLink(AppDataTable row, Map<String, Long> targetDataTableIds) {
        Map<String, Long> linkedDataTableIds = row.getLinkedDataTableIds();

        return linkedDataTableIds.entrySet()
            .stream()
            .anyMatch(entry -> !entry.getValue()
                .equals(targetDataTableIds.get(AppDataTableBindingRules.toColumnKey(entry.getKey()))));
    }

    private List<MovedLinkDTO> getMovedLinks(AppInstance appInstance) {
        List<AppNeeds> liveNeeds = appLiveVersions.getLiveAppVersions(appInstance)
            .stream()
            .map(AppVersion::getNeeds)
            .toList();

        ConfirmedNeedsDTO confirmedNeeds = appNeedFillings.getConfirmedNeedsDTO(appInstance, liveNeeds);

        List<MovedLinkDTO> movedLinks = new ArrayList<>();

        for (ConfirmedNeedDTO confirmedNeed : confirmedNeeds.needs()) {
            if (!confirmedNeed.usedByLiveVersion()) {
                continue;
            }

            for (String linkColumn : confirmedNeed.movedLinkColumns()) {
                MovedLinkDTO movedLink = new MovedLinkDTO(confirmedNeed.key(), linkColumn);

                if (isLinkUsed(liveNeeds, movedLink) && !movedLinks.contains(movedLink)) {
                    movedLinks.add(movedLink);
                }
            }
        }

        return movedLinks;
    }

    private static boolean isLinkUsed(List<AppNeeds> liveNeeds, MovedLinkDTO movedLink) {
        for (AppNeeds needs : liveNeeds) {
            Map<String, TableNeed> tables = needs.tables();

            TableNeed tableNeed = tables.get(movedLink.key());

            if (tableNeed == null) {
                continue;
            }

            Map<String, LinkNeed> links = tableNeed.links();

            if (links.containsKey(movedLink.linkColumn())) {
                return true;
            }
        }

        return false;
    }
}
