/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.facade;

import com.bytechef.atlas.execution.facade.JobFacade;
import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.constant.PlatformType;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.platform.workflow.execution.service.TriggerExecutionService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class IntegrationInstanceJobCleanup {

    private final JobFacade jobFacade;
    private final PrincipalJobService principalJobService;
    private final TriggerExecutionService triggerExecutionService;

    @SuppressFBWarnings("EI")
    public IntegrationInstanceJobCleanup(
        JobFacade jobFacade, PrincipalJobService principalJobService,
        TriggerExecutionService triggerExecutionService) {

        this.jobFacade = jobFacade;
        this.principalJobService = principalJobService;
        this.triggerExecutionService = triggerExecutionService;
    }

    @Transactional
    public void deleteJobs(List<Long> integrationInstanceIds) {
        List<Long> jobIds = integrationInstanceIds.stream()
            .flatMap(integrationInstanceId -> CollectionUtils.stream(
                principalJobService.getJobIds(integrationInstanceId, PlatformType.EMBEDDED)))
            .distinct()
            .sorted(Comparator.reverseOrder())
            .toList();

        for (long jobId : jobIds) {
            triggerExecutionService.deleteJobTriggerExecution(jobId);

            principalJobService.deletePrincipalJobs(jobId, PlatformType.EMBEDDED);
        }

        for (long jobId : jobIds) {
            jobFacade.deleteJob(jobId);
        }
    }
}
