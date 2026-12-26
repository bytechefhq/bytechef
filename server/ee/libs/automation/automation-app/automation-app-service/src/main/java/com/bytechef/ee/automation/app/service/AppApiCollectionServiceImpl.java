/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppApiCollection;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.ApiCollectionNeed;
import com.bytechef.ee.automation.app.repository.AppApiCollectionRepository;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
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
public class AppApiCollectionServiceImpl implements AppApiCollectionService {

    private final AppApiCollectionRepository appApiCollectionRepository;

    @SuppressFBWarnings("EI")
    public AppApiCollectionServiceImpl(AppApiCollectionRepository appApiCollectionRepository) {
        this.appApiCollectionRepository = appApiCollectionRepository;
    }

    @Override
    public AppApiCollection confirm(long appInstanceId, String key, ApiCollectionNeed need, long apiCollectionId) {
        String needHash = AppNeedRules.hash(need);

        AppApiCollection appApiCollection = appApiCollectionRepository
            .findByAppInstanceIdAndKeyAndNeedHash(appInstanceId, key, needHash)
            .orElseGet(AppApiCollection::new);

        appApiCollection.setApiCollectionId(apiCollectionId);
        appApiCollection.setAppInstanceId(appInstanceId);
        appApiCollection.setKey(key);
        appApiCollection.setNeed(JsonUtils.write(need), needHash);

        return appApiCollectionRepository.save(appApiCollection);
    }

    @Override
    public void deleteBindings(long appInstanceId) {
        appApiCollectionRepository.deleteAll(
            appApiCollectionRepository.findAllByAppInstanceIdOrderById(appInstanceId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppApiCollection> getBindings(long appInstanceId) {
        return AppConfirmedRows.latestByKey(
            appApiCollectionRepository.findAllByAppInstanceIdOrderById(appInstanceId), AppApiCollection::getKey,
            AppApiCollection::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppApiCollection> getConfirmedRows(long appInstanceId) {
        return appApiCollectionRepository.findAllByAppInstanceIdOrderById(appInstanceId);
    }

    @Override
    public boolean withdraw(long appInstanceId, String key, String needHash) {
        List<AppApiCollection> appApiCollections = appApiCollectionRepository
            .findAllByAppInstanceIdAndKeyOrderById(appInstanceId, key)
            .stream()
            .filter(appApiCollection -> AppHashes.isEqual(needHash, appApiCollection.getNeedHash()))
            .toList();

        appApiCollectionRepository.deleteAll(appApiCollections);

        return !appApiCollections.isEmpty();
    }
}
