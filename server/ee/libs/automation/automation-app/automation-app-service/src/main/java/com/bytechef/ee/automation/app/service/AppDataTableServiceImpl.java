/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppDataTable;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.TableNeed;
import com.bytechef.ee.automation.app.repository.AppDataTableRepository;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppDataTableServiceImpl implements AppDataTableService {

    private final AppDataTableRepository appDataTableRepository;

    @SuppressFBWarnings("EI")
    public AppDataTableServiceImpl(AppDataTableRepository appDataTableRepository) {
        this.appDataTableRepository = appDataTableRepository;
    }

    @Override
    public AppDataTable confirm(
        long appInstanceId, String key, TableNeed need, long dataTableId, Map<String, Long> linkedDataTableIds) {

        String needHash = AppNeedRules.hash(need);

        AppDataTable appDataTable = appDataTableRepository
            .findByAppInstanceIdAndKeyAndNeedHash(appInstanceId, key, needHash)
            .orElseGet(AppDataTable::new);

        appDataTable.setAppInstanceId(appInstanceId);
        appDataTable.setDataTableId(dataTableId);
        appDataTable.setKey(key);
        appDataTable.setLinkedDataTableIds(linkedDataTableIds);
        appDataTable.setNeed(JsonUtils.write(need), needHash);

        return appDataTableRepository.save(appDataTable);
    }

    @Override
    public void deleteBindings(long appInstanceId) {
        appDataTableRepository.deleteAll(appDataTableRepository.findAllByAppInstanceIdOrderById(appInstanceId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppDataTable> fetchBinding(long appInstanceId, String key) {
        List<AppDataTable> appDataTables = appDataTableRepository.findAllByAppInstanceIdAndKeyOrderById(
            appInstanceId, key);

        return appDataTables.isEmpty() ? Optional.empty() : Optional.of(appDataTables.getLast());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppDataTable> getBindings(long appInstanceId) {
        return AppConfirmedRows.latestByKey(
            appDataTableRepository.findAllByAppInstanceIdOrderById(appInstanceId), AppDataTable::getKey,
            AppDataTable::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppDataTable> getConfirmedRows(long appInstanceId) {
        return appDataTableRepository.findAllByAppInstanceIdOrderById(appInstanceId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppDataTable> getConfirmedRows(Collection<Long> appInstanceIds) {
        if (appInstanceIds.isEmpty()) {
            return List.of();
        }

        return appDataTableRepository.findAllByAppInstanceIdInOrderById(appInstanceIds);
    }

    @Override
    public boolean withdraw(long appInstanceId, String key, String needHash) {
        List<AppDataTable> appDataTables = appDataTableRepository
            .findAllByAppInstanceIdAndKeyOrderById(appInstanceId, key)
            .stream()
            .filter(appDataTable -> AppHashes.isEqual(needHash, appDataTable.getNeedHash()))
            .toList();

        appDataTableRepository.deleteAll(appDataTables);

        return !appDataTables.isEmpty();
    }
}
