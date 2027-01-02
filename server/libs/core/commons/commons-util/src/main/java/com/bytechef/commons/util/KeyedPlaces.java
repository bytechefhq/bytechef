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

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class KeyedPlaces<K> {

    private static final Logger log = LoggerFactory.getLogger(KeyedPlaces.class);

    private final ConcurrentMap<K, KeyUsage> keyUsages = new ConcurrentHashMap<>();
    private final Duration maxWait;
    private final int placesPerKey;
    private final Semaphore serverSemaphore;

    public KeyedPlaces(int placesPerKey, int placesPerServer, Duration maxWait) {
        this.maxWait = maxWait;
        this.placesPerKey = placesPerKey;
        this.serverSemaphore = new Semaphore(placesPerServer, true);
    }

    public long keyCount() {
        return keyUsages.size();
    }

    public <T> T run(K key, Supplier<T> supplier, Function<Limit, RuntimeException> refusal) {
        KeyUsage keyUsage = keyUsages.compute(key, (currentKey, currentKeyUsage) -> addUser(currentKeyUsage));

        try {
            return runWithPlaces(keyUsage.semaphore(), supplier, refusal);
        } finally {
            keyUsages.computeIfPresent(key, (currentKey, currentKeyUsage) -> removeUser(currentKeyUsage));
        }
    }

    private static void acquire(
        Semaphore semaphore, long deadline, Limit limit, Function<Limit, RuntimeException> refusal) {

        boolean acquired = false;

        try {
            acquired = semaphore.tryAcquire(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interruptedException) {
            log.debug("The wait for a place was interrupted ({})", limit);

            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        }

        if (!acquired) {
            throw refusal.apply(limit);
        }
    }

    private KeyUsage addUser(KeyUsage keyUsage) {
        if (keyUsage == null) {
            return new KeyUsage(new Semaphore(placesPerKey, true), 1);
        }

        return new KeyUsage(keyUsage.semaphore(), keyUsage.userCount() + 1);
    }

    private static KeyUsage removeUser(KeyUsage keyUsage) {
        if (keyUsage.userCount() == 1) {
            return null;
        }

        return new KeyUsage(keyUsage.semaphore(), keyUsage.userCount() - 1);
    }

    private <T> T runWithPlaces(
        Semaphore keySemaphore, Supplier<T> supplier, Function<Limit, RuntimeException> refusal) {

        long deadline = System.nanoTime() + maxWait.toNanos();

        acquire(keySemaphore, deadline, Limit.KEY, refusal);

        try {
            acquire(serverSemaphore, deadline, Limit.SERVER, refusal);

            try {
                return supplier.get();
            } finally {
                serverSemaphore.release();
            }
        } finally {
            keySemaphore.release();
        }
    }

    public enum Limit {
        KEY, SERVER
    }

    private record KeyUsage(Semaphore semaphore, int userCount) {
    }
}
