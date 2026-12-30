/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.azure.batch;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Ends the download of an answer that no longer arrives. The timeout of a JDK request covers its headers only.
 *
 * @author Ivica Cardic
 * @version ee
 */
final class StallGuardInputStream extends FilterInputStream {

    private final Duration maxStall;

    private volatile boolean stalled;

    StallGuardInputStream(InputStream inputStream, Duration maxStall) {
        super(inputStream);

        this.maxStall = maxStall;
    }

    @Override
    public int read() throws IOException {
        return guarded(super::read);
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        return guarded(() -> super.read(buffer, offset, length));
    }

    private void abort() {
        stalled = true;

        try {
            // Wakes the thread that waits for data.
            in.close();
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private int guarded(Read read) throws IOException {
        CompletableFuture<Void> guard = new CompletableFuture<Void>()
            .orTimeout(maxStall.toMillis(), TimeUnit.MILLISECONDS);

        guard.whenComplete((result, throwable) -> {
            if (throwable != null) {
                abort();
            }
        });

        try {
            int count = read.execute();

            if (stalled) {
                throw stall();
            }

            return count;
        } catch (IOException exception) {
            throw stalled ? stall() : exception;
        } finally {
            guard.complete(null);
        }
    }

    private SocketTimeoutException stall() {
        return new SocketTimeoutException("The download stood still for " + maxStall);
    }

    @FunctionalInterface
    private interface Read {

        int execute() throws IOException;
    }
}
