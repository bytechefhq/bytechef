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

package com.bytechef.task.dispatcher.callaiagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.atlas.configuration.domain.Task;
import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.facade.JobFacadeImpl;
import com.bytechef.atlas.execution.repository.memory.InMemoryContextRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryJobRepository;
import com.bytechef.atlas.execution.repository.memory.InMemoryTaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.ContextServiceImpl;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobServiceImpl;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.execution.service.TaskExecutionServiceImpl;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.platform.constant.JobInputConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowAiAgentDataSource;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowRequestConstants;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.json.JsonMapper;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
class CallAiAgentTaskDispatcherIntTest {

    private static final String AGENT_UUID = "agent-uuid-1";
    private static final String AGENT_WORKFLOW_UUID = "agent-workflow-uuid";
    private static final String CHILD_WORKFLOW = "call-ai-agent-child-alpha";
    private static final String PARENT_WORKFLOW = "call-ai-agent-fan-out-parent";
    private static final String TRIGGER_NAME = "workflowCall";

    private final List<Long> childJobIds = new CopyOnWriteArrayList<>();
    private final List<String> callerWorkflowIds = new CopyOnWriteArrayList<>();
    private ChildJobPrincipalFactory childJobPrincipalFactory;
    private JobFacade jobFacade;
    private JobService jobService;
    private SubflowResolver subflowResolver;
    private TaskExecutionService taskExecutionService;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @Autowired
    private WorkflowService workflowService;

    @BeforeEach
    void beforeEach() {
        InMemoryTaskExecutionRepository taskExecutionRepository = new InMemoryTaskExecutionRepository();

        jobService = new JobServiceImpl(new InMemoryJobRepository(taskExecutionRepository, new JsonMapper()));
        taskExecutionService = new TaskExecutionServiceImpl(taskExecutionRepository);

        ContextService contextService = new ContextServiceImpl(new InMemoryContextRepository());

        jobFacade = new JobFacadeImpl(
            event -> {}, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);

        childJobPrincipalFactory = new RecordingChildJobPrincipalFactory(jobFacade, childJobIds);
        subflowResolver = (workflowUuid, triggerName, editorEnvironment) -> new SubflowResolver.Subflow(
            AGENT_WORKFLOW_UUID.equals(workflowUuid) ? encodeWorkflowId(CHILD_WORKFLOW) : "", TRIGGER_NAME);
    }

    @Test
    void testDispatchLaunchesTheAgentWorkflowAsAChildJobOfTheTaskWithMessageAndConversationId() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(
            parentJob, Map.of("agentUuid", AGENT_UUID, "message", "hello", "conversationId", "thread-7"));

        createDispatcher(new ResolvingSubflowAiAgentDataSource()).dispatch(taskExecution);

        assertThat(callerWorkflowIds).containsExactly(parentJob.getWorkflowId());

        Job childJob = getOnlyChildJob();

        assertThat(childJob.getWorkflowId()).isEqualTo(encodeWorkflowId(CHILD_WORKFLOW));
        assertThat(childJob.getParentTaskExecutionId()).isEqualTo(taskExecution.getId());

        Map<String, Object> childInputs = new HashMap<>(childJob.getInputs());

        assertThat(childInputs)
            .containsEntry(TRIGGER_NAME, Map.of("message", "hello", "conversationId", "thread-7"))
            .containsEntry(JobInputConstants.TRIGGER_NAME_INPUT, TRIGGER_NAME);
    }

    @Test
    void testDispatchOmitsAnAbsentConversationId() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(parentJob, Map.of("agentUuid", AGENT_UUID, "message", "hi"));

        createDispatcher(new ResolvingSubflowAiAgentDataSource()).dispatch(taskExecution);

        Job childJob = getOnlyChildJob();

        Map<String, Object> childInputs = new HashMap<>(childJob.getInputs());

        assertThat(childInputs).containsEntry(TRIGGER_NAME, Map.of("message", "hi"));
    }

    @Test
    void testDispatchKeepsTheParentMetadataExceptTheAgentLinks() {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put("custom", "kept");

        for (String agentLinkKey : SubflowRequestConstants.AGENT_LINK_KEYS) {
            metadata.put(agentLinkKey, "parent-link");
        }

        Job parentJob = createParentJob(metadata);
        TaskExecution taskExecution = createTaskExecution(parentJob, Map.of("agentUuid", AGENT_UUID, "message", "hi"));

        createDispatcher(new ResolvingSubflowAiAgentDataSource()).dispatch(taskExecution);

        Job childJob = getOnlyChildJob();

        Map<String, Object> childMetadata = new HashMap<>(childJob.getMetadata());

        assertThat(childMetadata).containsEntry("custom", "kept")
            .doesNotContainKeys(SubflowRequestConstants.AGENT_LINK_KEYS.toArray(String[]::new));
    }

    @Test
    void testDispatchFailsTheTaskWhenTheAgentCannotBeResolved() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(parentJob, Map.of("agentUuid", AGENT_UUID, "message", "hi"));

        CallAiAgentTaskDispatcher callAiAgentTaskDispatcher =
            createDispatcher(new UnpublishedSubflowAiAgentDataSource());

        assertThatThrownBy(() -> callAiAgentTaskDispatcher.dispatch(taskExecution))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("no published version");

        assertThat(childJobIds).isEmpty();
    }

    @Test
    void testDispatchFailsClearlyWhenAgentsAreNotAvailableInThisDeployment() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(parentJob, Map.of("agentUuid", AGENT_UUID, "message", "hi"));

        CallAiAgentTaskDispatcher callAiAgentTaskDispatcher = createDispatcher(null);

        assertThatThrownBy(() -> callAiAgentTaskDispatcher.dispatch(taskExecution))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("not available");

        assertThat(childJobIds).isEmpty();
    }

    @Test
    void testDispatchFailsWhenTheAgentWorkflowResolvesToNoWorkflow() {
        Job parentJob = createParentJob(Map.of());
        TaskExecution taskExecution = createTaskExecution(parentJob, Map.of("agentUuid", "other", "message", "hi"));

        CallAiAgentTaskDispatcher callAiAgentTaskDispatcher = createDispatcher(
            new ResolvingSubflowAiAgentDataSource());

        assertThatThrownBy(() -> callAiAgentTaskDispatcher.dispatch(taskExecution))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("empty workflow ID");

        assertThat(childJobIds).isEmpty();
    }

    @Test
    void testResolveMatchesOnlyItsOwnType() {
        CallAiAgentTaskDispatcher callAiAgentTaskDispatcher = createDispatcher(
            new ResolvingSubflowAiAgentDataSource());

        assertThat(callAiAgentTaskDispatcher.resolve(taskOfType("callAiAgent/v1"))).isSameAs(callAiAgentTaskDispatcher);
        assertThat(callAiAgentTaskDispatcher.resolve(taskOfType("subflow/v1"))).isNull();
    }

    private CallAiAgentTaskDispatcher createDispatcher(@Nullable SubflowAiAgentDataSource subflowAiAgentDataSource) {
        return new CallAiAgentTaskDispatcher(
            childJobPrincipalFactory, subflowAiAgentDataSource, jobService, subflowResolver);
    }

    private Job createParentJob(Map<String, ?> metadata) {
        long parentJobId = jobFacade.createJob(
            new JobParametersDTO(encodeWorkflowId(PARENT_WORKFLOW), Map.of(), metadata));

        return jobService.getJob(parentJobId);
    }

    private TaskExecution createTaskExecution(Job parentJob, Map<String, ?> parameters) {
        TaskExecution taskExecution = TaskExecution.builder()
            .jobId(parentJob.getId())
            .workflowTask(
                new WorkflowTask(Map.of("name", "callAgent", "type", "callAiAgent/v1", "parameters", parameters)))
            .build();

        return taskExecutionService.create(taskExecution);
    }

    private Job getOnlyChildJob() {
        assertThat(childJobIds).hasSize(1);

        return jobService.getJob(childJobIds.getFirst());
    }

    private static String encodeWorkflowId(String workflowName) {
        return EncodingUtils.base64EncodeToString(workflowName.getBytes(StandardCharsets.UTF_8));
    }

    private static Task taskOfType(String type) {
        return new WorkflowTask(Map.of("name", "task", "type", type));
    }

    private final class ResolvingSubflowAiAgentDataSource implements SubflowAiAgentDataSource {

        @Override
        public List<CallableAiAgentEntry> getCallableAgents(@Nullable String callerWorkflowId, String search) {
            return List.of();
        }

        @Override
        public ResolvedAiAgent resolveAgent(
            String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {

            callerWorkflowIds.add(callerWorkflowId);

            return new ResolvedAiAgent(
                AGENT_UUID.equals(agentUuid) ? AGENT_WORKFLOW_UUID : "unknown-workflow-uuid", "Triage Agent", null);
        }
    }

    private static final class UnpublishedSubflowAiAgentDataSource implements SubflowAiAgentDataSource {

        @Override
        public List<CallableAiAgentEntry> getCallableAgents(@Nullable String callerWorkflowId, String search) {
            return List.of();
        }

        @Override
        public ResolvedAiAgent resolveAgent(
            String agentUuid, @Nullable String callerWorkflowId, boolean editorEnvironment) {

            throw new IllegalArgumentException("Agent " + agentUuid + " has no published version");
        }
    }

    private static final class RecordingChildJobPrincipalFactory implements ChildJobPrincipalFactory {

        private final List<Long> childJobIds;
        private final JobFacade jobFacade;

        private RecordingChildJobPrincipalFactory(JobFacade jobFacade, List<Long> childJobIds) {
            this.childJobIds = childJobIds;
            this.jobFacade = jobFacade;
        }

        @Override
        public long createChildJob(long parentJobId, JobParametersDTO jobParametersDTO) {
            long childJobId = jobFacade.createJob(jobParametersDTO);

            childJobIds.add(childJobId);

            return childJobId;
        }

        @Override
        public long createPrincipalLinkedJob(long referenceJobId, JobParametersDTO jobParametersDTO) {
            throw new UnsupportedOperationException();
        }
    }
}
