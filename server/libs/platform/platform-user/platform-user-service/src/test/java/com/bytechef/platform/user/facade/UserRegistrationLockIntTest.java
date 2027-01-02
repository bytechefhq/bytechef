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

package com.bytechef.platform.user.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * @author Ivica Cardic
 */
@Testcontainers
class UserRegistrationLockIntTest {

    @Container
    private static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine");

    private UserRegistrationLock firstUserRegistrationLock;
    private JdbcTemplate jdbcTemplate;
    private UserRegistrationLock secondUserRegistrationLock;

    @BeforeEach
    void setUp() {
        jdbcTemplate = new JdbcTemplate(createDataSource());

        jdbcTemplate.execute(
            "CREATE TABLE IF NOT EXISTS public.shedlock (name VARCHAR(64) PRIMARY KEY, lock_until TIMESTAMP NOT NULL, "
                +
                "locked_at TIMESTAMP NOT NULL, locked_by VARCHAR(255) NOT NULL)");
        jdbcTemplate.execute("DELETE FROM public.shedlock");

        firstUserRegistrationLock = new UserRegistrationLock(createLockProvider());
        secondUserRegistrationLock = new UserRegistrationLock(createLockProvider());
    }

    @AfterEach
    void tearDown() {
        firstUserRegistrationLock.destroy();
        secondUserRegistrationLock.destroy();
    }

    @Test
    void testSecondCallerWaitsForTheFirst() throws Exception {
        assertThat(runBoth(firstUserRegistrationLock, secondUserRegistrationLock, Duration.ofSeconds(2)))
            .containsExactly("first started", "first finished", "second started");
    }

    @Test
    void testLockIsReleasedAfterAFailure() {
        IllegalStateException exception = new IllegalStateException("Registration failed");

        assertThatThrownBy(() -> firstUserRegistrationLock.callLocked(() -> {
            throw exception;
        })).isSameAs(exception);

        assertThat(secondUserRegistrationLock.<String>callLocked(() -> "called")).isEqualTo("called");
    }

    @Test
    void testFailedReleaseKeepsTheResult() {
        UserRegistrationLock userRegistrationLock = new UserRegistrationLock(
            lockConfiguration -> Optional.of(() -> {
                throw new IllegalStateException("Connection lost");
            }));

        try {
            assertThat(userRegistrationLock.<String>callLocked(() -> "called")).isEqualTo("called");
        } finally {
            userRegistrationLock.destroy();
        }
    }

    @Test
    void testExpiredLockOfAStoppedServerIsTaken() {
        insertLock(-1);

        assertThat(firstUserRegistrationLock.<String>callLocked(() -> "called")).isEqualTo("called");
    }

    @Test
    void testCallerGivesUpWhileAnotherServerHoldsTheLock() {
        insertLock(3600);

        UserRegistrationLock userRegistrationLock = new UserRegistrationLock(
            createLockProvider(), Duration.ofMinutes(1), Duration.ofSeconds(1));

        try {
            assertThatThrownBy(() -> userRegistrationLock.callLocked(() -> "called"))
                .isInstanceOfSatisfying(
                    AccountResourceException.class,
                    accountResourceException -> assertThat(accountResourceException.getErrorKey())
                        .isEqualTo(AccountErrorType.REGISTRATION_BUSY.getErrorKey()));
        } finally {
            userRegistrationLock.destroy();
        }
    }

    @Test
    void testLockIsKeptWhileTheWorkOutlastsItsLimit() throws Exception {
        UserRegistrationLock userRegistrationLock = new UserRegistrationLock(
            createLockProvider(), Duration.ofSeconds(30), Duration.ofMinutes(1));

        try {
            assertThat(runBoth(userRegistrationLock, secondUserRegistrationLock, Duration.ofSeconds(35)))
                .containsExactly("first started", "first finished", "second started");
        } finally {
            userRegistrationLock.destroy();
        }
    }

    private static DataSource createDataSource() {
        return new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    private static LockProvider createLockProvider() {
        return new JdbcTemplateLockProvider(
            JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(createDataSource()))
                .withTableName("public.shedlock")
                .usingDbTime()
                .build());
    }

    private void insertLock(int secondsUntilExpiry) {
        jdbcTemplate.update(
            "INSERT INTO public.shedlock (name, lock_until, locked_at, locked_by) VALUES (?, " +
                "timezone('utc', CURRENT_TIMESTAMP) + make_interval(secs => ?), " +
                "timezone('utc', CURRENT_TIMESTAMP), 'server')",
            UserRegistrationLock.LOCK_NAME, secondsUntilExpiry);
    }

    private static List<String> runBoth(
        UserRegistrationLock firstUserRegistrationLock, UserRegistrationLock secondUserRegistrationLock,
        Duration firstDuration) throws Exception {

        List<String> events = new CopyOnWriteArrayList<>();
        CountDownLatch firstStartedLatch = new CountDownLatch(1);

        CompletableFuture<Boolean> firstFuture = CompletableFuture.supplyAsync(
            () -> firstUserRegistrationLock.callLocked(() -> {
                events.add("first started");

                firstStartedLatch.countDown();

                try {
                    Thread.sleep(firstDuration);
                } catch (InterruptedException interruptedException) {
                    throw new IllegalStateException(interruptedException);
                }

                return events.add("first finished");
            }));

        assertThat(firstStartedLatch.await(30, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<Boolean> secondFuture = CompletableFuture.supplyAsync(
            () -> secondUserRegistrationLock.callLocked(() -> events.add("second started")));

        CompletableFuture.allOf(firstFuture, secondFuture)
            .get(90, TimeUnit.SECONDS);

        return events;
    }
}
