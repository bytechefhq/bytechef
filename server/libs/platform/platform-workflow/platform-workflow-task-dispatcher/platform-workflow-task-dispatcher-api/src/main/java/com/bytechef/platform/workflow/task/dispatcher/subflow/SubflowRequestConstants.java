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

import com.bytechef.platform.component.constant.MetadataConstants;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public final class SubflowRequestConstants {

    public static final String PENDING_SUBFLOW = "__BYTECHEF_PENDING_SUBFLOW__";

    public static final String PENDING_SUBFLOWS = "__BYTECHEF_PENDING_SUBFLOWS__";

    public static final String AGENT_JOB_ID = "__BYTECHEF_AGENT_JOB_ID__";

    public static final String AGENT_JOB_RESUME_ID = "__BYTECHEF_AGENT_JOB_RESUME_ID__";

    public static final String AGENT_REQUEST_ID = "__BYTECHEF_AGENT_REQUEST_ID__";

    public static final String LAUNCHED_SUBFLOW_RESUME_ID = "__BYTECHEF_LAUNCHED_SUBFLOW_RESUME_ID__";

    public static final String SUBFLOW_DEPTH = "__BYTECHEF_SUBFLOW_DEPTH__";

    public static final List<String> AGENT_LINK_KEYS = List.of(
        AGENT_JOB_ID, AGENT_JOB_RESUME_ID, AGENT_REQUEST_ID, LAUNCHED_SUBFLOW_RESUME_ID,
        MetadataConstants.SUBFLOW_BATCH, MetadataConstants.SUBFLOW_JOB);

    private SubflowRequestConstants() {
    }
}
