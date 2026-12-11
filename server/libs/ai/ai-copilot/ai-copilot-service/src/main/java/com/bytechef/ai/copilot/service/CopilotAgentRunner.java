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

package com.bytechef.ai.copilot.service;

import com.agui.core.agent.AgentSubscriber;
import com.agui.core.agent.AgentSubscriberParams;
import com.agui.core.agent.RunAgentParameters;
import com.agui.core.event.RunErrorEvent;
import com.agui.core.message.BaseMessage;
import com.agui.core.message.UserMessage;
import com.agui.core.state.State;
import com.agui.server.LocalAgent;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * @author Ivica Cardic
 */
final class CopilotAgentRunner {

    private CopilotAgentRunner() {
    }

    static void runToCompletion(
        LocalAgent localAgent, Map<String, Object> stateMap, String prompt, long timeoutMinutes, String subject) {

        UserMessage userMessage = new UserMessage();

        UUID uuid = UUID.randomUUID();

        userMessage.setId(uuid.toString());

        userMessage.setContent(prompt);

        RunAgentParameters parameters = RunAgentParameters.builder()
            .threadId(uuid.toString())
            .runId(uuid.toString())
            .messages(List.<BaseMessage>of(userMessage))
            .state(new State(stateMap))
            .build();

        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();

        localAgent.runAgent(parameters, new AgentSubscriber() {

            @Override
            public void onRunErrorEvent(RunErrorEvent runErrorEvent) {
                errorRef.compareAndSet(null, new IllegalStateException(runErrorEvent.getError()));

                latch.countDown();
            }

            @Override
            public void onRunFinalized(AgentSubscriberParams params) {
                latch.countDown();
            }

            @Override
            public void onRunFailed(AgentSubscriberParams params, Throwable throwable) {
                errorRef.compareAndSet(null, throwable);

                latch.countDown();
            }
        });

        try {
            if (!latch.await(timeoutMinutes, TimeUnit.MINUTES)) {
                throw new IllegalStateException(
                    subject + " timed out after " + timeoutMinutes + " minutes");
            }
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(subject + " was interrupted", interruptedException);
        }

        Throwable error = errorRef.get();

        if (error != null) {
            throw new IllegalStateException(subject + " failed: " + error.getMessage(), error);
        }
    }
}
