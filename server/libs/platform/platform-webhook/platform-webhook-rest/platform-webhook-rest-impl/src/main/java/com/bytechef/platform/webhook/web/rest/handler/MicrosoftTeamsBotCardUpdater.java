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

package com.bytechef.platform.webhook.web.rest.handler;

import com.bytechef.platform.connection.domain.Connection;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public class MicrosoftTeamsBotCardUpdater {

    static final String CARD_CONTENT_TYPE = "application/vnd.microsoft.card.adaptive";

    private static final int MAX_CONCURRENT_UPDATES = 10;
    private static final int MAX_RESOLVED_CARDS = 1000;
    private static final int MAX_UPDATE_WAIT_SECONDS = 60;
    private static final Duration RESOLVED_CARD_LIFETIME = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(MicrosoftTeamsBotCardUpdater.class);

    private final Clock clock;
    private final MicrosoftTeamsBotClient microsoftTeamsBotClient;
    private final SequencedMap<URI, Instant> resolvedCards = new LinkedHashMap<>();
    private final Executor updateExecutor;
    private final Semaphore updateSemaphore = new Semaphore(MAX_CONCURRENT_UPDATES);

    @SuppressFBWarnings("EI")
    public MicrosoftTeamsBotCardUpdater(
        MicrosoftTeamsBotClient microsoftTeamsBotClient, Clock clock, Executor updateExecutor) {

        this.clock = clock;
        this.microsoftTeamsBotClient = microsoftTeamsBotClient;
        this.updateExecutor = updateExecutor;
    }

    void scheduleUpdate(
        String serviceUrl, @Nullable String conversationId, @Nullable String activityId, List<Connection> connections,
        Map<String, Object> card, boolean resolved) {

        URI uri = MicrosoftTeamsBotClient.toActivityUri(serviceUrl, conversationId, activityId);

        if (uri == null) {
            log.warn("{}: the request has no usable address of the message", toFailure(connections));

            return;
        }

        if (resolved) {
            rememberResolvedCard(uri);
        }

        try {
            updateExecutor.execute(() -> {
                if (!update(uri, connections, card, resolved) && resolved) {
                    forgetResolvedCard(uri);
                }
            });
        } catch (RejectedExecutionException rejectedExecutionException) {
            if (resolved) {
                forgetResolvedCard(uri);
            }

            log.warn("{}: {}", toFailure(connections), getFailureName(rejectedExecutionException));
        }
    }

    private void rememberResolvedCard(URI uri) {
        Instant now = clock.instant();

        synchronized (resolvedCards) {
            Collection<Instant> expirations = resolvedCards.values();

            expirations.removeIf(expiration -> !expiration.isAfter(now));

            resolvedCards.remove(uri);

            if (resolvedCards.size() >= MAX_RESOLVED_CARDS) {
                resolvedCards.pollFirstEntry();
            }

            resolvedCards.put(uri, now.plus(RESOLVED_CARD_LIFETIME));
        }
    }

    private void forgetResolvedCard(URI uri) {
        synchronized (resolvedCards) {
            resolvedCards.remove(uri);
        }
    }

    private boolean isResolvedCard(URI uri) {
        Instant now = clock.instant();

        synchronized (resolvedCards) {
            Instant expiration = resolvedCards.get(uri);

            return expiration != null && expiration.isAfter(now);
        }
    }

    private boolean update(URI uri, List<Connection> connections, Map<String, Object> card, boolean resolved) {
        boolean acquired = false;

        try {
            acquired = updateSemaphore.tryAcquire(MAX_UPDATE_WAIT_SECONDS, TimeUnit.SECONDS);

            if (acquired) {
                return !resolved && isResolvedCard(uri) || microsoftTeamsBotClient.updateCard(uri, connections, card);
            }

            log.warn("{}: too many updates are in progress", toFailure(connections));
        } catch (InterruptedException interruptedException) {
            Thread currentThread = Thread.currentThread();

            currentThread.interrupt();
        } catch (RuntimeException runtimeException) {
            log.warn("{}: {}", toFailure(connections), getFailureName(runtimeException));
        } finally {
            if (acquired) {
                updateSemaphore.release();
            }
        }

        return false;
    }

    private static String toFailure(List<Connection> connections) {
        return MicrosoftTeamsBotClient.toFailure("Could not update a Microsoft Teams card", connections);
    }

    static String getFailureName(RuntimeException runtimeException) {
        Throwable cause = runtimeException.getCause();

        Class<? extends Throwable> failureClass = cause == null ? runtimeException.getClass() : cause.getClass();

        return failureClass.getName();
    }
}
