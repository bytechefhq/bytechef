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

package com.bytechef.automation.configuration.tool;

import com.bytechef.component.exception.ProviderException;
import com.bytechef.exception.AbstractException;
import com.bytechef.exception.ExecutionException;
import java.text.ParseException;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;

/**
 * @author Ivica Cardic
 */
final class EnableFailures {

    private static final int MAX_PROVIDER_MESSAGE_LENGTH = 300;

    private EnableFailures() {
    }

    static String getReason(RuntimeException exception) {
        Throwable cause = exception.getCause();

        if (exception instanceof ExecutionException && cause != null && !isUserFacing(exception)) {
            return toReason(cause);
        }

        return toReason(exception);
    }

    private static boolean isUserFacing(Throwable throwable) {
        String message = throwable.getMessage();
        Throwable cause = throwable.getCause();

        if (message == null || (cause != null && message.equals(cause.toString()))) {
            return false;
        }

        return throwable instanceof ProviderException || throwable instanceof AbstractException ||
            throwable instanceof IllegalArgumentException || cause instanceof ParseException;
    }

    private static String toReason(Throwable throwable) {
        if (isUserFacing(throwable)) {
            return throwable instanceof ProviderException
                ? StringUtils.abbreviate(throwable.getMessage(), MAX_PROVIDER_MESSAGE_LENGTH)
                : throwable.getMessage();
        }

        Throwable rootCause = ExceptionUtils.getRootCause(throwable);

        Class<? extends Throwable> rootCauseClass = rootCause.getClass();

        return rootCauseClass.getSimpleName();
    }
}
