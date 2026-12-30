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

package com.bytechef.platform.discord.gateway.exception;

import java.time.Duration;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public class DiscordRestException extends RuntimeException {

    private static final int TOO_MANY_REQUESTS = 429;

    private final int code;
    private final @Nullable Duration retryAfter;
    private final int status;

    public DiscordRestException(int status, int code, @Nullable Duration retryAfter) {
        super("Discord answered with status " + status + " and code " + code);

        this.code = code;
        this.retryAfter = retryAfter;
        this.status = status;
    }

    public DiscordRestException(Throwable cause) {
        super("Discord cannot be reached", cause);

        this.code = 0;
        this.retryAfter = null;
        this.status = 0;
    }

    public static String describe(Throwable throwable) {
        Throwable cause = throwable;

        while (cause.getCause() != null) {
            cause = cause.getCause();
        }

        if (cause instanceof DiscordRestException discordRestException && discordRestException.status > 0) {
            return "status " + discordRestException.status + ", code " + discordRestException.code;
        }

        Class<? extends Throwable> causeClass = cause.getClass();

        return causeClass.getSimpleName();
    }

    public int getCode() {
        return code;
    }

    public @Nullable Duration getRetryAfter() {
        return retryAfter;
    }

    public int getStatus() {
        return status;
    }

    public boolean isRefused() {
        return status >= 400 && status < 500 && status != TOO_MANY_REQUESTS;
    }
}
