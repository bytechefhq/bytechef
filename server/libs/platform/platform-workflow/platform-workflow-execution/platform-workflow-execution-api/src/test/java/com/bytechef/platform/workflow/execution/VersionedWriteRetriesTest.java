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

package com.bytechef.platform.workflow.execution;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class VersionedWriteRetriesTest {

    @Test
    void testStopsAtTheFirstAttemptThatFinishes() {
        List<Integer> attempts = new ArrayList<>();

        boolean finished = VersionedWriteRetries.retry(() -> "test write", attempt -> {
            attempts.add(attempt);

            return attempt == 2;
        });

        assertThat(finished).isTrue();
        assertThat(attempts).containsExactly(1, 2);
    }

    @Test
    void testGivesUpAfterTheMaximumAttempts() {
        List<Integer> attempts = new ArrayList<>();

        boolean finished = VersionedWriteRetries.retry(3, () -> "test write", attempt -> {
            attempts.add(attempt);

            return false;
        });

        assertThat(finished).isFalse();
        assertThat(attempts).containsExactly(1, 2, 3);
    }

    @Test
    void testStopsAndKeepsTheInterruptWhenInterruptedWhilePausing() {
        List<Integer> attempts = new ArrayList<>();

        try {
            boolean finished = VersionedWriteRetries.retry(() -> "test write", attempt -> {
                attempts.add(attempt);

                Thread.currentThread()
                    .interrupt();

                return false;
            });

            assertThat(finished).isFalse();
            assertThat(attempts).containsExactly(1);
            assertThat(Thread.currentThread()
                .isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
