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

package com.bytechef.platform.data.table.file.limit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.bytechef.platform.data.table.configuration.exception.DataTableErrorType;
import com.bytechef.platform.data.table.domain.DataTableFileReader;
import com.bytechef.platform.data.table.exception.DataTableFileReadLimitExceededException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * @author Ivica Cardic
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class DataTableFileReadLimiterTest {

    private static final DataTableFileReader ANA_IN_APP_1 = new DataTableFileReader("public", "ana", 1L);
    private static final DataTableFileReader ANA_IN_APP_2 = new DataTableFileReader("public", "ana", 2L);
    private static final DataTableFileReader ANA_ON_THE_PAGE = new DataTableFileReader("public", "ana", null);
    private static final DataTableFileReader VISITOR_OF_APP_1 = new DataTableFileReader("public", null, 1L);
    private static final DataTableFileReader VISITOR_OF_APP_2 = new DataTableFileReader("public", null, 2L);

    private final DataTableFileReadLimiter dataTableFileReadLimiter = new DataTableFileReadLimiterImpl(
        Clock.fixed(Instant.parse("2026-12-26T10:00:00Z"), ZoneOffset.UTC), Duration.ofMillis(200));
    private final CountDownLatch finishLatch = new CountDownLatch(1);
    private final List<Thread> threads = new ArrayList<>();

    @AfterEach
    void afterEach() throws InterruptedException {
        finishLatch.countDown();

        for (Thread thread : threads) {
            thread.join();
        }
    }

    @Test
    void testAPersonSharesThePlacesOfTwoApps() throws InterruptedException {
        occupyPlaces(ANA_IN_APP_1, 2);
        occupyPlaces(ANA_IN_APP_2, 2);

        assertRefused(ANA_IN_APP_1, 2);
        assertRefused(ANA_IN_APP_2, 2);
    }

    @Test
    void testAPersonHasACountForEachApp() {
        exhaustCount(ANA_IN_APP_1);

        assertRefused(ANA_IN_APP_1, 60);
        assertAccepted(ANA_IN_APP_2);
        assertAccepted(ANA_ON_THE_PAGE);
    }

    @Test
    void testThePageAndAnAppShareThePlacesOfAPerson() throws InterruptedException {
        occupyPlaces(ANA_ON_THE_PAGE, 4);

        assertRefused(ANA_IN_APP_1, 2);
        assertAccepted(new DataTableFileReader("public", "ivo", 1L));
    }

    @Test
    void testVisitorsOfTwoAppsShareNothing() throws InterruptedException {
        exhaustCount(VISITOR_OF_APP_1);

        assertRefused(VISITOR_OF_APP_1, 60);
        assertAccepted(VISITOR_OF_APP_2);

        occupyPlaces(VISITOR_OF_APP_2, 4);

        assertRefused(VISITOR_OF_APP_2, 2);
        assertAccepted(new DataTableFileReader("public", null, 3L));
        assertAccepted(ANA_IN_APP_2);
    }

    @Test
    void testTwoTenantsShareNothing() throws InterruptedException {
        occupyPlaces(ANA_IN_APP_1, 4);

        assertRefused(ANA_IN_APP_1, 2);
        assertAccepted(new DataTableFileReader("000001", "ana", 1L));

        exhaustCount(VISITOR_OF_APP_1);

        assertRefused(VISITOR_OF_APP_1, 60);
        assertAccepted(new DataTableFileReader("000001", null, 1L));
    }

    @Test
    void testTheServerHasTenPlaces() throws InterruptedException {
        occupyPlaces(ANA_IN_APP_1, 4);
        occupyPlaces(VISITOR_OF_APP_1, 4);
        occupyPlaces(VISITOR_OF_APP_2, 2);

        assertRefused(new DataTableFileReader("000001", "ivo", null), 2);
    }

    private void assertAccepted(DataTableFileReader reader) {
        assertThat(dataTableFileReadLimiter.<String>read(reader, () -> "ran")).isEqualTo("ran");
    }

    private void assertRefused(DataTableFileReader reader, long retryAfterSeconds) {
        AtomicBoolean ran = new AtomicBoolean();

        assertThatExceptionOfType(DataTableFileReadLimitExceededException.class)
            .isThrownBy(
                () -> dataTableFileReadLimiter.read(
                    reader,
                    () -> {
                        ran.set(true);

                        return "ran";
                    }))
            .withMessage("Too many files are being opened. Try again in a moment.")
            .satisfies(exception -> {
                assertThat(exception.getErrorType()).isEqualTo(DataTableErrorType.FILE_READ_LIMIT_EXCEEDED);
                assertThat(exception.getRetryAfterSeconds()).isEqualTo(retryAfterSeconds);
            });

        assertThat(ran).isFalse();
    }

    private static void await(CountDownLatch countDownLatch) {
        try {
            countDownLatch.await();
        } catch (InterruptedException interruptedException) {
            throw new IllegalStateException(interruptedException);
        }
    }

    private void exhaustCount(DataTableFileReader reader) {
        for (int index = 0; index < 600; index++) {
            assertAccepted(reader);
        }
    }

    private void occupyPlaces(DataTableFileReader reader, int count) throws InterruptedException {
        CountDownLatch runningLatch = new CountDownLatch(count);

        for (int index = 0; index < count; index++) {
            Thread thread = new Thread(
                () -> dataTableFileReadLimiter.read(
                    reader,
                    () -> {
                        runningLatch.countDown();

                        await(finishLatch);

                        return "ran";
                    }));

            threads.add(thread);

            thread.start();
        }

        runningLatch.await();
    }
}
