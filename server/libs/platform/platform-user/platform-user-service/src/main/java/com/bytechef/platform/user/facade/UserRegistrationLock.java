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

import com.bytechef.platform.user.exception.AccountErrorType;
import com.bytechef.platform.user.exception.AccountResourceException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Supplier;
import net.javacrumbs.shedlock.core.ExtensibleLockProvider;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import net.javacrumbs.shedlock.support.KeepAliveLockProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class UserRegistrationLock implements DisposableBean {

    static final String LOCK_NAME = "user-registration";

    private static final Logger log = LoggerFactory.getLogger(UserRegistrationLock.class);

    private static final Duration LOCK_AT_MOST_FOR = Duration.ofMinutes(1);
    private static final Duration RETRY_INTERVAL = Duration.ofMillis(200);
    private static final Duration WAIT_AT_MOST_FOR = Duration.ofMinutes(1);

    private final Duration lockAtMostFor;
    private final LockProvider lockProvider;
    private final ScheduledExecutorService scheduledExecutorService;
    private final Duration waitAtMostFor;

    @Autowired
    public UserRegistrationLock(LockProvider lockProvider) {
        this(lockProvider, LOCK_AT_MOST_FOR, WAIT_AT_MOST_FOR);
    }

    @SuppressFBWarnings("EI")
    UserRegistrationLock(LockProvider lockProvider, Duration lockAtMostFor, Duration waitAtMostFor) {
        this.lockAtMostFor = lockAtMostFor;
        this.scheduledExecutorService = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform()
                .daemon()
                .name(LOCK_NAME + "-lock")
                .factory());
        this.waitAtMostFor = waitAtMostFor;

        if (lockProvider instanceof ExtensibleLockProvider extensibleLockProvider) {
            this.lockProvider = new KeepAliveLockProvider(extensibleLockProvider, scheduledExecutorService);
        } else {
            this.lockProvider = lockProvider;
        }
    }

    public <T> T callLocked(Supplier<T> supplier) {
        SimpleLock simpleLock = lock();

        try {
            return supplier.get();
        } finally {
            unlock(simpleLock);
        }
    }

    @Override
    public void destroy() {
        scheduledExecutorService.shutdownNow();
    }

    private static AccountResourceException createRegistrationBusyException() {
        return new AccountResourceException("Registration is busy", AccountErrorType.REGISTRATION_BUSY);
    }

    private SimpleLock lock() {
        Instant deadline = Instant.now()
            .plus(waitAtMostFor);

        while (true) {
            Optional<SimpleLock> simpleLockOptional = lockProvider.lock(
                new LockConfiguration(Instant.now(), LOCK_NAME, lockAtMostFor, Duration.ZERO));

            if (simpleLockOptional.isPresent()) {
                return simpleLockOptional.get();
            }

            if (Instant.now()
                .isAfter(deadline)) {

                log.warn("Giving up on a registration: the lock {} was not free within {}", LOCK_NAME, waitAtMostFor);

                throw createRegistrationBusyException();
            }

            try {
                Thread.sleep(RETRY_INTERVAL);
            } catch (InterruptedException interruptedException) {
                Thread.currentThread()
                    .interrupt();

                throw createRegistrationBusyException();
            }
        }
    }

    private static void unlock(SimpleLock simpleLock) {
        try {
            simpleLock.unlock();
        } catch (RuntimeException exception) {
            log.error("Failed to release the lock {}", LOCK_NAME, exception);
        }
    }
}
