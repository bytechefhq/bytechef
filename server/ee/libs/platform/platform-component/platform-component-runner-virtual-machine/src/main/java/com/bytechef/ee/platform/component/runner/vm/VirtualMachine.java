/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.runner.vm;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A machine a runner started, as its cloud reports it.
 *
 * @param prefix where the run's objects are staged, as recorded on the machine
 * @param reason what the cloud says about the state, for an error message
 * @author Ivica Cardic
 * @version ee
 */
public record VirtualMachine(
    String id, @Nullable String prefix, @Nullable Instant createdAt, State state, String reason) {

    public enum State {

        /** Requested, but not running yet. */
        STARTING,

        RUNNING,

        /** Stopped, failed or being deleted. */
        ENDED
    }
}
