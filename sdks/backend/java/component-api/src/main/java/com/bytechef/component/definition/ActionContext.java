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

package com.bytechef.component.definition;

import com.bytechef.component.definition.ActionContext.Approval.Links;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * @author Ivica Cardic
 */
public interface ActionContext extends Context {

    /**
     * Returns the key to send to an API that recognizes repeated requests by an idempotency key, so that running the
     * step again does not repeat its write.
     * <p>
     * When the action runs as a step of a workflow, a retry of the step and a resume after a pause always keep the key.
     * A restart of the run keeps it too, except when the item of the loop, map or each step around it has changed, or
     * when a graph around it reaches the step after another number of transitions.
     * <p>
     * In every other case the key is random, for example in a script, a code workflow, an AI agent tool, a pre, post or
     * finalize task, a test of a single action in the editor or a direct call through the API. The steps of a workflow
     * that an AI agent calls as a tool get new keys with each call, also when a restart of the run makes the agent call
     * it again.
     * <p>
     * The key does not depend on the input of the action or on the request it builds. When the action runs again, after
     * a restart or with a time or random value in the request, the same key can go out with other values. Some APIs
     * then reject the request or return their first answer.
     * <p>
     * An action that makes several writes needs a key for each of them, see {@link #getIdempotencyKey(String)}.
     *
     * @return the idempotency key, never {@code null}
     */
    String getIdempotencyKey();

    /**
     * Returns the idempotency key of one of several writes of the action. It is stable or random under the same
     * conditions as {@link #getIdempotencyKey()}, and differs from that key and from the key of every other operation.
     * <p>
     * {@code perform} and {@code resumePerform} of one step get the same key, so a write after a resume is another
     * write and needs its own operation. An action that writes once per record must put the identity of the record in
     * the operation, for example {@code "createInvoice:" + orderId}, not its position in a list that can change.
     *
     * @param operation the name of the write, which must be the same each time the action runs, such as
     *                  {@code "createInvoice"}
     * @return the idempotency key of the operation, never {@code null}
     * @throws IllegalArgumentException if the operation is blank
     */
    String getIdempotencyKey(String operation);

    /**
     * Returns trace id which originates from micro meter
     *
     * @return traceId
     */
    String getTraceId();

    Links approval(ContextFunction<Approval, Links> approvalFunction);

    <R> R data(ContextFunction<Data, R> dataFunction);

    void event(Consumer<Event> eventConsumer);

    /**
     * Suspends the current action execution. When called during a perform method, the framework will detect the
     * suspension after perform completes and handle it accordingly, regardless of what perform returns.
     *
     * @param suspend the suspension details including continuation parameters and expiration time
     */
    void suspend(Suspend suspend);

    @Deprecated
    interface Approval {
        Links generateLinks();

        record Links(String approvalLink, String disapprovalLink) {
        }
    }

    interface Event {
        void publishActionProgressEvent(int progress);
    }

    interface Data {

        enum Scope {
            CURRENT_EXECUTION("Current Execution"),
            WORKFLOW("Workflow"),
            PRINCIPAL("Principal"), // ProjectDeployment or IntegrationInstance
            ACCOUNT("Account");

            private final String label;

            Scope(String label) {
                this.label = label;
            }

            public String getLabel() {
                return label;
            }
        }

        <T> Optional<T> fetch(Data.Scope scope, String key);

        <T> T get(Data.Scope scope, String key);

        <T> Map<String, T> getAll(Data.Scope scope);

        Void put(Data.Scope scope, String key, Object data);

        Void remove(Data.Scope scope, String key);

        /**
         * Atomically replaces the value with the updater's result; the updater may run more than once and must not have
         * side effects.
         */
        <T> T update(Data.Scope scope, String key, Function<Optional<T>, T> updater);
    }

    /**
     * Represents a suspend state as part of an action execution. It indicates a temporary suspension with accompanying
     * parameters and expiration details.
     *
     * @param continueParameters a map containing parameters required to continue the suspended action
     * @param expiresAt          the timestamp indicating when the suspension expires
     */
    @SuppressFBWarnings("EI")
    record Suspend(Map<String, ?> continueParameters, Instant expiresAt) {

        public static final String CONTINUE_PARAMETERS = "continueParameters";
        public static final String EXPIRES_AT = "expiresAt";
    }
}
