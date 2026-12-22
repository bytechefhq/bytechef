/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.ee.automation.app.domain.AppWorkflow;
import com.bytechef.ee.automation.app.domain.AppWorkflowRun;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds.WorkflowNeed;
import com.bytechef.ee.automation.app.repository.AppWorkflowRepository;
import com.bytechef.ee.automation.app.repository.AppWorkflowRunRepository;
import com.bytechef.ee.automation.app.util.AppHashes;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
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
public class AppWorkflowServiceImpl implements AppWorkflowService {

    private final AppWorkflowRepository appWorkflowRepository;
    private final AppWorkflowRunRepository appWorkflowRunRepository;

    @SuppressFBWarnings("EI")
    public AppWorkflowServiceImpl(
        AppWorkflowRepository appWorkflowRepository, AppWorkflowRunRepository appWorkflowRunRepository) {

        this.appWorkflowRepository = appWorkflowRepository;
        this.appWorkflowRunRepository = appWorkflowRunRepository;
    }

    @Override
    public AppWorkflow confirm(
        long appInstanceId, String workflowKey, WorkflowNeed need, @Nullable Long projectDeploymentId) {

        String needHash = AppNeedRules.hash(need);

        AppWorkflow appWorkflow = appWorkflowRepository
            .findByAppInstanceIdAndWorkflowKeyAndNeedHash(appInstanceId, workflowKey, needHash)
            .orElseGet(AppWorkflow::new);

        appWorkflow.setAppInstanceId(appInstanceId);
        appWorkflow.setNeed(JsonUtils.write(need), needHash);
        appWorkflow.setProjectDeploymentId(projectDeploymentId);
        appWorkflow.setWorkflowKey(workflowKey);

        return appWorkflowRepository.save(appWorkflow);
    }

    @Override
    public AppWorkflowRun createRun(long appInstanceId, String workflowKey, long jobId, @Nullable Long userId) {
        AppWorkflowRun appWorkflowRun = new AppWorkflowRun();

        appWorkflowRun.setAppInstanceId(appInstanceId);
        appWorkflowRun.setCreatedDate(Instant.now());
        appWorkflowRun.setJobId(jobId);
        appWorkflowRun.setRunId(UUID.randomUUID()
            .toString());
        appWorkflowRun.setUserId(userId);
        appWorkflowRun.setWorkflowKey(workflowKey);

        return appWorkflowRunRepository.save(appWorkflowRun);
    }

    @Override
    public int deleteRunsCreatedBefore(Instant instant) {
        return appWorkflowRunRepository.deleteByCreatedDateBefore(instant);
    }

    @Override
    public void deleteBindings(long appInstanceId) {
        appWorkflowRepository.deleteAll(appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstanceId));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppWorkflow> fetchBinding(long appInstanceId, String workflowKey) {
        List<AppWorkflow> appWorkflows = appWorkflowRepository.findAllByAppInstanceIdAndWorkflowKeyOrderById(
            appInstanceId, workflowKey);

        return appWorkflows.isEmpty() ? Optional.empty() : Optional.of(appWorkflows.getLast());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppWorkflowRun> fetchRun(long appInstanceId, String runId) {
        return appWorkflowRunRepository.findByAppInstanceIdAndRunId(appInstanceId, runId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppWorkflowRun> fetchRun(long appInstanceId, String runId, long userId) {
        return appWorkflowRunRepository.findByAppInstanceIdAndRunIdAndUserId(appInstanceId, runId, userId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppWorkflow> getBindings(long appInstanceId) {
        return AppConfirmedRows.latestByKey(
            appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstanceId), AppWorkflow::getWorkflowKey,
            AppWorkflow::getId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppWorkflow> getConfirmedRows(long appInstanceId) {
        return appWorkflowRepository.findAllByAppInstanceIdOrderById(appInstanceId);
    }

    @Override
    public boolean withdraw(long appInstanceId, String workflowKey, String needHash) {
        List<AppWorkflow> appWorkflows = appWorkflowRepository
            .findAllByAppInstanceIdAndWorkflowKeyOrderById(appInstanceId, workflowKey)
            .stream()
            .filter(appWorkflow -> AppHashes.isEqual(needHash, appWorkflow.getNeedHash()))
            .toList();

        appWorkflowRepository.deleteAll(appWorkflows);

        return !appWorkflows.isEmpty();
    }
}
