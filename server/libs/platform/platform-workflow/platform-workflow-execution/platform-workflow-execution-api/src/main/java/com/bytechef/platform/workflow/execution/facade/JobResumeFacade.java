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

import com.bytechef.platform.component.definition.Respondents.Place;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface JobResumeFacade {

    String NOT_ALLOWED_TEXT = "You can't answer this. Ask the person who set it up for access.";

    String NOT_ALLOWED_TITLE = "Not allowed";

    String NOT_YET_SUSPENDED_TEXT = "Still preparing. Try again in a moment.";

    String REVIEWER_REQUIRED_TEXT =
        "This request needs an identified approver. It is still open: an administrator can approve it under " +
            "Approval Tasks in ByteChef.";

    String REVIEWER_REQUIRED_TITLE = "Approver required";

    /**
     * The outcome of a resume. Only {@link #resumeJobStreaming} returns {@link #STREAMING_NOT_ALLOWED}.
     */
    enum JobResumeOutcome {
        OK, INVALID_ID, GONE, JOB_FAILED, NOT_YET_SUSPENDED, NOT_ALLOWED, REVIEWER_REQUIRED, STREAMING_NOT_ALLOWED
    }

    /**
     * Stops a run of the current tenant that waits on an approval: the run becomes
     * {@link com.bytechef.atlas.execution.domain.Job.Status#STOPPED} and its approval links stop working.
     *
     * @param jobId the id of the run
     * @return {@code true} when the run waited on an approval and was stopped, {@code false} when it does not wait on
     *         one
     */
    boolean cancelApproval(long jobId);

    /**
     * Stops a job waiting on a sub-workflow and stops that sub-workflow.
     *
     * @return {@code false} when the job does not wait on a sub-workflow
     */
    boolean cancelSubflowWait(long jobId);

    /**
     * Stops a waiting job, whatever it waits for, and ends its wait.
     *
     * @return {@code false} when the job does not wait
     */
    boolean cancelSuspendedJob(long jobId);

    JobResumeOutcome checkResponder(String id, Responder responder);

    QuestionTextFields fetchQuestionTextFields(String id, Responder responder);

    /**
     * Tells whether a resume id belongs to a run whose suspend waits for an approval decision or for the answer to an
     * agent's question, which only an explicit submission may resolve.
     *
     * @param id the possibly signed resume id
     * @return {@code true} when the run waits, or waited, on an approval or a question
     */
    boolean isHumanResponseResumeId(String id);

    /**
     * Restarts a job only while the failed attempt the caller checked is still its latest one, so of several
     * simultaneous requests exactly one starts the job. Forgets who restarted the job before. Must not be called inside
     * a transaction, because a retry after a concurrent write needs a new one.
     *
     * <p>
     * Throws {@link com.bytechef.platform.workflow.execution.exception.JobRestartRejectedException} and leaves the job
     * as it was when the job is not failed, was started again since, is a sub-workflow job or needs a payment.
     *
     * @param jobId           the id of the job
     * @param failedStartDate the start date of the failed attempt, as read from the database
     */
    void restartFailedJob(long jobId, @Nullable Instant failedStartDate);

    void restartFailedJobKeepingRestarter(long jobId, @Nullable Instant failedStartDate);

    void restartJob(long jobId, @Nullable String restartedBy);

    /**
     * Resumes a job whose suspend deadline passed, without resume data. Does nothing unless the job still waits on the
     * suspend this resume id belongs to, so a deadline that outlived its suspend (answered, failed or stopped job)
     * cannot restart the job. Returns {@link JobResumeOutcome#NOT_YET_SUSPENDED} while the job has not reached the
     * suspend yet, which a deadline that passes before the suspend is stored can hit; the caller retries later. On
     * success the resume id is consumed, so a later answer gets {@link JobResumeOutcome#GONE}. A suspend that waits for
     * an approval is never resumed: its run fails with the expiry as the reason and {@link JobResumeOutcome#JOB_FAILED}
     * is returned.
     */
    JobResumeOutcome resumeExpiredJob(String id);

    /**
     * Resolves a legacy approval link; each approve/reject pair is one-shot. Only a verified signed token is accepted,
     * whatever {@code bytechef.approval.signed-token.required} says: an unsigned, tampered or expired token gets
     * {@link JobResumeOutcome#INVALID_ID}.
     *
     * @param token the signed approval token carried by the link
     * @return the outcome of the resume
     */
    JobResumeOutcome resumeApproval(String token);

    JobResumeOutcome resumeJob(String id, Map<String, Object> data);

    JobResumeOutcome resumeJob(String id, Map<String, Object> data, Responder responder);

    JobResumeOutcome resumeJobWithChoices(String id, Map<Integer, List<Integer>> choices, Responder responder);

    JobResumeOutcome resumeJobWithAnswers(
        String id, Map<Integer, List<Integer>> choices, Map<Integer, String> texts, Responder responder);

    JobResumeOutcome resumeJobWithReply(String id, String reply, Responder responder);

    JobResumeOutcome resumeJobStreaming(String id, Map<String, Object> data, LongConsumer jobIdConsumer);

    JobResumeOutcome resumeJobStreaming(
        String id, Map<String, Object> data, Responder responder, LongConsumer jobIdConsumer);

    JobResumeOutcome resumeRestrictedJob(String id, Map<String, Object> data, Responder responder);

    record QuestionTextField(int index, String label) {
    }

    record QuestionTextFields(JobResumeOutcome outcome, List<QuestionTextField> textFields) {

        public QuestionTextFields {
            textFields = List.copyOf(textFields);
        }
    }

    record Responder(String place, String id, @Nullable String displayName, Set<Long> connectionIds) {

        public Responder {
            connectionIds = connectionIds == null ? Set.of() : Set.copyOf(connectionIds);
        }

        public static Responder byteChef(String id, @Nullable String displayName) {
            return of(Place.BYTECHEF, id, displayName, Set.of());
        }

        public static Responder discord(String id, @Nullable String displayName) {
            return of(Place.DISCORD, id, displayName, Set.of());
        }

        public static Responder microsoftTeamsBot(String id, @Nullable String displayName, Set<Long> connectionIds) {
            return of(Place.MICROSOFT_TEAMS_BOT, id, displayName, connectionIds);
        }

        public static Responder slack(String id, @Nullable String displayName, Set<Long> connectionIds) {
            return of(Place.SLACK, id, displayName, connectionIds);
        }

        public static Responder telegram(String id, @Nullable String displayName, Set<Long> connectionIds) {
            return of(Place.TELEGRAM, id, displayName, connectionIds);
        }

        public static Responder whatsApp(String id, @Nullable String displayName, Set<Long> connectionIds) {
            return of(Place.WHATSAPP, id, displayName, connectionIds);
        }

        private static Responder of(
            Place place, String id, @Nullable String displayName, Set<Long> connectionIds) {

            return new Responder(place.name(), id, displayName, connectionIds);
        }
    }
}
