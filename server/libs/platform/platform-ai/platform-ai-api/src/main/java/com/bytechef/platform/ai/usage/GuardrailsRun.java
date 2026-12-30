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

package com.bytechef.platform.ai.usage;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public final class GuardrailsRun {

    private final AtomicReference<@Nullable RuntimeException> failureReference = new AtomicReference<>();
    private volatile @Nullable List<?> guardrails;
    private final boolean installationScoped;
    private final ReentrantLock lock = new ReentrantLock();
    private final @Nullable GuardrailsRun parent;
    private final @Nullable Long workspaceId;

    public GuardrailsRun() {
        this(false, null, null);
    }

    private GuardrailsRun(boolean installationScoped, @Nullable GuardrailsRun parent, @Nullable Long workspaceId) {
        this.installationScoped = installationScoped;
        this.parent = parent;
        this.workspaceId = workspaceId;
    }

    public static GuardrailsRun ofInstallation() {
        return new GuardrailsRun(true, null, null);
    }

    @SuppressFBWarnings("EI")
    public @Nullable List<?> fetchGuardrails() {
        return guardrails;
    }

    public GuardrailsRun forWorkspace(long workspaceId) {
        return new GuardrailsRun(false, this, workspaceId);
    }

    public @Nullable GuardrailsRun getParent() {
        return parent;
    }

    public @Nullable Long getWorkspaceId() {
        return workspaceId;
    }

    public boolean isInstallationScoped() {
        return installationScoped;
    }

    public void recordFailure(RuntimeException exception) {
        failureReference.compareAndSet(null, exception);

        if (parent != null) {
            parent.recordFailure(exception);
        }
    }

    public List<?> resolveGuardrails(Supplier<List<?>> supplier) {
        lock.lock();

        try {
            List<?> currentGuardrails = guardrails;

            if (currentGuardrails == null) {
                currentGuardrails = List.copyOf(supplier.get());

                guardrails = currentGuardrails;
            }

            return currentGuardrails;
        } finally {
            lock.unlock();
        }
    }

    public void throwIfFailed() {
        RuntimeException exception = failureReference.get();

        if (exception != null) {
            throw exception;
        }
    }

    @Override
    public boolean equals(@Nullable Object object) {
        return object instanceof GuardrailsRun;
    }

    @Override
    public int hashCode() {
        return GuardrailsRun.class.hashCode();
    }

    @Override
    public String toString() {
        return "GuardrailsRun";
    }
}
