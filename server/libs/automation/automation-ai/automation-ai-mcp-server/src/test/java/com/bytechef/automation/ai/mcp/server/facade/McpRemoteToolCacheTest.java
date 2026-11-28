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

package com.bytechef.automation.ai.mcp.server.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class McpRemoteToolCacheTest {

    private static final List<McpRemoteTool> FIRST_TOOLS = List.of(
        new McpRemoteTool("notion-search", "Searches", Map.of()));
    private static final List<McpRemoteTool> SECOND_TOOLS = List.of(
        new McpRemoteTool("notion-fetch", "Fetches", Map.of()));

    private final AtomicLong nanos = new AtomicLong();

    private McpRemoteToolCache mcpRemoteToolCache;

    @BeforeEach
    void beforeEach() {
        mcpRemoteToolCache = new McpRemoteToolCache(nanos::get);
    }

    @Test
    void testTheLoadedToolsAreCachedPerKey() {
        AtomicInteger loadCount = new AtomicInteger();

        Supplier<List<McpRemoteTool>> loader = () -> {
            loadCount.incrementAndGet();

            return FIRST_TOOLS;
        };

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key1", "entry 1", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key1", "entry 1", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(1);

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key2", "entry 2", () -> SECOND_TOOLS))
            .isEqualTo(SECOND_TOOLS);
    }

    @Test
    void testAFailedFirstLoadReturnsAnEmptyListAndIsRetriedAfterOneMinute() {
        AtomicInteger loadCount = new AtomicInteger();

        Supplier<List<McpRemoteTool>> loader = () -> {
            if (loadCount.incrementAndGet() == 1) {
                throw new IllegalStateException("connection refused");
            }

            return FIRST_TOOLS;
        };

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEmpty();

        advance(Duration.ofSeconds(30));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEmpty();
        assertThat(loadCount.get()).isEqualTo(1);

        advance(Duration.ofSeconds(31));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(2);
    }

    @Test
    void testARefreshReplacesTheToolsAfterFiveMinutes() {
        AtomicInteger loadCount = new AtomicInteger();

        Supplier<List<McpRemoteTool>> loader = () -> loadCount.incrementAndGet() == 1 ? FIRST_TOOLS : SECOND_TOOLS;

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);

        advance(Duration.ofMinutes(4));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(1);

        advance(Duration.ofMinutes(2));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(SECOND_TOOLS);
        assertThat(loadCount.get()).isEqualTo(2);
    }

    @Test
    void testAFailedRefreshKeepsTheLastGoodToolsAndIsNotRetriedForOneMinute() {
        AtomicInteger loadCount = new AtomicInteger();

        Supplier<List<McpRemoteTool>> loader = () -> {
            if (loadCount.incrementAndGet() > 1) {
                throw new IllegalStateException("connection refused");
            }

            return FIRST_TOOLS;
        };

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);

        advance(Duration.ofMinutes(6));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(2);

        advance(Duration.ofSeconds(30));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(2);

        advance(Duration.ofSeconds(31));

        assertThat(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)).isEqualTo(FIRST_TOOLS);
        assertThat(loadCount.get()).isEqualTo(3);
    }

    @Test
    void testAFailedFirstLoadIsSeenByAThreadWaitingForTheSameKey() throws Exception {
        AtomicInteger loadCount = new AtomicInteger();
        CountDownLatch loadStarted = new CountDownLatch(1);
        CountDownLatch releaseLoad = new CountDownLatch(1);

        Supplier<List<McpRemoteTool>> loader = () -> {
            loadCount.incrementAndGet();
            loadStarted.countDown();

            try {
                if (!releaseLoad.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("not released");
                }
            } catch (InterruptedException interruptedException) {
                Thread.currentThread()
                    .interrupt();
            }

            throw new IllegalStateException("connection refused");
        };

        AtomicReference<List<McpRemoteTool>> firstResult = new AtomicReference<>();
        AtomicReference<List<McpRemoteTool>> secondResult = new AtomicReference<>();

        Thread firstThread = new Thread(
            () -> firstResult.set(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)));

        firstThread.start();

        assertThat(loadStarted.await(10, TimeUnit.SECONDS)).isTrue();

        Thread secondThread = new Thread(
            () -> secondResult.set(mcpRemoteToolCache.getMcpRemoteTools("key", "entry", loader)));

        secondThread.start();

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);

        while (secondThread.getState() != Thread.State.BLOCKED && secondThread.getState() != Thread.State.WAITING &&
            System.nanoTime() < deadline) {

            Thread.onSpinWait();
        }

        releaseLoad.countDown();

        firstThread.join(10_000);
        secondThread.join(10_000);

        assertThat(firstResult.get()).isEmpty();
        assertThat(secondResult.get()).isEmpty();
        assertThat(loadCount.get()).isEqualTo(1);
    }

    @Test
    void testASlowLoadForOneKeyDoesNotBlockALoadForAKeyWithTheSameHashCode() throws Exception {
        assertThat("Aa".hashCode()).isEqualTo("BB".hashCode());

        CountDownLatch loadStarted = new CountDownLatch(1);
        CountDownLatch releaseLoad = new CountDownLatch(1);

        Supplier<List<McpRemoteTool>> slowLoader = () -> {
            loadStarted.countDown();

            try {
                if (!releaseLoad.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("not released");
                }
            } catch (InterruptedException interruptedException) {
                Thread.currentThread()
                    .interrupt();
            }

            return FIRST_TOOLS;
        };

        ExecutorService executorService = Executors.newFixedThreadPool(2);

        try {
            Future<List<McpRemoteTool>> slowResult = executorService.submit(
                () -> mcpRemoteToolCache.getMcpRemoteTools("Aa", "entry Aa", slowLoader));

            assertThat(loadStarted.await(10, TimeUnit.SECONDS)).isTrue();

            Future<List<McpRemoteTool>> otherResult = executorService.submit(
                () -> mcpRemoteToolCache.getMcpRemoteTools("BB", "entry BB", () -> SECOND_TOOLS));

            assertThat(otherResult.get(2, TimeUnit.SECONDS)).isEqualTo(SECOND_TOOLS);

            releaseLoad.countDown();

            assertThat(slowResult.get(10, TimeUnit.SECONDS)).isEqualTo(FIRST_TOOLS);
        } finally {
            releaseLoad.countDown();

            executorService.shutdownNow();
        }
    }

    private void advance(Duration duration) {
        nanos.addAndGet(duration.toNanos());
    }
}
