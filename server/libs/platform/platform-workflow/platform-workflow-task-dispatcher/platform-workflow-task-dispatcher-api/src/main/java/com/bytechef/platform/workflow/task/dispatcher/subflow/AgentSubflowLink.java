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

package com.bytechef.platform.workflow.task.dispatcher.subflow;

import com.bytechef.commons.util.MapUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.apache.commons.lang3.Validate;
import org.jspecify.annotations.Nullable;

/**
 * Links a sub-workflow job to the agent job and suspend it runs for, and to the request of a batch (no request for a
 * single call), in the child's metadata.
 *
 * @author Ivica Cardic
 */
public record AgentSubflowLink(long agentJobId, String agentJobResumeId, @Nullable String requestId) {

    /**
     * @throws IllegalArgumentException when the agent job id is not positive, the resume id is blank, or a request id
     *                                  is given but blank
     */
    public AgentSubflowLink {
        Validate.isTrue(agentJobId > 0, "agentJobId must be positive, was %d", agentJobId);
        Validate.notBlank(agentJobResumeId, "agentJobResumeId");
        Validate.isTrue(requestId == null || !requestId.isBlank(), "requestId must not be blank");
    }

    public static Optional<AgentSubflowLink> fromMetadata(Map<String, ?> metadata) {
        Long agentJobId = MapUtils.getLong(metadata, SubflowRequestConstants.AGENT_JOB_ID);
        String agentJobResumeId = MapUtils.getString(metadata, SubflowRequestConstants.AGENT_JOB_RESUME_ID);

        if (agentJobId == null || agentJobResumeId == null) {
            return Optional.empty();
        }

        return Optional.of(
            new AgentSubflowLink(
                agentJobId, agentJobResumeId, MapUtils.getString(metadata, SubflowRequestConstants.AGENT_REQUEST_ID)));
    }

    public Map<String, Object> toMetadata() {
        Map<String, Object> metadata = new HashMap<>();

        metadata.put(SubflowRequestConstants.AGENT_JOB_ID, agentJobId);
        metadata.put(SubflowRequestConstants.AGENT_JOB_RESUME_ID, agentJobResumeId);

        if (requestId != null) {
            metadata.put(SubflowRequestConstants.AGENT_REQUEST_ID, requestId);
        }

        return metadata;
    }
}
