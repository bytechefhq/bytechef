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

package com.bytechef.component.ai.agent.action.event.listener;

import com.bytechef.component.ai.agent.action.event.ToolExecutionEvent;

/**
 * Listener interface for observing tool execution events. Implementations receive a {@link ToolExecutionEvent} after
 * each tool call completes. A sub-workflow call that suspends the agent is reported once, when the agent resumes with
 * its result and before the model is asked again. A call deferred while a batch of sub-workflow calls is open is
 * reported when it is replayed after the batch.
 *
 * @author Ivica Cardic
 */
@FunctionalInterface
public interface ToolExecutionListener {

    void onToolExecution(ToolExecutionEvent toolExecutionEvent);
}
