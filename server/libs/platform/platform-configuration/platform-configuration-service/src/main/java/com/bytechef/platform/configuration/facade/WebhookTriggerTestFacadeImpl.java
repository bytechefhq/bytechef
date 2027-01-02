/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.configuration.facade;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.component.definition.TriggerDefinition.WebhookValidateResponse;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.domain.WebhookTriggerFlags;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.exception.DiscordBotErrorType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @author Ivica Cardic
 */
@Service
@Transactional
public class WebhookTriggerTestFacadeImpl implements WebhookTriggerTestFacade {

    private static final Logger log = LoggerFactory.getLogger(WebhookTriggerTestFacadeImpl.class);

    public static final String WORKFLOW_ENABLED_CACHE =
        WebhookTriggerTestFacade.class.getName() + ".workflowEnabled";
    public static final String WEBHOOK_ENABLE_OUTPUT_CACHE =
        WebhookTriggerTestFacade.class.getName() + ".webhookEnableOutput";

    private final CacheManager cacheManager;
    private final Evaluator evaluator;
    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final String webhookUrl;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final WorkflowEvaluationInputsFacade workflowEvaluationInputsFacade;
    private final WorkflowService workflowService;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public WebhookTriggerTestFacadeImpl(
        CacheManager cacheManager, Evaluator evaluator, ApplicationProperties applicationProperties,
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, TriggerDefinitionFacade triggerDefinitionFacade,
        TriggerDefinitionService triggerDefinitionService,
        WorkflowEvaluationInputsFacade workflowEvaluationInputsFacade, WorkflowService workflowService,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.cacheManager = cacheManager;
        this.evaluator = evaluator;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.webhookUrl = applicationProperties.getWebhookUrl();
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.triggerDefinitionService = triggerDefinitionService;
        this.workflowEvaluationInputsFacade = workflowEvaluationInputsFacade;
        this.workflowService = workflowService;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    public void disableTrigger(
        String workflowId, @Nullable String triggerName, long environmentId, PlatformType type) {

        executeTrigger(workflowId, triggerName, false, type, environmentId);
    }

    @Override
    public String enableTrigger(
        String workflowId, @Nullable String triggerName, long environmentId, PlatformType type) {

        try {
            executeTrigger(workflowId, triggerName, false, type, environmentId);
        } catch (Exception e) {
            if (log.isTraceEnabled()) {
                log.trace("Failed to disable trigger for workflowId={}, type={}", workflowId, type, e);
            }
        }

        return executeTrigger(workflowId, triggerName, true, type, environmentId);
    }

    @Override
    public WebhookTriggerFlags getWebhookTriggerFlags(WorkflowExecutionId workflowExecutionId) {
        Workflow workflow = workflowService.getWorkflow(getWorkflowId(workflowExecutionId));

        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(workflowExecutionId.getTriggerName(), workflow);

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        return triggerDefinitionService.getWebhookTriggerFlags(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation());
    }

    @Override
    public boolean isWorkflowEnabled(WorkflowExecutionId workflowExecutionId) {
        Cache cache = Objects.requireNonNull(cacheManager.getCache(WORKFLOW_ENABLED_CACHE));

        Boolean enabled = cache.get(workflowExecutionId.toString(), Boolean.class);

        return enabled != null && enabled;
    }

    @Override
    public WebhookValidateResponse validate(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, long environmentId) {

        String workflowId = getLatestWorkflowId(
            workflowExecutionId.getWorkflowUuid(), workflowExecutionId.getType());

        WorkflowTrigger workflowTrigger = getWorkflowTrigger(workflowId, workflowExecutionId.getTriggerName());

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        return triggerDefinitionFacade.executeWebhookValidate(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(),
            getTriggerParameters(workflowId, workflowTrigger, environmentId), webhookRequest,
            getConnectionId(workflowId, workflowTrigger, environmentId), environmentId, workflowExecutionId.getType());
    }

    @Override
    public WebhookValidateResponse validateOnEnable(
        WorkflowExecutionId workflowExecutionId, WebhookRequest webhookRequest, long environmentId) {

        String workflowId = getLatestWorkflowId(
            workflowExecutionId.getWorkflowUuid(), workflowExecutionId.getType());

        WorkflowTrigger workflowTrigger = getWorkflowTrigger(workflowId, workflowExecutionId.getTriggerName());

        WorkflowNodeType workflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());

        Cache cache = Objects.requireNonNull(cacheManager.getCache(WORKFLOW_ENABLED_CACHE));

        cache.put(workflowExecutionId.toString(), true);

        return triggerDefinitionFacade.executeWebhookValidateOnEnable(
            workflowNodeType.name(), workflowNodeType.version(), workflowNodeType.operation(),
            getTriggerParameters(workflowId, workflowTrigger, environmentId), webhookRequest,
            getConnectionId(workflowId, workflowTrigger, environmentId), environmentId, workflowExecutionId.getType());
    }

    private @Nullable Long getConnectionId(String workflowId, WorkflowTrigger workflowTrigger, long environmentId) {
        return workflowTestConfigurationService
            .fetchWorkflowTestConfigurationConnectionId(workflowId, workflowTrigger.getName(), environmentId)
            .orElse(null);
    }

    private Map<String, ?> getTriggerParameters(
        String workflowId, WorkflowTrigger workflowTrigger, long environmentId) {

        return workflowTrigger.evaluateParameters(
            workflowEvaluationInputsFacade.getEvaluationInputs(workflowId, environmentId),
            evaluator);
    }

    private String executeTrigger(
        String workflowId, @Nullable String triggerName, boolean enable, PlatformType type, long environmentId) {

        String workflowUuid = getWorkflowUuid(workflowId, type);

        WorkflowTrigger workflowTrigger = getWorkflowTrigger(workflowId, triggerName);

        WorkflowExecutionId workflowExecutionId = WorkflowExecutionId.of(
            type, -1, workflowUuid, workflowTrigger.getName());
        WorkflowNodeType triggerWorkflowNodeType = WorkflowNodeType.ofType(workflowTrigger.getType());
        Map<String, ?> triggerParameters = workflowTrigger.evaluateParameters(
            workflowEvaluationInputsFacade.getEvaluationInputs(workflowId, environmentId), evaluator);
        Long connectionId = workflowTestConfigurationService
            .fetchWorkflowTestConfigurationConnectionId(
                workflowId, workflowTrigger.getName(), environmentId)
            .orElse(null);

        Cache cache = Objects.requireNonNull(cacheManager.getCache(WORKFLOW_ENABLED_CACHE));

        if (enable) {
            executeTriggerEnable(
                workflowExecutionId, triggerWorkflowNodeType, triggerParameters, connectionId, environmentId);

            WebhookTriggerFlags webhookTriggerFlags = triggerDefinitionService.getWebhookTriggerFlags(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(), triggerWorkflowNodeType.operation());

            if (!webhookTriggerFlags.workflowSyncOnEnableValidation()) {
                cache.put(workflowExecutionId.toString(), true);
            }
        } else {
            try {
                executeTriggerDisable(
                    workflowExecutionId, triggerWorkflowNodeType, triggerParameters, connectionId, environmentId);
            } catch (Exception e) {
                if (log.isTraceEnabled()) {
                    log.trace("Failed to disable trigger for workflowId={}, type={}", workflowId, type, e);
                }
            }

            cache.evictIfPresent(workflowExecutionId.toString());
        }

        return getWebhookUrl(workflowExecutionId, environmentId);
    }

    private void executeTriggerDisable(
        WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId, long environmentId) {

        TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
            triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
            triggerWorkflowNodeType.operation());

        switch (triggerDefinition.getType()) {
            case HYBRID, DYNAMIC_WEBHOOK -> {
                Cache cache = Objects.requireNonNull(cacheManager.getCache(WEBHOOK_ENABLE_OUTPUT_CACHE));

                triggerDefinitionFacade.executeWebhookDisable(
                    triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                    triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                    cache.get(workflowExecutionId.toString(), (Callable<Map<String, ?>>) Map::of), connectionId,
                    environmentId);
            }
            case LISTENER -> triggerDefinitionFacade.executeListenerDisable(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                connectionId, environmentId);
            default -> {
            }
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "Trigger type='{}', name='{}', workflowExecutionId={} disabled",
                triggerWorkflowNodeType, workflowExecutionId.getTriggerName(), workflowExecutionId);
        }
    }

    private void executeTriggerEnable(
        WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId, long environmentId) {

        if (DiscordBot.isDiscordBotTrigger(triggerWorkflowNodeType)) {
            throw new ConfigurationException(
                "Publish the workflow to try this trigger",
                DiscordBotErrorType.TRIGGER_WORKS_ONLY_WHEN_PUBLISHED);
        }

        TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
            triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
            triggerWorkflowNodeType.operation());

        switch (triggerDefinition.getType()) {
            case DYNAMIC_WEBHOOK, HYBRID, STATIC_WEBHOOK -> {
                WebhookEnableOutput webhookEnableOutput = triggerDefinitionFacade.executeWebhookEnable(
                    triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                    triggerWorkflowNodeType.operation(), triggerParameters,
                    workflowExecutionId.toString(), connectionId, getWebhookUrl(workflowExecutionId, environmentId),
                    environmentId);

                if (webhookEnableOutput != null) {
                    Cache cache = Objects.requireNonNull(cacheManager.getCache(WEBHOOK_ENABLE_OUTPUT_CACHE));

                    cache.put(workflowExecutionId.toString(), webhookEnableOutput.parameters());
                }
            }
            case LISTENER -> triggerDefinitionFacade.executeListenerEnable(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                connectionId, environmentId);
            default -> {
            }
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "Trigger type='{}', name='{}', workflowExecutionId={} enabled",
                triggerWorkflowNodeType, workflowExecutionId.getTriggerName(), workflowExecutionId);
        }
    }

    private String getLatestWorkflowId(String workflowUuid, PlatformType type) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(type);

        return jobPrincipalAccessor.getLastWorkflowId(workflowUuid);
    }

    private String getWebhookUrl(WorkflowExecutionId workflowExecutionId, long environmentId) {
        return "%s/test/environments/%s".formatted(webhookUrl, environmentId)
            .replace("{id}", workflowExecutionId.toString());
    }

    private String getWorkflowId(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        if (workflowExecutionId.getJobPrincipalId() == -1) {
            return jobPrincipalAccessor.getLastWorkflowId(workflowExecutionId.getWorkflowUuid());
        }

        return jobPrincipalAccessor.getWorkflowId(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());
    }

    private String getWorkflowUuid(String workflowId, PlatformType type) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(type);

        return jobPrincipalAccessor.getWorkflowUuid(workflowId);
    }

    private WorkflowTrigger getWorkflowTrigger(String workflowId, @Nullable String triggerName) {
        Workflow workflow = workflowService.getWorkflow(workflowId);

        if (triggerName == null || triggerName.isBlank()) {
            return WorkflowTrigger.of(workflow)
                .getFirst();
        }

        return WorkflowTrigger.of(triggerName, workflow);
    }
}
