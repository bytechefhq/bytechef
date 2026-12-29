/*
 * Copyright 2016-2020 the original author or authors.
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
 *
 * Modifications copyright (C) 2025 ByteChef
 */

package com.bytechef.platform.workflow.execution.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.SuspendedJobs;
import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.OptionalUtils;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade;
import com.bytechef.platform.workflow.execution.web.rest.model.JobBasicModel;
import com.bytechef.platform.workflow.execution.web.rest.model.JobModel;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.convert.ConversionService;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * @author Arik Cohen
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("${openapi.openAPIDefinition.base-path.platform:}/internal")
@ConditionalOnCoordinator
public class JobApiController implements JobApi {

    private static final Logger log = LoggerFactory.getLogger(JobApiController.class);

    private final ConversionService conversionService;
    private final JobFacade jobFacade;
    private final JobResumeFacade jobResumeFacade;
    private final JobService jobService;

    @SuppressFBWarnings("EI2")
    public JobApiController(
        ConversionService conversionService, JobFacade jobFacade, JobResumeFacade jobResumeFacade,
        JobService jobService) {

        this.conversionService = conversionService;
        this.jobFacade = jobFacade;
        this.jobResumeFacade = jobResumeFacade;
        this.jobService = jobService;
    }

    @Override
    public ResponseEntity<JobModel> getJob(Long id) {
        return ResponseEntity.ok(conversionService.convert(jobService.getJob(id), JobModel.class));
    }

    @Override
    @SuppressWarnings("rawtypes")
    public ResponseEntity<Page> getJobsPage(Integer pageNumber) {
        return ResponseEntity.ok(
            jobService.getJobsPage(pageNumber)
                .map(job -> conversionService.convert(job, JobBasicModel.class)));
    }

    @Override
    public ResponseEntity<JobModel> getLatestJob() {
        return ResponseEntity.ok(
            conversionService.convert(OptionalUtils.orElse(jobService.fetchLastJob(), null), JobModel.class));
    }

    @Override
    public ResponseEntity<Void> restartJob(Long id) {
        Job job = jobService.getJob(id);

        if (JobSuspends.isAwaitingQuestion(job)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT, "This run waits on a question. Answer it or stop the run.");
        }

        if (SuspendedJobs.isSuspended(job)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Job %s is waiting and continues when its wait ends; stop it before restarting it".formatted(id));
        }

        Optional<String> currentUserLoginOptional = SecurityUtils.fetchCurrentUserLogin();

        jobResumeFacade.restartJob(id, currentUserLoginOptional.orElse(null));

        return ResponseEntity.noContent()
            .build();
    }

    @Override
    public ResponseEntity<Void> stopJob(Long id) {
        if (!stopWaitingJob(id)) {
            jobFacade.stopJob(id);
        }

        return ResponseEntity.noContent()
            .build();
    }

    private boolean stopWaitingJob(long id) {
        try {
            return jobResumeFacade.cancelSuspendedJob(id);
        } catch (OptimisticLockingFailureException exception) {
            log.debug("Job {} changed while it was stopped; leaving the stop to the coordinator", id, exception);

            return false;
        }
    }
}
