/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppAgent;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.AgentNeed;
import com.bytechef.ee.automation.app.repository.AppAgentRepository;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
public class AppAgentServiceImpl implements AppAgentService {

    private final AppAgentRepository appAgentRepository;

    @SuppressFBWarnings("EI")
    public AppAgentServiceImpl(AppAgentRepository appAgentRepository) {
        this.appAgentRepository = appAgentRepository;
    }

    @Override
    public AppAgent confirm(long appInstanceId, String key, AgentNeed need, @Nullable Long projectDeploymentId) {
        String needHash = AppNeedRules.hash(need);

        AppAgent appAgent = appAgentRepository
            .findByAppInstanceIdAndAgentKeyAndNeedHash(appInstanceId, key, needHash)
            .orElseGet(AppAgent::new);

        appAgent.setAgentKey(key);
        appAgent.setAppInstanceId(appInstanceId);
        appAgent.setNeed(JsonUtils.write(need), needHash);
        appAgent.setProjectDeploymentId(projectDeploymentId);

        return appAgentRepository.save(appAgent);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppAgent> fetchBinding(long appInstanceId, String key) {
        List<AppAgent> appAgents = appAgentRepository.findAllByAppInstanceIdAndAgentKeyOrderById(appInstanceId, key);

        return appAgents.isEmpty() ? Optional.empty() : Optional.of(appAgents.getLast());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppAgent> getBindings(long appInstanceId) {
        return AppConfirmedRows.latestByKey(
            appAgentRepository.findAllByAppInstanceIdOrderById(appInstanceId), AppAgent::getAgentKey,
            AppAgent::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppAgent> getConfirmedRows(long appInstanceId) {
        return appAgentRepository.findAllByAppInstanceIdOrderById(appInstanceId);
    }

    @Override
    public boolean withdraw(long appInstanceId, String key, String needHash) {
        List<AppAgent> appAgents = appAgentRepository
            .findAllByAppInstanceIdAndAgentKeyOrderById(appInstanceId, key)
            .stream()
            .filter(appAgent -> AppHashes.isEqual(needHash, appAgent.getNeedHash()))
            .toList();

        appAgentRepository.deleteAll(appAgents);

        return !appAgents.isEmpty();
    }
}
