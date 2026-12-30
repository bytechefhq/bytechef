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

import static org.assertj.core.api.Assertions.assertThat;

import org.assertj.core.util.Throwables;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ThrowableUtilsTest {

    @Test
    void testWithoutMessagesKeepsOnlyTheClassNamesAndTheStackTraces() {
        IllegalArgumentException causeException = new IllegalArgumentException("Cannot read hidden");
        IllegalStateException exception = new IllegalStateException("Cannot save hidden", causeException);

        exception.addSuppressed(new UnsupportedOperationException("Cannot close hidden"));
        causeException.initCause(exception);

        Throwable throwable = ThrowableUtils.withoutMessages(exception);

        assertThat(throwable.getStackTrace()).isEqualTo(exception.getStackTrace());
        assertThat(Throwables.getStackTrace(throwable))
            .contains(
                "java.lang.IllegalStateException", "java.lang.IllegalArgumentException",
                "java.lang.UnsupportedOperationException")
            .doesNotContain("hidden");
    }
}
