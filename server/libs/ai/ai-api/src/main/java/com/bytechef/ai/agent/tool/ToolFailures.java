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

package com.bytechef.ai.agent.tool;

import com.bytechef.commons.util.ThrowableUtils;
import com.bytechef.exception.ErrorType;
import com.bytechef.exception.ExecutionException;
import java.util.NoSuchElementException;
import org.slf4j.Logger;
import org.springframework.security.access.AccessDeniedException;

/**
 * @author Ivica Cardic
 */
public final class ToolFailures {

    private ToolFailures() {
    }

    public static ExecutionException toExecutionException(
        Logger log, String invocation, String failureMessage, RuntimeException exception, ErrorType errorType) {

        if (exception instanceof ExecutionException executionException) {
            return executionException;
        }

        if (exception instanceof AccessDeniedException) {
            log.warn("{}: access denied", invocation, ThrowableUtils.withoutMessages(exception));

            return new ExecutionException(
                failureMessage + ": not permitted, the current user lacks permission for this operation", exception,
                errorType);
        }

        if (exception instanceof IllegalArgumentException || exception instanceof NoSuchElementException) {
            log.debug("{}: {}", invocation, failureMessage, ThrowableUtils.withoutMessages(exception));

            return new ExecutionException(failureMessage + ": " + exception.getMessage(), exception, errorType);
        }

        log.error("{}: {}", invocation, failureMessage, ThrowableUtils.withoutMessages(exception));

        return new ExecutionException(
            failureMessage + ": " + ToolErrors.toUserFacingDetail(exception), exception, errorType);
    }
}
