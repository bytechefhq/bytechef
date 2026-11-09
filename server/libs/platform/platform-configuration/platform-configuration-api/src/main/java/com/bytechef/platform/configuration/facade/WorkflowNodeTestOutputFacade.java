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

import com.bytechef.platform.component.trigger.WebhookRequest;
import com.bytechef.platform.configuration.domain.WorkflowNodeTestOutput;
import com.bytechef.platform.workflow.WorkflowExecutionId;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface WorkflowNodeTestOutputFacade {

    boolean checkWorkflowNodeTestOutputExists(
        String workflowId, String workflowNodeName, @Nullable Instant createdDate, long environmentId);

    void deleteWorkflowNodeTestOutput(String workflowId, String workflowNodeName, long environmentId);

    WorkflowNodeTestOutput saveClusterElementTestOutput(
        String workflowId, String workflowNodeName, String clusterElementType,
        String clusterElementWorkflowNodeName, long environmentId);

    WorkflowNodeTestOutput saveClusterElementTestOutput(
        String workflowId, String workflowNodeName, String clusterElementType,
        String clusterElementWorkflowNodeName, Map<String, Object> inputParameters, long environmentId);

    WorkflowNodeTestOutput saveWorkflowNodeSampleFile(
        String workflowId, String workflowNodeName, String filename, InputStream inputStream, long environmentId);

    WorkflowNodeTestOutput saveWorkflowNodeSampleOutput(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId);

    SampleOutputSaveResult saveWorkflowNodeSampleOutputIfSupported(
        String workflowId, String workflowNodeName, Object sampleOutput, long environmentId);

    WorkflowNodeTestOutput saveWorkflowNodeTestOutput(String workflowId, String workflowNodeName, long environmentId);

    WorkflowNodeTestOutput saveWorkflowNodeTestOutput(
        String workflowId, String workflowNodeName, Map<String, Object> inputParameters, long environmentId);

    void saveWorkflowNodeTestOutput(
        WorkflowExecutionId workflowExecutionId, long environmentId, WebhookRequest webhookRequest);

    record SampleOutputSaveResult(SampleOutputSaveStatus status, List<String> mismatches) {

        public SampleOutputSaveResult {
            mismatches = List.copyOf(mismatches);
        }

        public SampleOutputSaveResult(SampleOutputSaveStatus status) {
            this(status, List.of());
        }
    }

    enum SampleOutputSaveStatus {
        SAVED, REPLACED_EXISTING_OUTPUT, NODE_NOT_FOUND, OUTPUT_NOT_DEFINED, OUTPUT_FUNCTION_DEFINED,
        SAMPLE_DOES_NOT_MATCH_OUTPUT_SCHEMA, UNSUPPORTED_NODE
    }
}
