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

package com.bytechef.platform.workflow.execution.facade;

import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.TriggerDefinition.TriggerType;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.platform.component.domain.TriggerDefinition;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.component.service.TriggerDefinitionService;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.scheduler.TriggerScheduler;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.PendingWebhookEnables;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
public class TriggerLifecycleFacadeImpl implements TriggerLifecycleFacade {

    private static final String ENABLE_PARAMETERS_SUFFIX = "#enableParameters";

    private static final Logger log = LoggerFactory.getLogger(TriggerLifecycleFacadeImpl.class);

    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final PendingWebhookEnables pendingWebhookEnables;
    private final TriggerScheduler triggerScheduler;
    private final TriggerDefinitionFacade triggerDefinitionFacade;
    private final TriggerDefinitionService triggerDefinitionService;
    private final TriggerStateFacade triggerStateFacade;

    @SuppressFBWarnings("EI")
    public TriggerLifecycleFacadeImpl(
        CacheManager cacheManager, JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry,
        TriggerScheduler triggerScheduler, TriggerDefinitionFacade triggerDefinitionFacade,
        TriggerDefinitionService triggerDefinitionService, TriggerStateFacade triggerStateFacade) {

        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.pendingWebhookEnables = new PendingWebhookEnables(cacheManager);
        this.triggerScheduler = triggerScheduler;
        this.triggerDefinitionFacade = triggerDefinitionFacade;
        this.triggerDefinitionService = triggerDefinitionService;
        this.triggerStateFacade = triggerStateFacade;
    }

    @Override
    public void executeTriggerDisable(
        String workflowId, WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId) {

        try {
            TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                triggerWorkflowNodeType.operation());

            Map<String, ?> enableParameters = fetchEnableParameters(workflowExecutionId, triggerParameters);

            switch (triggerDefinition.getType()) {
                case HYBRID, DYNAMIC_WEBHOOK -> {
                    Map<String, ?> parameters = OptionalUtils.mapOrElse(
                        triggerStateFacade.fetchValue(workflowExecutionId),
                        WebhookEnableOutput::parameters, Map.of());

                    pendingWebhookEnables.delete(workflowExecutionId);

                    triggerDefinitionFacade.executeWebhookDisable(
                        triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                        triggerWorkflowNodeType.operation(), enableParameters, workflowExecutionId.toString(),
                        parameters, connectionId, getEnvironmentId(workflowExecutionId));

                    triggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());
                    triggerStateFacade.delete(workflowExecutionId);
                    triggerStateFacade.delete(getEnableParametersId(workflowExecutionId));
                }
                case LISTENER -> {
                    triggerDefinitionFacade.executeListenerDisable(
                        triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                        triggerWorkflowNodeType.operation(), enableParameters,
                        workflowExecutionId.toString(), connectionId, getEnvironmentId(workflowExecutionId));

                    triggerStateFacade.delete(getEnableParametersId(workflowExecutionId));
                }
                case POLLING -> triggerScheduler.cancelPollingTrigger(workflowExecutionId.toString());
                default -> {
                }
            }

            if (log.isDebugEnabled()) {
                log.debug(
                    "Trigger type='{}', name='{}', workflowExecutionId={} disabled",
                    triggerWorkflowNodeType, workflowExecutionId.getTriggerName(), workflowExecutionId);
            }
        } catch (Exception e) {
            log.error(
                "Error while disabling trigger type='{}', name='{}', workflowExecutionId={}",
                triggerWorkflowNodeType, workflowExecutionId.getTriggerName(), workflowExecutionId, e);
        }
    }

    @Override
    public void executeTriggerEnable(
        String workflowId, WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId, String webhookUrl, long environmentId) {

        TriggerDefinition triggerDefinition = triggerDefinitionService.getTriggerDefinition(
            triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(), triggerWorkflowNodeType.operation());

        switch (triggerDefinition.getType()) {
            case DYNAMIC_WEBHOOK, HYBRID, STATIC_WEBHOOK -> {
                WebhookEnableOutput output = executeWebhookEnable(
                    workflowExecutionId, triggerWorkflowNodeType, triggerParameters, connectionId, webhookUrl,
                    environmentId);

                if (output != null) {
                    boolean stateSaved = false;

                    try {
                        triggerStateFacade.save(workflowExecutionId, output);

                        stateSaved = true;

                        if (triggerDefinition.getType() != TriggerType.STATIC_WEBHOOK) {
                            saveEnableParameters(workflowExecutionId, triggerParameters);
                        }

                        if (output.webhookExpirationDate() != null) {
                            triggerScheduler.scheduleDynamicWebhookTriggerRefresh(
                                output.webhookExpirationDate(), triggerWorkflowNodeType.name(),
                                triggerWorkflowNodeType.version(), workflowExecutionId, connectionId);
                        }
                    } catch (RuntimeException exception) {
                        rollbackWebhookEnable(
                            triggerDefinition, workflowExecutionId, triggerWorkflowNodeType, triggerParameters,
                            connectionId, environmentId, output, stateSaved, exception);

                        throw exception;
                    }
                }
            }
            case LISTENER -> {
                triggerDefinitionFacade.executeListenerEnable(
                    triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                    triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                    connectionId, environmentId);

                try {
                    saveEnableParameters(workflowExecutionId, triggerParameters);
                } catch (RuntimeException exception) {
                    rollbackListenerEnable(
                        workflowExecutionId, triggerWorkflowNodeType, triggerParameters, connectionId, environmentId,
                        exception);

                    throw exception;
                }
            }
            case POLLING -> triggerScheduler.schedulePollingTrigger(workflowExecutionId);
            default -> {
            }
        }

        if (log.isDebugEnabled()) {
            log.debug(
                "Trigger type='{}', name='{}', workflowExecutionId={} enabled",
                triggerWorkflowNodeType, workflowExecutionId.getTriggerName(), workflowExecutionId);
        }
    }

    private @Nullable WebhookEnableOutput executeWebhookEnable(
        WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId, String webhookUrl, long environmentId) {

        pendingWebhookEnables.save(workflowExecutionId, triggerWorkflowNodeType, triggerParameters, connectionId);

        try {
            return triggerDefinitionFacade.executeWebhookEnable(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(), triggerWorkflowNodeType.operation(),
                triggerParameters, workflowExecutionId.toString(), connectionId, webhookUrl, environmentId);
        } catch (RuntimeException exception) {
            pendingWebhookEnables.delete(workflowExecutionId);

            throw exception;
        }
    }

    private Map<String, ?> fetchEnableParameters(
        WorkflowExecutionId workflowExecutionId, Map<String, ?> triggerParameters) {

        Optional<Map<String, ?>> enableParametersOptional = triggerStateFacade.fetchValue(
            getEnableParametersId(workflowExecutionId));

        return enableParametersOptional.orElse(triggerParameters);
    }

    private static WorkflowExecutionId getEnableParametersId(WorkflowExecutionId workflowExecutionId) {
        return workflowExecutionId.withTriggerName(workflowExecutionId.getTriggerName() + ENABLE_PARAMETERS_SUFFIX);
    }

    private long getEnvironmentId(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor = jobPrincipalAccessorRegistry.getJobPrincipalAccessor(
            workflowExecutionId.getType());

        return jobPrincipalAccessor.getEnvironmentId(workflowExecutionId.getJobPrincipalId());
    }

    private void rollbackWebhookEnable(
        TriggerDefinition triggerDefinition, WorkflowExecutionId workflowExecutionId,
        WorkflowNodeType triggerWorkflowNodeType, Map<String, ?> triggerParameters, Long connectionId,
        long environmentId, WebhookEnableOutput output, boolean stateSaved, RuntimeException enableFailure) {

        pendingWebhookEnables.delete(workflowExecutionId);

        if (triggerDefinition.getType() != TriggerType.STATIC_WEBHOOK) {
            Map<String, ?> outputParameters = output.parameters() == null ? Map.of() : output.parameters();

            try {
                triggerDefinitionFacade.executeWebhookDisable(
                    triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                    triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                    outputParameters, connectionId, environmentId);
            } catch (RuntimeException exception) {
                enableFailure.addSuppressed(exception);
            }

            try {
                triggerScheduler.cancelDynamicWebhookTriggerRefresh(workflowExecutionId.toString());
            } catch (RuntimeException exception) {
                enableFailure.addSuppressed(exception);
            }
        }

        if (stateSaved) {
            try {
                triggerStateFacade.delete(workflowExecutionId);
            } catch (RuntimeException exception) {
                enableFailure.addSuppressed(exception);
            }

            try {
                triggerStateFacade.delete(getEnableParametersId(workflowExecutionId));
            } catch (RuntimeException exception) {
                enableFailure.addSuppressed(exception);
            }
        }
    }

    private void rollbackListenerEnable(
        WorkflowExecutionId workflowExecutionId, WorkflowNodeType triggerWorkflowNodeType,
        Map<String, ?> triggerParameters, Long connectionId, long environmentId, RuntimeException enableFailure) {

        try {
            triggerDefinitionFacade.executeListenerDisable(
                triggerWorkflowNodeType.name(), triggerWorkflowNodeType.version(),
                triggerWorkflowNodeType.operation(), triggerParameters, workflowExecutionId.toString(),
                connectionId, environmentId);
        } catch (RuntimeException exception) {
            enableFailure.addSuppressed(exception);
        }
    }

    private void saveEnableParameters(WorkflowExecutionId workflowExecutionId, Map<String, ?> triggerParameters) {
        triggerStateFacade.save(getEnableParametersId(workflowExecutionId), new HashMap<>(triggerParameters));
    }
}
