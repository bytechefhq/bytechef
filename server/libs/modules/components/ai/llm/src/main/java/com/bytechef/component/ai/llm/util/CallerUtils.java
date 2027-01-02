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

package com.bytechef.component.ai.llm.util;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.commons.util.MapUtils;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.JobContextAware;
import com.bytechef.platform.constant.JobInputConstants;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class CallerUtils {

    private static final Logger log = LoggerFactory.getLogger(CallerUtils.class);

    private CallerUtils() {
    }

    public static boolean isCallerKnown(
        String componentName, int componentVersion, String clusterElementName, ActionContext context,
        JobService jobService) {

        ActionContextAware actionContextAware = toActionContextAware(
            componentName, componentVersion, clusterElementName, context);

        if (actionContextAware == null || actionContextAware.isEditorEnvironment()) {
            return false;
        }

        Long jobId = actionContextAware.getJobId();

        if (jobId == null) {
            return false;
        }

        try {
            Optional<Job> jobOptional = jobService.fetchJob(jobId);

            return jobOptional.filter(CallerUtils::isCallerKnown)
                .isPresent();
        } catch (RuntimeException runtimeException) {
            log.warn("Could not read job {} to find out who started it", jobId, runtimeException);

            return false;
        }
    }

    private static boolean isCallerKnown(Job job) {
        Map<String, ?> inputs = job.getInputs();

        return MapUtils.getBoolean(job.getMetadata(), MetadataConstants.STARTED_FROM_APP, false) &&
            !JobInputConstants.CALLER_INPUT.equals(inputs.get(JobInputConstants.TRIGGER_NAME_INPUT)) &&
            inputs.get(JobInputConstants.CALLER_INPUT) instanceof Map<?, ?>;
    }

    private static @Nullable ActionContextAware toActionContextAware(
        String componentName, int componentVersion, String clusterElementName, ActionContext context) {

        if (context instanceof ActionContextAware actionContextAware) {
            return actionContextAware;
        }

        if (context instanceof JobContextAware jobContextAware && jobContextAware.toActionContext(
            componentName, componentVersion, clusterElementName,
            null) instanceof ActionContextAware actionContextAware) {

            return actionContextAware;
        }

        return null;
    }
}
