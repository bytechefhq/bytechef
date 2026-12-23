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

package com.bytechef.platform.component.definition;

import static com.bytechef.component.definition.approval.ApprovalChannelFunction.APPROVAL_CHANNELS;

import com.bytechef.component.definition.ClusterElementDefinition.ClusterElementType;
import java.util.List;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public interface WaitComponentDefinition extends ClusterRootComponentDefinition {

    String AFTER_TIME_INTERVAL = "afterTimeInterval";
    String ASK_AND_WAIT = "askAndWait";
    String AT_SPECIFIED_TIME = "atSpecifiedTime";
    String ON_WEBHOOK_CALL = "onWebhookCall";

    @Override
    default List<ClusterElementType> getClusterElementTypes() {
        return List.of(APPROVAL_CHANNELS);
    }

    @Override
    default Map<String, List<String>> getActionClusterElementTypes() {
        return Map.of(
            AFTER_TIME_INTERVAL, List.of(),
            ASK_AND_WAIT, List.of(APPROVAL_CHANNELS.name()),
            AT_SPECIFIED_TIME, List.of(),
            ON_WEBHOOK_CALL, List.of());
    }
}
