/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.atlas.execution.remote.web.rest.facade;

import com.bytechef.atlas.execution.dto.JobParametersDTO;
import com.bytechef.atlas.execution.facade.JobFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Hidden
@RestController
@RequestMapping("/remote/job-facade")
public class RemoteJobFacadeController {

    private final JobFacade jobFacade;

    @SuppressFBWarnings("EI")
    public RemoteJobFacadeController(JobFacade jobFacade) {
        this.jobFacade = jobFacade;
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/create-async-job")
    public ResponseEntity<Long> create(@Valid @RequestBody JobParametersDTO jobParametersDTO) {
        return ResponseEntity.ok(jobFacade.createJob(jobParametersDTO));
    }

    @RequestMapping(
        method = RequestMethod.DELETE,
        value = "/delete-job/{id}")
    public ResponseEntity<Void> deleteJob(@PathVariable long id) {
        jobFacade.deleteJob(id);

        return ResponseEntity
            .noContent()
            .build();
    }

    @RequestMapping(
        method = RequestMethod.GET,
        value = "/get-earlier-job-ids/{id}")
    public ResponseEntity<List<Long>> getEarlierJobIds(@PathVariable long id) {
        return ResponseEntity.ok(jobFacade.getEarlierJobIds(id));
    }

    @RequestMapping(
        method = RequestMethod.POST,
        value = "/resume-claimed-job")
    public ResponseEntity<Void> resumeClaimedJob(@Valid @RequestBody ResumeClaimedJobRequest resumeClaimedJobRequest) {
        jobFacade.resumeClaimedJob(
            resumeClaimedJobRequest.id, resumeClaimedJobRequest.taskExecutionId, resumeClaimedJobRequest.data);

        return ResponseEntity
            .noContent()
            .build();
    }

    @SuppressFBWarnings("EI")
    public record ResumeClaimedJobRequest(
        long id, @Nullable Long taskExecutionId, @Nullable Map<String, Object> data) {
    }
}
