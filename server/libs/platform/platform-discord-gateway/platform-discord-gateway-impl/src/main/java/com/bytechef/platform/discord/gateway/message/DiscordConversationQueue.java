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

package com.bytechef.platform.discord.gateway.message;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author Ivica Cardic
 */
public final class DiscordConversationQueue {

    private static final Logger log = LoggerFactory.getLogger(DiscordConversationQueue.class);

    private final Executor executor;
    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, Queue<Runnable>> queues = new HashMap<>();

    @SuppressFBWarnings("EI")
    public DiscordConversationQueue(Executor executor) {
        this.executor = executor;
    }

    void add(String conversationKey, Runnable task) {
        lock.lock();

        try {
            Queue<Runnable> queue = queues.get(conversationKey);

            if (queue != null) {
                queue.add(task);

                return;
            }

            queues.put(conversationKey, new ArrayDeque<>());
        } finally {
            lock.unlock();
        }

        try {
            executor.execute(() -> run(conversationKey, task));
        } catch (RuntimeException exception) {
            lock.lock();

            try {
                queues.remove(conversationKey);
            } finally {
                lock.unlock();
            }

            throw exception;
        }
    }

    int size() {
        lock.lock();

        try {
            return queues.size();
        } finally {
            lock.unlock();
        }
    }

    private @Nullable Runnable next(String conversationKey) {
        lock.lock();

        try {
            Queue<Runnable> queue = queues.get(conversationKey);

            Runnable task = queue == null ? null : queue.poll();

            if (task == null) {
                queues.remove(conversationKey);
            }

            return task;
        } finally {
            lock.unlock();
        }
    }

    private void run(String conversationKey, Runnable firstTask) {
        Runnable task = firstTask;

        while (task != null) {
            try {
                task.run();
            } catch (RuntimeException | Error throwable) {
                Class<? extends Throwable> throwableClass = throwable.getClass();

                log.error("Unable to handle a Discord message: {}", throwableClass.getSimpleName());
            }

            task = next(conversationKey);
        }
    }
}
