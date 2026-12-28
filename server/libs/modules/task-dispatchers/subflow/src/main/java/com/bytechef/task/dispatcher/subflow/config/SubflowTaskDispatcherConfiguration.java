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

package com.bytechef.task.dispatcher.subflow.config;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.coordinator.task.dispatcher.TaskDispatcherResolverFactory;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.facade.TaskStateFacade;
import com.bytechef.platform.workflow.task.dispatcher.subflow.ChildJobPrincipalFactory;
import com.bytechef.platform.workflow.task.dispatcher.subflow.SubflowResolver;
import com.bytechef.task.dispatcher.subflow.SubflowTaskDispatcher;
import com.bytechef.task.dispatcher.subflow.event.listener.AgentBatchFailureListener;
import com.bytechef.task.dispatcher.subflow.event.listener.AgentSubflowLaunchListener;
import com.bytechef.task.dispatcher.subflow.event.listener.AgentSubflowResumeListener;
import com.bytechef.task.dispatcher.subflow.event.listener.StoppedAgentApplicationEventListener;
import com.bytechef.task.dispatcher.subflow.event.listener.SubflowJobStatusEventListener;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
@ConditionalOnCoordinator
public class SubflowTaskDispatcherConfiguration {

    @Bean("subflowTaskDispatcherResolverFactory_v1")
    TaskDispatcherResolverFactory subflowTaskDispatcherResolverFactory(
        ChildJobPrincipalFactory childJobPrincipalFactory, JobService jobService,
        SubflowResolver subflowResolver) {

        return (taskDispatcher) -> new SubflowTaskDispatcher(
            childJobPrincipalFactory, jobService, subflowResolver);
    }

    @Configuration
    @ConditionalOnCoordinator
    public static class SubflowJobStatusEventListenerConfiguration {

        @Bean
        SubflowJobStatusEventListener subflowJobStatusEventListener(
            Evaluator evaluator, ApplicationEventPublisher eventPublisher, JobService jobService,
            TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

            return new SubflowJobStatusEventListener(
                evaluator, eventPublisher, jobService, taskExecutionService, taskFileStorage);
        }
    }

    @Configuration
    @ConditionalOnCoordinator
    @ConditionalOnClass(name = "com.bytechef.task.dispatcher.suspend.completion.SuspendTaskCompletionHandler")
    public static class AgentSubflowBridgeConfiguration {

        @Bean
        AgentBatchFailureListener agentBatchFailureListener(
            JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService) {

            return new AgentBatchFailureListener(jobFacade, jobResumeFacadeProvider, jobService);
        }

        @Bean
        StoppedAgentApplicationEventListener stoppedAgentApplicationEventListener(
            JobFacade jobFacade, ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService) {

            return new StoppedAgentApplicationEventListener(jobFacade, jobResumeFacadeProvider, jobService);
        }

        @Bean
        AgentSubflowLaunchListener agentSubflowLaunchListener(
            ApplicationEventPublisher eventPublisher, ApplicationProperties applicationProperties,
            ChildJobPrincipalFactory childJobPrincipalFactory, JobFacade jobFacade,
            ObjectProvider<JobResumeFacade> jobResumeFacadeProvider, JobService jobService,
            TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
            TaskStateFacade taskStateFacade) {

            ApplicationProperties.Workflow workflow = applicationProperties.getWorkflow();
            ApplicationProperties.Workflow.Execution execution = workflow.getExecution();
            ApplicationProperties.Workflow.Execution.Agent agent = execution.getAgent();

            return new AgentSubflowLaunchListener(
                eventPublisher, childJobPrincipalFactory, jobFacade, jobResumeFacadeProvider, jobService,
                agent.getMaxSubflowDepth(), taskExecutionService, taskFileStorage, taskStateFacade);
        }

        @Bean
        AgentSubflowResumeListener agentSubflowResumeListener(
            ApplicationEventPublisher eventPublisher, JobFacade jobFacade, JobService jobService,
            TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage) {

            return new AgentSubflowResumeListener(
                eventPublisher, jobFacade, jobService, taskExecutionService, taskFileStorage);
        }
    }
}
