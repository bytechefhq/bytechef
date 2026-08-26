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

package com.bytechef.platform.workflow.test.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.commons.util.StringUtils;
import com.bytechef.platform.security.web.authentication.PrincipalEnvironment;
import com.bytechef.platform.workflow.execution.facade.ApprovalInputException;
import com.bytechef.platform.workflow.test.dto.WorkflowTestExecutionDTO;
import com.bytechef.platform.workflow.test.facade.AiAgentTestFacade;
import com.bytechef.platform.workflow.test.facade.TestRunResumeOutcome;
import com.bytechef.platform.workflow.test.facade.TestWorkflowExecutor;
import com.bytechef.tenant.util.TenantCacheKeyUtils;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
class AiAgentTestApiController {

    private static final Logger log = LoggerFactory.getLogger(AiAgentTestApiController.class);

    private final Cache<String, AiAgentTestStreamBridge> activeStreamBridges = Caffeine.newBuilder()
        .expireAfterAccess(30, TimeUnit.MINUTES)
        .maximumSize(1000)
        .build();
    private final AiAgentTestFacade aiAgentTestFacade;
    private final TestWorkflowExecutor testWorkflowExecutor;

    @SuppressFBWarnings("EI")
    AiAgentTestApiController(AiAgentTestFacade aiAgentTestFacade, TestWorkflowExecutor testWorkflowExecutor) {
        this.aiAgentTestFacade = aiAgentTestFacade;
        this.testWorkflowExecutor = testWorkflowExecutor;
    }

    @PostMapping(
        value = "/ai-agent-tests",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter testAiAgent(@RequestBody AiAgentTestRequest aiAgentTestRequest) {
        long effectiveEnvironmentId = PrincipalEnvironment.resolveEffectiveEnvironmentId(
            aiAgentTestRequest.environmentId());

        SseEmitter sseEmitter = createSseEmitter();

        AiAgentTestStreamBridge streamBridge = new AiAgentTestStreamBridge(sseEmitter);

        try {
            aiAgentTestFacade.startAiAgentTest(
                aiAgentTestRequest.workflowId(), aiAgentTestRequest.workflowNodeName(),
                effectiveEnvironmentId, aiAgentTestRequest.conversationId(),
                aiAgentTestRequest.message(), aiAgentTestRequest.attachments(), key -> streamBridge,
                (key, future) -> registerStream(key, streamBridge, future), key -> endStream(key, streamBridge));
        } catch (Exception exception) {
            log.warn(
                "AI agent test failed for workflow '{}', node '{}': {}",
                StringUtils.sanitize(aiAgentTestRequest.workflowId()),
                StringUtils.sanitize(aiAgentTestRequest.workflowNodeName()),
                StringUtils.sanitize(exception.getMessage()), exception);

            streamBridge.fail(exception);
        }

        return sseEmitter;
    }

    @PostMapping(
        value = "/ai-agent-tests/{testId}/resume",
        consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<?> resumeAiAgentTest(
        @PathVariable String testId, @RequestBody Map<String, Object> resumeData) {

        if (!JobIds.isJobId(testId)) {
            return ResponseEntity.badRequest()
                .build();
        }

        SseEmitter sseEmitter = createSseEmitter();

        AiAgentTestStreamBridge streamBridge = new AiAgentTestStreamBridge(sseEmitter);

        TestRunResumeOutcome testRunResumeOutcome;

        try {
            testRunResumeOutcome = testWorkflowExecutor.resumeAsync(
                Long.parseLong(testId), resumeData, key -> streamBridge,
                (key, future) -> registerStream(key, streamBridge, future), key -> endStream(key, streamBridge));
        } catch (ApprovalInputException approvalInputException) {
            return TestRunResumeResponses.invalidApprovalInput(approvalInputException);
        }

        return switch (testRunResumeOutcome) {
            case RESUMED -> ResponseEntity.ok(sseEmitter);
            case GONE -> ResponseEntity.status(HttpStatus.GONE)
                .build();
            case FORBIDDEN -> TestRunResumeResponses.ownerRequired();
        };
    }

    @PostMapping(value = "/ai-agent-tests/{testId}/stop")
    public ResponseEntity<Void> stopAiAgentTest(@PathVariable String testId) {
        if (JobIds.isJobId(testId)) {
            testWorkflowExecutor.attach(Long.parseLong(testId));

            AiAgentTestStreamBridge streamBridge = activeStreamBridges.getIfPresent(
                TenantCacheKeyUtils.getKey(testId));

            if (streamBridge == null || !streamBridge.cancelRun()) {
                testWorkflowExecutor.stop(Long.parseLong(testId));
            }
        }

        return ResponseEntity.ok()
            .build();
    }

    private static SseEmitter createSseEmitter() {
        return new SseEmitter(TimeUnit.MINUTES.toMillis(30));
    }

    private void endStream(String key, AiAgentTestStreamBridge streamBridge) {
        ConcurrentMap<String, AiAgentTestStreamBridge> activeStreamBridgeMap = activeStreamBridges.asMap();

        activeStreamBridgeMap.remove(key, streamBridge);

        streamBridge.completeEmitter();
    }

    private void registerStream(
        String key, AiAgentTestStreamBridge streamBridge, CompletableFuture<WorkflowTestExecutionDTO> future) {

        streamBridge.setFuture(future);

        activeStreamBridges.put(key, streamBridge);
    }

    @SuppressFBWarnings("EI")
    record AiAgentTestRequest(
        String workflowId, String workflowNodeName, long environmentId, String conversationId, String message,
        List<Object> attachments) {

        AiAgentTestRequest {
            Objects.requireNonNull(workflowId, "workflowId");
            Objects.requireNonNull(workflowNodeName, "workflowNodeName");
            Objects.requireNonNull(conversationId, "conversationId");
            Objects.requireNonNull(message, "message");

            if (attachments == null) {
                attachments = List.of();
            }
        }
    }
}
