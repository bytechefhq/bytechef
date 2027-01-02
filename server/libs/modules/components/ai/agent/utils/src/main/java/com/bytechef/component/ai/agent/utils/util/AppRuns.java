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

package com.bytechef.component.ai.agent.utils.util;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class AppRuns {

    private static final Logger log = LoggerFactory.getLogger(AppRuns.class);

    private AppRuns() {
    }

    public static void checkSkillWritingAllowed(ActionContext context, JobService jobService) {
        Origin origin = Origin.UNKNOWN;

        if (context instanceof ActionContextAware actionContextAware) {
            origin = getOrigin(actionContextAware, jobService);
        }

        if (origin == Origin.APP) {
            throw new IllegalStateException("Skills can't be changed in a run that an app started.");
        }

        if (origin == Origin.UNKNOWN) {
            throw new IllegalStateException("Skills can't be changed because this run could not be read.");
        }
    }

    public static Origin getOrigin(ActionContextAware actionContextAware, JobService jobService) {
        Long jobId = actionContextAware.getJobId();

        if (jobId == null || actionContextAware.isEditorEnvironment()) {
            return Origin.OTHER;
        }

        Optional<Job> jobOptional;

        try {
            jobOptional = jobService.fetchJob(jobId);
        } catch (RuntimeException exception) {
            log.warn("Could not read job {} to find out whether an app started it", jobId, exception);

            return Origin.UNKNOWN;
        }

        if (jobOptional.isEmpty()) {
            log.warn("Could not find job {} to find out whether an app started it", jobId);

            return Origin.UNKNOWN;
        }

        Job job = jobOptional.get();

        if (MapUtils.getBoolean(job.getMetadata(), MetadataConstants.STARTED_FROM_APP, false)) {
            return Origin.APP;
        }

        return Origin.OTHER;
    }

    public enum Origin {
        APP, OTHER, UNKNOWN
    }
}
