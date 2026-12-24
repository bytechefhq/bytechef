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

package com.bytechef.platform.workflow.test.coordinator.task.dispatcher;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherPreSendProcessor;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.evaluator.ExpressionEvaluationException;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.WaitComponentDefinition;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.domain.WorkflowTestConfigurationConnection;
import com.bytechef.platform.configuration.dto.WorkflowNodeOutputDTO;
import com.bytechef.platform.configuration.facade.WorkflowNodeOutputFacade;
import com.bytechef.platform.configuration.service.WorkflowTestConfigurationService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class TestTaskDispatcherPreSendProcessor implements TaskDispatcherPreSendProcessor {

    private static final Logger log = LoggerFactory.getLogger(TestTaskDispatcherPreSendProcessor.class);
    private final JobService jobService;
    private final WorkflowNodeOutputFacade workflowNodeOutputFacade;
    private final WorkflowTestConfigurationService workflowTestConfigurationService;

    @SuppressFBWarnings("EI")
    public TestTaskDispatcherPreSendProcessor(
        JobService jobService, WorkflowNodeOutputFacade workflowNodeOutputFacade,
        WorkflowTestConfigurationService workflowTestConfigurationService) {

        this.jobService = jobService;
        this.workflowNodeOutputFacade = workflowNodeOutputFacade;
        this.workflowTestConfigurationService = workflowTestConfigurationService;
    }

    @Override
    public TaskExecution process(TaskExecution taskExecution) {
        Job job = jobService.getJob(Validate.notNull(taskExecution.getJobId(), "jobId"));

        String workflowId = MapUtils.getString(
            job.getMetadata(), MetadataConstants.TEST_RUN_WORKFLOW_ID, job.getWorkflowId());
        long environmentId = MapUtils.getLong(
            job.getMetadata(), MetadataConstants.TEST_RUN_ENVIRONMENT_ID, Environment.DEVELOPMENT.ordinal());

        Map<String, Long> connectionIdMap = getConnectionIdMap(workflowId, taskExecution.getName(), environmentId);

        if (!connectionIdMap.isEmpty()) {
            taskExecution.putMetadata(MetadataConstants.CONNECTION_IDS, connectionIdMap);
        }

        taskExecution.putMetadata(MetadataConstants.ENVIRONMENT_ID, Math.toIntExact(environmentId));
        taskExecution.putMetadata(MetadataConstants.EDITOR_ENVIRONMENT, true);

        boolean pausableTestRun = Boolean.TRUE.equals(job.getMetadata(MetadataConstants.PAUSABLE_TEST_RUN));

        if (pausableTestRun) {
            taskExecution.putMetadata(MetadataConstants.PAUSABLE_TEST_RUN, true);
        }

        if (!pausableTestRun || acceptsSampleOutputResume(taskExecution)) {
            putSampleOutputResume(taskExecution, workflowId, environmentId);
        }

        taskExecution.putMetadata(MetadataConstants.WORKFLOW_ID, workflowId);

        taskExecution.setHandled(false);

        return taskExecution;
    }

    @Override
    public boolean canProcess(TaskExecution taskExecution) {
        return true;
    }

    private static boolean acceptsSampleOutputResume(TaskExecution taskExecution) {
        Map<String, ?> metadata = taskExecution.getMetadata();

        if (metadata.containsKey(MetadataConstants.SUSPEND)) {
            return false;
        }

        WorkflowTask workflowTask = taskExecution.getWorkflowTask();

        String type = workflowTask.getType();

        return type == null ||
            !type.startsWith("approval/") && !type.startsWith("aiAgent/") && !isAskAndWait(type);
    }

    private static boolean isAskAndWait(String type) {
        return type.startsWith("wait/") && type.endsWith("/" + WaitComponentDefinition.ASK_AND_WAIT);
    }

    @SuppressWarnings({
        "rawtypes", "unchecked"
    })
    private void putSampleOutputResume(TaskExecution taskExecution, String workflowId, long environmentId) {
        WorkflowNodeOutputDTO workflowNodeOutputDTO = null;

        try {
            workflowNodeOutputDTO = workflowNodeOutputFacade.getWorkflowNodeOutput(
                workflowId, taskExecution.getName(), environmentId);
        } catch (ExpressionEvaluationException expressionEvaluationException) {
            log.error(
                "Couldn't evaluate the parameters of node {} with sample output, continuing without resume data",
                taskExecution.getName(), expressionEvaluationException);
        }

        if (workflowNodeOutputDTO != null && workflowNodeOutputDTO.getSampleOutput() instanceof Map map &&
            MapUtils.getBoolean(map, ResumeResponse.RESUMED, false)) {

            taskExecution.putMetadata(MetadataConstants.RESUME_DATA, map.get(ResumeResponse.DATA));
            taskExecution.putMetadata(MetadataConstants.SUSPEND, new ActionContext.Suspend(Map.of(), null));
        }
    }

    private Map<String, Long> getConnectionIdMap(String workflowId, String workflowNodeName, long environmentId) {
        List<WorkflowTestConfigurationConnection> connections =
            workflowTestConfigurationService.getWorkflowTestConfigurationConnections(
                workflowId, workflowNodeName, environmentId);

        Map<String, Long> connectionIdMap = new HashMap<>();

        for (WorkflowTestConfigurationConnection connection : connections) {
            connectionIdMap.put(connection.getWorkflowConnectionKey(), connection.getConnectionId());
        }

        return connectionIdMap;
    }
}
