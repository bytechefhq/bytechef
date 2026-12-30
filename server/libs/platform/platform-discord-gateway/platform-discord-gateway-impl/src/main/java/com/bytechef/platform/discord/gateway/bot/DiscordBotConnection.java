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

package com.bytechef.platform.discord.gateway.bot;

import com.bytechef.platform.discord.gateway.client.DiscordGatewayConnection;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayListener;
import com.bytechef.platform.discord.gateway.client.DiscordGatewayStatus;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class DiscordBotConnection {

    private boolean closed;
    private volatile DiscordBot discordBot;
    private final DiscordGatewayConnection discordGatewayConnection;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition messageFinished = lock.newCondition();
    private int messagesInWork;
    private final Supplier<String> tokenSupplier;

    public DiscordBotConnection(
        DiscordBot discordBot, DiscordBotMessageListener discordBotMessageListener, Supplier<String> tokenSupplier,
        Function<DiscordGatewayListener, DiscordGatewayConnection> discordGatewayConnectionFunction) {

        this.discordBot = discordBot;
        this.discordGatewayConnection = discordGatewayConnectionFunction.apply(
            new BotGatewayListener(discordBotMessageListener));
        this.tokenSupplier = tokenSupplier;
    }

    public int awaitMessages(Duration timeout) {
        long remainingNanos = timeout.toNanos();

        lock.lock();

        try {
            while (messagesInWork > 0 && remainingNanos > 0) {
                remainingNanos = messageFinished.awaitNanos(remainingNanos);
            }
        } catch (InterruptedException exception) {
            Thread thread = Thread.currentThread();

            thread.interrupt();
        } finally {
            lock.unlock();
        }

        return getMessagesInWork();
    }

    public void close() {
        lock.lock();

        try {
            closed = true;
        } finally {
            lock.unlock();
        }

        discordGatewayConnection.close();
    }

    public void finishMessage() {
        lock.lock();

        try {
            messagesInWork--;

            messageFinished.signalAll();
        } finally {
            lock.unlock();
        }
    }

    public @Nullable String getBotUserId() {
        return discordGatewayConnection.getBotUserId();
    }

    public DiscordBot getDiscordBot() {
        return discordBot;
    }

    public int getMessagesInWork() {
        lock.lock();

        try {
            return messagesInWork;
        } finally {
            lock.unlock();
        }
    }

    public DiscordGatewayStatus getStatus() {
        return discordGatewayConnection.getStatus();
    }

    public String getToken() {
        return tokenSupplier.get();
    }

    public boolean isMessageContent() {
        return discordGatewayConnection.isMessageContent();
    }

    public void start() {
        discordGatewayConnection.start();
    }

    public boolean startMessage() {
        lock.lock();

        try {
            if (closed) {
                return false;
            }

            messagesInWork++;

            return true;
        } finally {
            lock.unlock();
        }
    }

    public void update(DiscordBot discordBot) {
        this.discordBot = discordBot;
    }

    private final class BotGatewayListener implements DiscordGatewayListener {

        private final DiscordBotMessageListener discordBotMessageListener;

        private BotGatewayListener(DiscordBotMessageListener discordBotMessageListener) {
            this.discordBotMessageListener = discordBotMessageListener;
        }

        @Override
        public void onInteraction(Map<String, ?> interaction) {
            discordBotMessageListener.onInteraction(DiscordBotConnection.this, interaction);
        }

        @Override
        public void onMessage(Map<String, ?> message) {
            discordBotMessageListener.onMessage(DiscordBotConnection.this, message);
        }
    }
}
