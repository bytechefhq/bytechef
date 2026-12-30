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

package com.bytechef.platform.discord.gateway.manager;

import com.bytechef.platform.discord.gateway.bot.DiscordBotConnection;
import com.bytechef.platform.discord.gateway.bot.DiscordBotConnectionFactory;
import com.bytechef.platform.discord.gateway.claim.DiscordBotClaims;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayStatus;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import com.bytechef.platform.discord.gateway.domain.DiscordBots;
import com.bytechef.platform.discord.gateway.event.DiscordBotsChangedEvent;
import com.bytechef.platform.discord.gateway.facade.DiscordBotFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;

/**
 * @author Ivica Cardic
 */
public class DiscordBotManager implements DisposableBean, SmartLifecycle {

    private static final Comparator<DiscordBot> DISCORD_BOT_COMPARATOR = Comparator.comparing(DiscordBot::tenantId)
        .thenComparing(DiscordBot::workflowExecutionId)
        .thenComparing(DiscordBot::connectionId);
    private static final Logger log = LoggerFactory.getLogger(DiscordBotManager.class);

    private final DiscordBotClaims discordBotClaims;
    private final DiscordBotConnectionFactory discordBotConnectionFactory;
    private final DiscordBotFacade discordBotFacade;
    private final DiscordBotManagerTimings discordBotManagerTimings;
    private final Executor executor;
    private final Map<String, HeldBot> heldBots = new ConcurrentHashMap<>();
    private volatile List<DiscordBot> lastDiscordBots = List.of();
    private volatile Set<DiscordBot> leftOutDiscordBots = Set.of();
    private final ReentrantLock lock = new ReentrantLock();
    private final ScheduledExecutorService passScheduledExecutorService;
    private volatile List<DiscordBot> refusedDiscordBots = List.of();
    private boolean readAgain;
    private boolean reading;
    private volatile boolean running;
    private final List<Future<?>> scheduledFutures = new ArrayList<>();
    private final ScheduledExecutorService timerScheduledExecutorService;
    private volatile @Nullable Map<String, DiscordBot> wantedBots;

    @SuppressFBWarnings("EI")
    public DiscordBotManager(
        DiscordBotClaims discordBotClaims, DiscordBotConnectionFactory discordBotConnectionFactory,
        DiscordBotFacade discordBotFacade, DiscordBotManagerTimings discordBotManagerTimings, Executor executor,
        ScheduledExecutorService passScheduledExecutorService,
        ScheduledExecutorService timerScheduledExecutorService) {

        this.discordBotClaims = discordBotClaims;
        this.discordBotConnectionFactory = discordBotConnectionFactory;
        this.discordBotFacade = discordBotFacade;
        this.discordBotManagerTimings = discordBotManagerTimings;
        this.executor = executor;
        this.passScheduledExecutorService = passScheduledExecutorService;
        this.timerScheduledExecutorService = timerScheduledExecutorService;
    }

    @Override
    public void destroy() {
        stop();

        passScheduledExecutorService.shutdownNow();
        timerScheduledExecutorService.shutdown();
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @SuppressWarnings("PMD.UnusedFormalParameter")
    public void onDiscordBotsChangedEvent(DiscordBotsChangedEvent discordBotsChangedEvent) {
        requestRead();
    }

    @Override
    public void start() {
        lock.lock();

        try {
            if (running) {
                return;
            }

            running = true;

            schedule(timerScheduledExecutorService, this::requestRead, discordBotManagerTimings.readInterval(), true);
            schedule(
                timerScheduledExecutorService, this::closeExpiredBots,
                discordBotManagerTimings.deadlineCheckInterval(), false);
            schedule(passScheduledExecutorService, this::runPass, discordBotManagerTimings.passInterval(), false);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void stop() {
        lock.lock();

        try {
            if (!running) {
                return;
            }

            running = false;

            for (Future<?> scheduledFuture : scheduledFutures) {
                scheduledFuture.cancel(false);
            }

            scheduledFutures.clear();
        } finally {
            lock.unlock();
        }

        List<HeldBot> closedBots = List.copyOf(heldBots.values());

        heldBots.clear();

        for (HeldBot closedBot : closedBots) {
            closedBot.discordBotConnection.close();
        }

        awaitMessages(closedBots);
        releaseBots(closedBots);

        lastDiscordBots = List.of();
        wantedBots = null;
    }

    private void awaitMessages(List<HeldBot> closedBots) {
        Duration shutdownTimeout = discordBotManagerTimings.shutdownTimeout();

        long endNanoTime = System.nanoTime() + shutdownTimeout.toNanos();
        int unfinishedMessages = 0;

        for (HeldBot closedBot : closedBots) {
            Duration remaining = Duration.ofNanos(Math.max(0, endNanoTime - System.nanoTime()));

            unfinishedMessages += closedBot.discordBotConnection.awaitMessages(remaining);
        }

        if (unfinishedMessages > 0) {
            log.warn("{} Discord messages were still waiting when the server stopped", unfinishedMessages);
        }
    }

    private void closeExpiredBots() {
        for (Map.Entry<String, HeldBot> entry : heldBots.entrySet()) {
            HeldBot heldBot = entry.getValue();

            if (System.nanoTime() - heldBot.deadlineNanoTime >= 0 && heldBots.remove(entry.getKey(), heldBot)) {
                log.warn(
                    "Discord bot {} is disconnected, because its claim could not be renewed in time", entry.getKey());

                try {
                    heldBot.discordBotConnection.close();
                } catch (RuntimeException | Error throwable) {
                    logFailure("close Discord bot " + entry.getKey(), throwable);
                }
            }
        }
    }

    private void closeHeldBot(String botId) {
        HeldBot heldBot = heldBots.remove(botId);

        if (heldBot != null) {
            heldBot.discordBotConnection.close();
        }
    }

    private void closeUnwantedBots(Map<String, DiscordBot> currentBots) {
        for (Map.Entry<String, HeldBot> entry : heldBots.entrySet()) {
            String botId = entry.getKey();
            HeldBot heldBot = entry.getValue();
            DiscordBot wantedBot = currentBots.get(botId);

            DiscordBot heldDiscordBot = heldBot.getDiscordBot();

            if (wantedBot == null) {
                log.info("Discord bot {} is disconnected, because no published workflow uses it", botId);

                closeHeldBot(botId);
                release(botId);
            } else if (!isSameTarget(wantedBot, heldDiscordBot)) {
                log.info("Discord bot {} is connected anew for another workflow or connection", botId);

                closeHeldBot(botId);
            }
        }
    }

    private List<DiscordBot> findRefusedDiscordBots(List<DiscordBot> discordBots) {
        List<DiscordBot> currentRefusedDiscordBots = new ArrayList<>();

        for (DiscordBot discordBot : discordBots) {
            HeldBot heldBot = heldBots.get(discordBot.botId());

            boolean refused;

            if (heldBot != null && isSameTarget(discordBot, heldBot.getDiscordBot())) {
                refused = heldBot.discordBotConnection.getStatus() == DiscordGatewayStatus.FAILED;
            } else {
                refused = hasTarget(refusedDiscordBots, discordBot);
            }

            if (refused) {
                currentRefusedDiscordBots.add(discordBot);
            }
        }

        return currentRefusedDiscordBots;
    }

    private static boolean hasTarget(List<DiscordBot> discordBots, DiscordBot discordBot) {
        for (DiscordBot otherDiscordBot : discordBots) {
            if (Objects.equals(discordBot.botId(), otherDiscordBot.botId()) &&
                isSameTarget(discordBot, otherDiscordBot)) {

                return true;
            }
        }

        return false;
    }

    private static boolean isListed(List<DiscordBot> discordBots, DiscordBot lastDiscordBot) {
        for (DiscordBot discordBot : discordBots) {
            if (Objects.equals(discordBot.tenantId(), lastDiscordBot.tenantId()) &&
                Objects.equals(discordBot.workflowExecutionId(), lastDiscordBot.workflowExecutionId())) {

                return true;
            }
        }

        return false;
    }

    private static boolean isSameTarget(DiscordBot discordBot, DiscordBot otherDiscordBot) {
        return Objects.equals(discordBot.tenantId(), otherDiscordBot.tenantId()) &&
            Objects.equals(discordBot.workflowExecutionId(), otherDiscordBot.workflowExecutionId()) &&
            discordBot.connectionId() == otherDiscordBot.connectionId();
    }

    private static void logFailure(String action, Throwable throwable) {
        Class<? extends Throwable> throwableClass = throwable.getClass();

        log.warn("Unable to {}: {}", action, throwableClass.getSimpleName());
    }

    private void readBots() {
        boolean again = true;

        while (again) {
            try {
                setBots(discordBotFacade.getDiscordBots());

                passScheduledExecutorService.execute(this::runPass);
            } catch (RuntimeException | Error throwable) {
                logFailure("read the Discord bots of the published workflows", throwable);
            }

            lock.lock();

            try {
                again = readAgain && running;

                readAgain = false;
                reading = again;
            } finally {
                lock.unlock();
            }
        }
    }

    private void release(String botId) {
        try {
            discordBotClaims.release(botId);
        } catch (RuntimeException exception) {
            logFailure("release Discord bot " + botId, exception);
        }
    }

    private void releaseBots(List<HeldBot> closedBots) {
        if (closedBots.isEmpty()) {
            return;
        }

        Duration shutdownTimeout = discordBotManagerTimings.shutdownTimeout();

        Future<?> future = passScheduledExecutorService.submit(() -> {
            for (HeldBot closedBot : closedBots) {
                DiscordBot discordBot = closedBot.getDiscordBot();

                release(discordBot.botId());
            }
        });

        try {
            future.get(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread thread = Thread.currentThread();

            thread.interrupt();
        } catch (ExecutionException | TimeoutException exception) {
            logFailure("release the Discord bots", exception);
        }
    }

    private void renewBot(DiscordBot discordBot) {
        String botId = discordBot.botId();
        long startNanoTime = System.nanoTime();

        if (!discordBotClaims.claimOrRenew(botId)) {
            if (heldBots.containsKey(botId)) {
                log.info("Discord bot {} is disconnected, because another server holds it", botId);
            }

            closeHeldBot(botId);

            return;
        }

        Duration claimDeadline = discordBotManagerTimings.claimDeadline();

        long deadlineNanoTime = startNanoTime + claimDeadline.toNanos();
        HeldBot heldBot = heldBots.get(botId);

        if (heldBot == null) {
            startBot(discordBot, deadlineNanoTime);
        } else {
            heldBot.deadlineNanoTime = deadlineNanoTime;

            heldBot.discordBotConnection.update(discordBot);
        }
    }

    private void requestRead() {
        lock.lock();

        try {
            if (!running) {
                return;
            }

            if (reading) {
                readAgain = true;

                return;
            }

            reading = true;

            executor.execute(this::readBots);
        } catch (RuntimeException exception) {
            reading = false;

            logFailure("start reading the Discord bots", exception);
        } finally {
            lock.unlock();
        }
    }

    private void runPass() {
        Map<String, DiscordBot> currentBots = wantedBots;

        if (currentBots == null || !running) {
            return;
        }

        try {
            closeUnwantedBots(currentBots);
        } catch (RuntimeException | Error throwable) {
            logFailure("close Discord bots", throwable);
        }

        for (DiscordBot discordBot : currentBots.values()) {
            if (!running) {
                return;
            }

            try {
                renewBot(discordBot);
            } catch (RuntimeException | Error throwable) {
                logFailure("claim Discord bot " + discordBot.botId(), throwable);
            }
        }
    }

    private void schedule(
        ScheduledExecutorService scheduledExecutorService, Runnable runnable, Duration interval, boolean atOnce) {

        long intervalMillis = interval.toMillis();

        scheduledFutures.add(
            scheduledExecutorService.scheduleWithFixedDelay(
                runnable, atOnce ? 0 : intervalMillis, intervalMillis, TimeUnit.MILLISECONDS));
    }

    private void setBots(DiscordBots discordBots) {
        List<DiscordBot> allDiscordBots = new ArrayList<>(discordBots.bots());
        Set<String> unreadableTenantIds = discordBots.unreadableTenantIds();

        for (DiscordBot lastDiscordBot : lastDiscordBots) {
            if (unreadableTenantIds.contains(lastDiscordBot.tenantId()) &&
                !isListed(discordBots.bots(), lastDiscordBot)) {

                allDiscordBots.add(lastDiscordBot);
            }
        }

        List<DiscordBot> currentRefusedDiscordBots = findRefusedDiscordBots(allDiscordBots);
        List<DiscordBot> heldDiscordBots = new ArrayList<>();

        for (HeldBot heldBot : heldBots.values()) {
            heldDiscordBots.add(heldBot.getDiscordBot());
        }

        Comparator<DiscordBot> refusedLastComparator = Comparator.comparing(
            discordBot -> hasTarget(currentRefusedDiscordBots, discordBot));
        Comparator<DiscordBot> heldFirstComparator = Comparator.comparing(
            discordBot -> !hasTarget(heldDiscordBots, discordBot));

        allDiscordBots.sort(
            refusedLastComparator.thenComparing(heldFirstComparator)
                .thenComparing(DISCORD_BOT_COMPARATOR));

        refusedDiscordBots = currentRefusedDiscordBots;

        Map<String, DiscordBot> currentBots = new LinkedHashMap<>();
        Set<DiscordBot> currentLeftOutDiscordBots = new HashSet<>();

        for (DiscordBot discordBot : allDiscordBots) {
            DiscordBot firstDiscordBot = currentBots.putIfAbsent(discordBot.botId(), discordBot);

            if (firstDiscordBot != null && !isSameTarget(firstDiscordBot, discordBot)) {
                currentLeftOutDiscordBots.add(discordBot);

                if (!leftOutDiscordBots.contains(discordBot)) {
                    log.warn(
                        "Discord bot {} is used by more than one published workflow; the one of tenant {} is left out",
                        discordBot.botId(), discordBot.tenantId());
                }
            }
        }

        leftOutDiscordBots = currentLeftOutDiscordBots;

        lock.lock();

        try {
            if (running) {
                lastDiscordBots = List.copyOf(allDiscordBots);
                wantedBots = currentBots;
            }
        } finally {
            lock.unlock();
        }
    }

    private void startBot(DiscordBot discordBot, long deadlineNanoTime) {
        lock.lock();

        try {
            if (!running || System.nanoTime() - deadlineNanoTime >= 0) {
                return;
            }

            DiscordBotConnection discordBotConnection = discordBotConnectionFactory.create(discordBot);

            heldBots.put(discordBot.botId(), new HeldBot(discordBotConnection, deadlineNanoTime));

            discordBotConnection.start();
        } finally {
            lock.unlock();
        }
    }

    private static final class HeldBot {

        private volatile long deadlineNanoTime;
        private final DiscordBotConnection discordBotConnection;

        private HeldBot(DiscordBotConnection discordBotConnection, long deadlineNanoTime) {
            this.deadlineNanoTime = deadlineNanoTime;
            this.discordBotConnection = discordBotConnection;
        }

        private DiscordBot getDiscordBot() {
            return discordBotConnection.getDiscordBot();
        }
    }
}
