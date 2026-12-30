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

package com.bytechef.platform.discord.gateway.client;

/**
 * @author Ivica Cardic
 */
final class DiscordCloseCodes {

    static final int NORMAL = 1000;
    static final int RECONNECT = 4000;

    private static final int GOING_AWAY = 1001;
    private static final int AUTHENTICATION_FAILED = 4004;
    private static final int INVALID_SEQUENCE = 4007;
    private static final int SESSION_TIMED_OUT = 4009;
    private static final int INVALID_SHARD = 4010;
    private static final int SHARDING_REQUIRED = 4011;
    private static final int INVALID_API_VERSION = 4012;
    private static final int INVALID_INTENTS = 4013;
    private static final int DISALLOWED_INTENTS = 4014;

    private DiscordCloseCodes() {
    }

    static Action getAction(int closeCode) {
        return switch (closeCode) {
            case AUTHENTICATION_FAILED, INVALID_SHARD, SHARDING_REQUIRED, INVALID_API_VERSION, INVALID_INTENTS ->
                Action.STOP;
            case DISALLOWED_INTENTS -> Action.DROP_MESSAGE_CONTENT;
            case NORMAL, GOING_AWAY, INVALID_SEQUENCE, SESSION_TIMED_OUT -> Action.IDENTIFY;
            default -> Action.RESUME;
        };
    }

    enum Action {

        DROP_MESSAGE_CONTENT, IDENTIFY, RESUME, STOP
    }
}
