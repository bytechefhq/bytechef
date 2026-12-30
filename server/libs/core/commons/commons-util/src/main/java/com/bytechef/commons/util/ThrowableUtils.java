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

package com.bytechef.commons.util;

import java.util.IdentityHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class ThrowableUtils {

    private ThrowableUtils() {
    }

    public static Throwable withoutMessages(Throwable throwable) {
        return withoutMessages(throwable, new IdentityHashMap<>());
    }

    private static Throwable withoutMessages(Throwable throwable, Map<Throwable, Throwable> visitedThrowables) {
        Class<? extends Throwable> throwableClass = throwable.getClass();

        Throwable throwableWithoutMessage = new ThrowableWithoutMessage(throwableClass.getName());

        throwableWithoutMessage.setStackTrace(throwable.getStackTrace());

        visitedThrowables.put(throwable, throwableWithoutMessage);

        Throwable cause = throwable.getCause();

        if (isUnvisited(cause, visitedThrowables)) {
            throwableWithoutMessage.initCause(withoutMessages(cause, visitedThrowables));
        }

        for (Throwable suppressedThrowable : throwable.getSuppressed()) {
            if (isUnvisited(suppressedThrowable, visitedThrowables)) {
                throwableWithoutMessage.addSuppressed(withoutMessages(suppressedThrowable, visitedThrowables));
            }
        }

        return throwableWithoutMessage;
    }

    private static boolean isUnvisited(
        @Nullable Throwable throwable, Map<Throwable, Throwable> visitedThrowables) {

        return throwable != null && !visitedThrowables.containsKey(throwable);
    }

    private static final class ThrowableWithoutMessage extends Exception {

        private ThrowableWithoutMessage(String className) {
            super(className);
        }
    }
}
