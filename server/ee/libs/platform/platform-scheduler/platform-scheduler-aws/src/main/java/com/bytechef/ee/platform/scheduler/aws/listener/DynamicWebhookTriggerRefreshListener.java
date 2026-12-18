/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.scheduler.aws.listener;

import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.DYNAMIC_WEBHOOK_TRIGGER_REFRESH;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.DYNAMIC_WEBHOOK_TRIGGER_REFRESH_LISTENER_ID;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_DYNAMIC_WEBHOOK_TRIGGER_REFRESH_QUEUE;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SCHEDULER_SQS_LISTENER_CONTAINER_FACTORY;
import static com.bytechef.ee.platform.scheduler.aws.constant.AwsTriggerSchedulerConstants.SPLITTER;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.ee.platform.scheduler.aws.util.AwsScheduleNameUtils;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.awspring.cloud.sqs.annotation.SqsListener;
import java.time.Instant;
import software.amazon.awssdk.services.scheduler.SchedulerClient;
import software.amazon.awssdk.services.scheduler.model.ResourceNotFoundException;
import software.amazon.awssdk.services.scheduler.model.UpdateScheduleRequest;

/**
 * @version ee
 *
 * @author Marko Kriskovic
 */
public class DynamicWebhookTriggerRefreshListener {

    private final JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private final TriggerDefinitionFacade remoteTriggerDefinitionFacade;
    private final TriggerStateFacade triggerStateFacade;
    private final WorkflowService workflowService;
    private final SchedulerClient schedulerClient;

    @SuppressFBWarnings("EI")
    public DynamicWebhookTriggerRefreshListener(
        JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry, SchedulerClient schedulerClient,
        TriggerDefinitionFacade remoteTriggerDefinitionFacade, TriggerStateFacade triggerStateFacade,
        WorkflowService workflowService) {

        this.schedulerClient = schedulerClient;
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
        this.remoteTriggerDefinitionFacade = remoteTriggerDefinitionFacade;
        this.triggerStateFacade = triggerStateFacade;
        this.workflowService = workflowService;
    }

    @SqsListener(
        queueNames = SCHEDULER_DYNAMIC_WEBHOOK_TRIGGER_REFRESH_QUEUE,
        id = DYNAMIC_WEBHOOK_TRIGGER_REFRESH_LISTENER_ID,
        factory = SCHEDULER_SQS_LISTENER_CONTAINER_FACTORY)
    public void onSchedule(String message) {
        String[] split = message.split(SPLITTER);
        String workflowExecutionId = split[0];
        Long connectionId = Long.valueOf(split[1]);

        Instant webhookExpirationDate = refreshDynamicWebhookTrigger(
            WorkflowExecutionId.parse(workflowExecutionId), connectionId);

        if (webhookExpirationDate != null) {
            try {
                updateScheduleStartDate(
                    AwsScheduleNameUtils.getScheduleName(DYNAMIC_WEBHOOK_TRIGGER_REFRESH, workflowExecutionId),
                    webhookExpirationDate);
            } catch (ResourceNotFoundException exception) {
                updateScheduleStartDate(
                    AwsScheduleNameUtils.getLegacyScheduleName(DYNAMIC_WEBHOOK_TRIGGER_REFRESH, workflowExecutionId),
                    webhookExpirationDate);
            }
        }
    }

    private WorkflowNodeType getComponentOperation(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor =
            jobPrincipalAccessorRegistry.getJobPrincipalAccessor(workflowExecutionId.getType());

        String workflowId = jobPrincipalAccessor.getWorkflowId(
            workflowExecutionId.getJobPrincipalId(), workflowExecutionId.getWorkflowUuid());

        Workflow workflow = workflowService.getWorkflow(workflowId);

        WorkflowTrigger workflowTrigger = WorkflowTrigger.of(workflowExecutionId.getTriggerName(), workflow);

        return WorkflowNodeType.ofType(workflowTrigger.getType());
    }

    private long getEnvironmentId(WorkflowExecutionId workflowExecutionId) {
        JobPrincipalAccessor jobPrincipalAccessor =
            jobPrincipalAccessorRegistry.getJobPrincipalAccessor(workflowExecutionId.getType());

        return jobPrincipalAccessor.getEnvironmentId(workflowExecutionId.getJobPrincipalId());
    }

    private void updateScheduleStartDate(String scheduleName, Instant webhookExpirationDate) {
        schedulerClient.updateSchedule(
            UpdateScheduleRequest.builder()
                .groupName(DYNAMIC_WEBHOOK_TRIGGER_REFRESH)
                .name(scheduleName)
                .startDate(webhookExpirationDate)
                .build());
    }

    private Instant refreshDynamicWebhookTrigger(WorkflowExecutionId workflowExecutionId, Long connectionId) {
        WorkflowNodeType workflowNodeType = getComponentOperation(workflowExecutionId);
        WebhookEnableOutput output = OptionalUtils.get(triggerStateFacade.fetchValue(workflowExecutionId));
        Instant webhookExpirationDate = null;

        output = remoteTriggerDefinitionFacade.executeDynamicWebhookRefresh(
            workflowNodeType.name(), workflowNodeType.version(),
            workflowNodeType.operation(), output.parameters(), connectionId, workflowExecutionId.toString(),
            getEnvironmentId(workflowExecutionId));

        if (output != null) {
            triggerStateFacade.save(workflowExecutionId, output);

            webhookExpirationDate = output.webhookExpirationDate();
        }

        return webhookExpirationDate;
    }
}
