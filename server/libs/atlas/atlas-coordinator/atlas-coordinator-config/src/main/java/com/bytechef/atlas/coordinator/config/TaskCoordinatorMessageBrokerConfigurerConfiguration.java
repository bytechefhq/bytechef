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

package com.bytechef.atlas.coordinator.config;

import static com.bytechef.tenant.TenantContext.CURRENT_TENANT_ID;

import com.bytechef.atlas.coordinator.TaskCoordinator;
import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.coordinator.event.ApplicationEvent;
import com.bytechef.atlas.coordinator.event.ErrorEvent;
import com.bytechef.atlas.coordinator.event.ResumeJobEvent;
import com.bytechef.atlas.coordinator.event.StartJobEvent;
import com.bytechef.atlas.coordinator.event.StopJobEvent;
import com.bytechef.atlas.coordinator.event.TaskExecutionCompleteEvent;
import com.bytechef.atlas.coordinator.message.route.TaskCoordinatorMessageRoute;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.config.ApplicationProperties.Coordinator.Task.Subscriptions;
import com.bytechef.message.broker.config.MessageBrokerConfigurer;
import com.bytechef.message.event.MessageEvent;
import com.bytechef.message.event.MessageEventPostReceiveProcessor;
import com.bytechef.message.event.tracing.MessageEventTracing;
import com.bytechef.tenant.TenantContext;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCoordinator
public class TaskCoordinatorMessageBrokerConfigurerConfiguration {

    private final List<MessageEventPostReceiveProcessor> messageEventPostReceiveProcessors;

    @SuppressFBWarnings("EI")
    public TaskCoordinatorMessageBrokerConfigurerConfiguration(
        List<MessageEventPostReceiveProcessor> messageEventPostReceiveProcessors) {

        this.messageEventPostReceiveProcessors = messageEventPostReceiveProcessors;
    }

    @Bean
    MessageBrokerConfigurer<?> taskCoordinatorMessageBrokerConfigurer(
        MessageEventTracing messageEventTracing, TaskCoordinator taskCoordinator,
        ApplicationProperties applicationProperties) {

        TaskCoordinatorDelegate taskCoordinatorDelegate = new TaskCoordinatorDelegate(
            messageEventPostReceiveProcessors, messageEventTracing, taskCoordinator);

        return (listenerEndpointRegistrar, messageBrokerListenerRegistrar) -> {
            Subscriptions subscriptions = applicationProperties.getCoordinator()
                .getTask()
                .getSubscriptions();

            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.APPLICATION_EVENTS,
                subscriptions.getApplicationEvents(), taskCoordinatorDelegate, "onApplicationEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.ERROR_EVENTS,
                subscriptions.getTaskExecutionErrorEvents(), taskCoordinatorDelegate, "onErrorEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.HEARTBEAT_EVENTS, 1, taskCoordinatorDelegate,
                "onApplicationEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.JOB_RESUME_EVENTS,
                subscriptions.getResumeJobEvents(), taskCoordinatorDelegate, "onResumeJobEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.JOB_START_EVENTS,
                subscriptions.getStartJobEvents(), taskCoordinatorDelegate, "onStartJobEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.JOB_STOP_EVENTS,
                subscriptions.getStopJobEvents(), taskCoordinatorDelegate, "onStopJobEvent");
            messageBrokerListenerRegistrar.registerListenerEndpoint(
                listenerEndpointRegistrar, TaskCoordinatorMessageRoute.TASK_EXECUTION_COMPLETE_EVENTS,
                subscriptions.getTaskExecutionCompleteEvents(), taskCoordinatorDelegate,
                "onTaskExecutionCompleteEvent");
        };
    }

    private record TaskCoordinatorDelegate(
        List<MessageEventPostReceiveProcessor> messageEventPostReceiveProcessors,
        MessageEventTracing messageEventTracing, TaskCoordinator taskCoordinator) {

        public void onApplicationEvent(ApplicationEvent applicationEvent) {
            TenantContext.runWithTenantId(
                (String) applicationEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    applicationEvent, "task.application",
                    () -> taskCoordinator.onApplicationEvent((ApplicationEvent) process(applicationEvent))));
        }

        public void onErrorEvent(ErrorEvent errorEvent) {
            TenantContext.runWithTenantId(
                (String) errorEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    errorEvent, "task.error",
                    () -> taskCoordinator.onErrorEvent((ErrorEvent) process(errorEvent))));
        }

        public void onResumeJobEvent(ResumeJobEvent resumeJobEvent) {
            TenantContext.runWithTenantId(
                (String) resumeJobEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    resumeJobEvent, "job.resume",
                    () -> taskCoordinator.onResumeJobEvent((ResumeJobEvent) process(resumeJobEvent))));
        }

        public void onStartJobEvent(StartJobEvent startJobEvent) {
            TenantContext.runWithTenantId(
                (String) startJobEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    startJobEvent, "job.start",
                    () -> taskCoordinator.onStartJobEvent((StartJobEvent) process(startJobEvent))));
        }

        public void onStopJobEvent(StopJobEvent stopJobEvent) {
            TenantContext.runWithTenantId(
                (String) stopJobEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    stopJobEvent, "job.stop",
                    () -> taskCoordinator.onStopJobEvent((StopJobEvent) process(stopJobEvent))));
        }

        public void onTaskExecutionCompleteEvent(TaskExecutionCompleteEvent taskExecutionCompleteEvent) {
            TenantContext.runWithTenantId(
                (String) taskExecutionCompleteEvent.getMetadata(CURRENT_TENANT_ID),
                () -> messageEventTracing.runWithTraceContext(
                    taskExecutionCompleteEvent, "task.complete",
                    () -> taskCoordinator.onTaskExecutionCompleteEvent(
                        (TaskExecutionCompleteEvent) process(taskExecutionCompleteEvent))));
        }

        private MessageEvent<?> process(MessageEvent<?> messageEvent) {
            for (MessageEventPostReceiveProcessor messageEventPostReceiveProcessor : messageEventPostReceiveProcessors) {
                messageEvent = messageEventPostReceiveProcessor.process(messageEvent);
            }

            return messageEvent;
        }
    }
}
