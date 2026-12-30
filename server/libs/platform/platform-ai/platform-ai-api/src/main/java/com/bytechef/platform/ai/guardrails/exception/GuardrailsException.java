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

package com.bytechef.platform.ai.guardrails.exception;

import com.bytechef.platform.ai.usage.RunEndingFailure;
import com.bytechef.platform.component.definition.ai.agent.UnattributedFailure;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class GuardrailsException extends RuntimeException implements RunEndingFailure, UnattributedFailure {

    private static final long serialVersionUID = 1L;

    public GuardrailsException(String message) {
        super(message);
    }

    public GuardrailsException(String message, Throwable cause) {
        super(message, cause);
    }

    public static @Nullable GuardrailsException findCause(Throwable throwable) {
        Throwable cause = throwable;

        while (cause != null) {
            if (cause instanceof GuardrailsException guardrailsException) {
                return guardrailsException;
            }

            cause = cause.getCause();
        }

        return null;
    }

    public static void throwIfCausedBy(Throwable throwable) {
        GuardrailsException guardrailsException = findCause(throwable);

        if (guardrailsException != null) {
            throw guardrailsException;
        }
    }
}
