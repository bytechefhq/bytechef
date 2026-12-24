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

package com.bytechef.platform.workflow.execution.facade;

import com.bytechef.atlas.configuration.domain.WorkflowTask;
import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.domain.TaskExecution;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.component.definition.Respondents;
import com.bytechef.platform.component.definition.Respondents.Place;
import com.bytechef.platform.component.definition.Respondents.Respondent;
import com.bytechef.platform.component.definition.SuspendUtils;
import com.bytechef.platform.workflow.execution.JobResumeId;
import com.bytechef.platform.workflow.execution.JobSuspends;
import com.bytechef.platform.workflow.execution.facade.JobResumeFacade.Responder;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
class ResponderAccessResolver {

    private static final String CLUSTER_ELEMENTS = "clusterElements";
    private static final String PARAMETERS = "parameters";

    private static final Logger log = LoggerFactory.getLogger(ResponderAccessResolver.class);

    private final TaskStateFacade taskStateFacade;

    ResponderAccessResolver(TaskStateFacade taskStateFacade) {
        this.taskStateFacade = taskStateFacade;
    }

    ResponderAccess resolve(
        Job job, JobResumeId jobResumeId, @Nullable TaskExecution taskExecution, Map<String, ?> taskExecutionMetadata,
        @Nullable Responder responder) {

        if (SuspendUtils.extractContinueParameters(taskExecutionMetadata) == null) {
            Map<?, ?> storedContinueParameters = fetchStoredContinueParameters(jobResumeId);

            if (storedContinueParameters == null) {
                if (hasRespondentsParameter(taskExecution)) {
                    log.warn(
                        "Refused a response to job {}: its suspended task has a list of people who can answer, but " +
                            "its suspend cannot be read",
                        job.getId());

                    return ResponderAccess.UNREADABLE;
                }

                if (JobSuspends.isSuspendedForApproval(job) || JobSuspends.isSuspendedForQuestion(job)) {
                    log.warn("Who can answer job {} could not be checked: its suspend cannot be read", job.getId());
                }

                return ResponderAccess.UNRESTRICTED;
            }

            if (!storedContinueParameters.containsKey(MetadataConstants.RESPONDENTS)) {
                return ResponderAccess.UNRESTRICTED;
            }

            log.warn(
                "Refused a response to job {}: the list of people who can answer is stored, but its suspended task " +
                    "cannot be read",
                job.getId());

            return ResponderAccess.UNREADABLE;
        }

        Optional<List<Respondent>> respondentsOptional;

        try {
            respondentsOptional = SuspendUtils.extractRespondents(taskExecutionMetadata);
        } catch (IllegalArgumentException exception) {
            log.warn(
                "Nobody can answer job {}: the list of people who can answer cannot be read", job.getId(),
                exception);

            return ResponderAccess.REFUSED;
        }

        if (respondentsOptional.isEmpty()) {
            return ResponderAccess.UNRESTRICTED;
        }

        if (responder == null) {
            return ResponderAccess.REFUSED;
        }

        Place place = fetchListedPlace(respondentsOptional.get(), responder);

        if (place == null) {
            return ResponderAccess.REFUSED;
        }

        if (Respondents.needsConnection(place) && Collections.disjoint(
            SuspendUtils.extractRespondentConnectionIds(taskExecutionMetadata), responder.connectionIds())) {

            log.warn(
                "A response to job {} names a listed person, but did not come through a connection the request was " +
                    "sent with",
                job.getId());

            return ResponderAccess.REFUSED;
        }

        return ResponderAccess.ALLOWED;
    }

    private @Nullable Map<?, ?> fetchStoredContinueParameters(JobResumeId jobResumeId) {
        Optional<Object> suspendOptional = taskStateFacade.fetchUnlockedValue(jobResumeId);

        return suspendOptional
            .<Map<?, ?>>map(
                suspend -> SuspendUtils.extractContinueParameters(Map.of(MetadataConstants.SUSPEND, suspend)))
            .orElse(null);
    }

    private static boolean hasRespondentsParameter(@Nullable TaskExecution taskExecution) {
        if (taskExecution == null) {
            return false;
        }

        Map<String, ?> parameters = taskExecution.getParameters();

        if (parameters != null && parameters.containsKey(Respondents.RESPONDENTS)) {
            return true;
        }

        WorkflowTask workflowTask = taskExecution.getWorkflowTask();

        if (workflowTask == null) {
            return false;
        }

        Map<String, ?> extensions = workflowTask.getExtensions();

        return hasRespondentsInClusterElements(extensions.get(CLUSTER_ELEMENTS));
    }

    private static boolean hasRespondentsInClusterElements(@Nullable Object clusterElements) {
        if (clusterElements instanceof Collection<?> clusterElementCollection) {
            return clusterElementCollection.stream()
                .anyMatch(ResponderAccessResolver::hasRespondentsInClusterElements);
        }

        if (!(clusterElements instanceof Map<?, ?> clusterElementMap)) {
            return false;
        }

        if (!clusterElementMap.containsKey(PARAMETERS) && !clusterElementMap.containsKey(CLUSTER_ELEMENTS)) {
            return clusterElementMap.values()
                .stream()
                .anyMatch(ResponderAccessResolver::hasRespondentsInClusterElements);
        }

        if (clusterElementMap.get(PARAMETERS) instanceof Map<?, ?> parameters &&
            parameters.containsKey(Respondents.RESPONDENTS)) {

            return true;
        }

        return hasRespondentsInClusterElements(clusterElementMap.get(CLUSTER_ELEMENTS));
    }

    private static @Nullable Place fetchListedPlace(List<Respondent> respondents, Responder responder) {
        if (StringUtils.isBlank(responder.id())) {
            return null;
        }

        return Arrays.stream(Place.values())
            .filter(place -> Objects.equals(place.name(), responder.place()))
            .filter(place -> Respondents.matches(respondents, place, responder.id()))
            .findFirst()
            .orElse(null);
    }

    enum ResponderAccess {
        ALLOWED, REFUSED, UNREADABLE, UNRESTRICTED
    }
}
