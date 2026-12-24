/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.workflow.worker.remote.grpc;

import com.bytechef.component.definition.ActionDefinition.SseEmitterHandler.SseEmitter;
import com.bytechef.ee.platform.workflow.worker.remote.grpc.proto.HandleTaskResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends the events of a streaming action to the app that asked for the task. When that app cancels the call, the
 * timeout listeners run and the thread of the action is interrupted, so the action stops working for a caller that is
 * gone.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
class TaskHandlerSseEmitter implements SseEmitter {

    private static final Logger log = LoggerFactory.getLogger(TaskHandlerSseEmitter.class);

    private boolean cancelled;
    private boolean ended;
    private final CountDownLatch endLatch = new CountDownLatch(1);
    private final Function<Object, HandleTaskResponse> eventMapper;
    private boolean finished;
    private final Object lock = new Object();
    private @Nullable Object output;
    private final Consumer<HandleTaskResponse> responseConsumer;
    private @Nullable Throwable throwable;
    private final List<Runnable> timeoutListeners = new ArrayList<>();
    private @Nullable Thread workerThread;

    TaskHandlerSseEmitter(
        Function<Object, HandleTaskResponse> eventMapper, Consumer<HandleTaskResponse> responseConsumer) {

        this.eventMapper = eventMapper;
        this.responseConsumer = responseConsumer;
    }

    @Override
    public void addTimeoutListener(Runnable timeoutListener) {
        synchronized (lock) {
            if (!cancelled) {
                timeoutListeners.add(timeoutListener);

                return;
            }
        }

        run(timeoutListener);
    }

    @Override
    public void complete() {
        end(null);
    }

    @Override
    public void error(Throwable throwable) {
        end(throwable);
    }

    @Override
    public void send(Object data) {
        HandleTaskResponse handleTaskResponse = eventMapper.apply(data);

        synchronized (lock) {
            if (cancelled) {
                throw new IllegalStateException("The caller cancelled the task");
            }

            if (!ended) {
                responseConsumer.accept(handleTaskResponse);
            }
        }
    }

    @Override
    public void setOutput(Object output) {
        synchronized (lock) {
            this.output = output;
        }
    }

    void awaitEnd() throws InterruptedException {
        endLatch.await();
    }

    void cancel() {
        List<Runnable> currentTimeoutListeners;

        synchronized (lock) {
            if (cancelled) {
                return;
            }

            cancelled = true;

            if (workerThread != null) {
                workerThread.interrupt();
            }

            currentTimeoutListeners = List.copyOf(timeoutListeners);
        }

        currentTimeoutListeners.forEach(TaskHandlerSseEmitter::run);

        endLatch.countDown();
    }

    /**
     * Makes the current thread the one a cancel interrupts, or returns {@code false} when the call is cancelled
     * already.
     */
    boolean bindWorkerThread() {
        synchronized (lock) {
            if (cancelled) {
                return false;
            }

            workerThread = Thread.currentThread();

            return true;
        }
    }

    /**
     * Ends the call, unless its caller cancelled it. No other response is sent after that.
     */
    void finish(Runnable responseRunnable) {
        synchronized (lock) {
            if (cancelled || finished) {
                return;
            }

            finished = true;

            responseRunnable.run();
        }
    }

    /**
     * Sends a response that is not an event of the action, unless the call has ended or its caller cancelled it.
     */
    void respond(HandleTaskResponse handleTaskResponse) {
        synchronized (lock) {
            if (!cancelled && !finished) {
                responseConsumer.accept(handleTaskResponse);
            }
        }
    }

    void unbindWorkerThread() {
        synchronized (lock) {
            workerThread = null;
        }
    }

    @Nullable
    Object getOutput() {
        synchronized (lock) {
            return output;
        }
    }

    @Nullable
    Throwable getThrowable() {
        synchronized (lock) {
            return throwable;
        }
    }

    boolean isCancelled() {
        synchronized (lock) {
            return cancelled;
        }
    }

    private void end(@Nullable Throwable throwable) {
        synchronized (lock) {
            if (!ended) {
                ended = true;
                this.throwable = throwable;
            }
        }

        endLatch.countDown();
    }

    private static void run(Runnable timeoutListener) {
        try {
            timeoutListener.run();
        } catch (RuntimeException runtimeException) {
            log.warn("Failed to stop a streaming task that its caller cancelled", runtimeException);
        }
    }
}
