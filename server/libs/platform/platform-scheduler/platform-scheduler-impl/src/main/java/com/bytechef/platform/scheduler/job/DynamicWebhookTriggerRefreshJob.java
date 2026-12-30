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

package com.bytechef.platform.scheduler.job;

import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.CONNECTION_ID;
import static com.bytechef.platform.scheduler.constant.QuartzTriggerSchedulerConstants.DYNAMIC_WEBHOOK_TRIGGER_REFRESH;

import com.bytechef.atlas.configuration.domain.Workflow;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.component.definition.TriggerDefinition.WebhookEnableOutput;
import com.bytechef.platform.component.facade.TriggerDefinitionFacade;
import com.bytechef.platform.configuration.domain.WorkflowTrigger;
import com.bytechef.platform.definition.WorkflowNodeType;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessor;
import com.bytechef.platform.workflow.execution.accessor.JobPrincipalAccessorRegistry;
import com.bytechef.platform.workflow.execution.facade.TriggerStateFacade;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.exception.InactiveTenantException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Date;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.TriggerBuilder;
import org.quartz.TriggerKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
public class DynamicWebhookTriggerRefreshJob implements Job {

    private static final Logger log = LoggerFactory.getLogger(DynamicWebhookTriggerRefreshJob.class);

    private JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry;
    private TriggerDefinitionFacade remoteTriggerDefinitionFacade;
    private TriggerStateFacade triggerStateFacade;
    private WorkflowService workflowService;

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        JobDataMap jobDataMap = context.getMergedJobDataMap();

        String workflowExecutionId = jobDataMap.getString("workflowExecutionId");
        Long connectionId = (Long) jobDataMap.get(CONNECTION_ID);

        WorkflowExecutionId parsedWorkflowExecutionId = WorkflowExecutionId.parse(workflowExecutionId);

        Instant webhookExpirationDate;

        try {
            webhookExpirationDate = TenantContext.callWithTenantId(
                parsedWorkflowExecutionId.getTenantId(),
                () -> refreshDynamicWebhookTrigger(parsedWorkflowExecutionId, connectionId));
        } catch (RuntimeException exception) {
            if (InactiveTenantException.isCauseOf(exception)) {
                log.debug("Dropped the webhook refresh of {}, its tenant is inactive", parsedWorkflowExecutionId);

                return;
            }

            throw exception;
        }

        if (webhookExpirationDate != null) {
            Scheduler scheduler = context.getScheduler();
            try {
                TriggerKey triggerKey = TriggerKey.triggerKey(workflowExecutionId, DYNAMIC_WEBHOOK_TRIGGER_REFRESH);

                scheduler.rescheduleJob(
                    triggerKey,
                    TriggerBuilder.newTrigger()
                        .withIdentity(triggerKey)
                        .startAt(Date.from(webhookExpirationDate))
                        .build());
            } catch (SchedulerException e) {
                throw new JobExecutionException(e);
            }
        }
    }

    @Autowired
    public void setPrincipalAccessorRegistry(JobPrincipalAccessorRegistry jobPrincipalAccessorRegistry) {
        this.jobPrincipalAccessorRegistry = jobPrincipalAccessorRegistry;
    }

    @Autowired
    public void setRemoteTriggerDefinitionFacade(TriggerDefinitionFacade triggerDefinitionService) {
        this.remoteTriggerDefinitionFacade = triggerDefinitionService;
    }

    @Autowired
    @SuppressFBWarnings("EI")
    public void setTriggerStateService(TriggerStateFacade triggerStateFacade) {
        this.triggerStateFacade = triggerStateFacade;
    }

    @Autowired
    @SuppressFBWarnings("EI")
    public void setWorkflowService(WorkflowService workflowService) {
        this.workflowService = workflowService;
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
