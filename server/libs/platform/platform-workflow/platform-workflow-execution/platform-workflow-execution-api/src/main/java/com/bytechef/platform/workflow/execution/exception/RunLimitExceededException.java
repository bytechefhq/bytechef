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

package com.bytechef.platform.workflow.execution.exception;

import com.bytechef.exception.TooManyRequestsException;
import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class RunLimitExceededException extends TooManyRequestsException {

    private RunLimitExceededException(String message, @Nullable Duration retryAfter) {
        super(message, retryAfter);
    }

    public static RunLimitExceededException ofConcurrentRuns() {
        return new RunLimitExceededException(
            "Concurrent workflow run limit reached. Try again when a running workflow finishes.", null);
    }

    public static RunLimitExceededException ofRunRate(Duration retryAfter) {
        return new RunLimitExceededException(
            "Workflow run limit reached. Try again in %d seconds.".formatted(retryAfter.toSeconds()), retryAfter);
    }
}
