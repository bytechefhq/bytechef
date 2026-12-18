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

package com.bytechef.atlas.execution.config;

import com.bytechef.atlas.configuration.service.WorkflowService;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.factory.ExecutionServiceFactory;
import com.bytechef.atlas.execution.factory.JobFacadeFactory;
import com.bytechef.atlas.execution.repository.ContextRepository;
import com.bytechef.atlas.execution.repository.CounterRepository;
import com.bytechef.atlas.execution.repository.JobRepository;
import com.bytechef.atlas.execution.repository.TaskExecutionRepository;
import com.bytechef.atlas.execution.service.ContextService;
import com.bytechef.atlas.execution.service.CounterService;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.atlas.execution.service.JobStartGuard;
import com.bytechef.atlas.execution.service.TaskExecutionService;
import com.bytechef.atlas.file.storage.TaskFileStorage;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author Ivica Cardic
 */
@Configuration
public class WorkflowExecutionConfiguration {

    @Bean
    ContextService contextService(
        ContextRepository contextRepository, ExecutionServiceFactory executionServiceFactory) {

        return executionServiceFactory.createContextService(contextRepository);
    }

    @Bean
    JobFacade jobFacade(
        ApplicationEventPublisher eventPublisher, ContextService contextService, JobFacadeFactory jobFacadeFactory,
        JobService jobService, TaskExecutionService taskExecutionService, TaskFileStorage taskFileStorage,
        WorkflowService workflowService) {

        return jobFacadeFactory.createJobFacade(
            eventPublisher, contextService, jobService, taskExecutionService, taskFileStorage, workflowService);
    }

    @Bean
    JobService jobService(
        ExecutionServiceFactory executionServiceFactory, JobRepository jobRepository,
        ObjectProvider<JobStartGuard> jobStartGuards) {

        List<JobStartGuard> orderedJobStartGuards = jobStartGuards.orderedStream()
            .toList();

        return executionServiceFactory.createJobService(jobRepository, orderedJobStartGuards);
    }

    @Bean
    CounterService counterService(
        CounterRepository counterRepository, ExecutionServiceFactory executionServiceFactory) {

        return executionServiceFactory.createCounterService(counterRepository);
    }

    @Bean
    TaskExecutionService taskExecutionService(
        ExecutionServiceFactory executionServiceFactory, TaskExecutionRepository taskExecutionRepository) {

        return executionServiceFactory.createTaskExecutionService(taskExecutionRepository);
    }
}
