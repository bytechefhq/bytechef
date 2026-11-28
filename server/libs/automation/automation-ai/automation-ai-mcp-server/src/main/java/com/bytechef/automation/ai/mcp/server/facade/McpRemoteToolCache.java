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

import com.bytechef.platform.component.definition.ai.agent.McpRemoteTool;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
class McpRemoteToolCache {

    private static final Logger log = LoggerFactory.getLogger(McpRemoteToolCache.class);

    static final Duration EXPIRE_AFTER_ACCESS = Duration.ofHours(1);
    static final Duration FAILED_LOAD_RETRY_DELAY = Duration.ofMinutes(1);
    static final long MAXIMUM_SIZE = 10_000;
    static final Duration REFRESH_INTERVAL = Duration.ofMinutes(5);

    private final Cache<String, Entry> entries;
    private final ConcurrentMap<String, CompletableFuture<Entry>> inFlightLoads = new ConcurrentHashMap<>();
    private final Ticker ticker;

    McpRemoteToolCache(Ticker ticker) {
        this.entries = Caffeine.newBuilder()
            .ticker(ticker)
            .expireAfterAccess(EXPIRE_AFTER_ACCESS)
            .maximumSize(MAXIMUM_SIZE)
            .build();
        this.ticker = ticker;
    }

    List<McpRemoteTool> getMcpRemoteTools(String key, String source, Supplier<List<McpRemoteTool>> loader) {
        Entry entry = entries.getIfPresent(key);

        if (entry == null || entry.needsLoad(ticker.read())) {
            entry = loadOnce(key, source, loader);
        }

        List<McpRemoteTool> mcpRemoteTools = entry.mcpRemoteTools();

        return mcpRemoteTools == null ? List.of() : mcpRemoteTools;
    }

    private Entry loadOnce(String key, String source, Supplier<List<McpRemoteTool>> loader) {
        CompletableFuture<Entry> loadFuture = new CompletableFuture<>();

        CompletableFuture<Entry> inFlightLoad = inFlightLoads.putIfAbsent(key, loadFuture);

        if (inFlightLoad != null) {
            return inFlightLoad.join();
        }

        try {
            Entry entry = load(entries.getIfPresent(key), source, loader);

            entries.put(key, entry);

            loadFuture.complete(entry);

            return entry;
        } catch (RuntimeException | Error throwable) {
            loadFuture.completeExceptionally(throwable);

            throw throwable;
        } finally {
            inFlightLoads.remove(key, loadFuture);
        }
    }

    private Entry load(@Nullable Entry currentEntry, String source, Supplier<List<McpRemoteTool>> loader) {
        long now = ticker.read();

        if (currentEntry != null && !currentEntry.needsLoad(now)) {
            return currentEntry;
        }

        try {
            return new Entry(List.copyOf(loader.get()), now, null);
        } catch (RuntimeException exception) {
            log.warn(
                "Listing the tools of {} failed, next attempt in {}: {}", source, FAILED_LOAD_RETRY_DELAY,
                exception.getMessage());

            if (currentEntry == null) {
                return new Entry(null, now, now);
            }

            return new Entry(currentEntry.mcpRemoteTools(), currentEntry.loadedAt(), now);
        }
    }

    private record Entry(@Nullable List<McpRemoteTool> mcpRemoteTools, long loadedAt, @Nullable Long failedAt) {

        boolean needsLoad(long now) {
            if (failedAt != null && now - failedAt < FAILED_LOAD_RETRY_DELAY.toNanos()) {
                return false;
            }

            return mcpRemoteTools == null || now - loadedAt >= REFRESH_INTERVAL.toNanos();
        }
    }
}
