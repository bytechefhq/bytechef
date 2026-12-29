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

import com.bytechef.exception.AbstractErrorType;
import com.bytechef.platform.discord.gateway.domain.DiscordBot;

/**
 * @author Ivica Cardic
 */
public class DiscordBotErrorType extends AbstractErrorType {

    public static final DiscordBotErrorType TRIGGER_WORKS_ONLY_IN_AUTOMATION = new DiscordBotErrorType(100);
    public static final DiscordBotErrorType TRIGGER_WORKS_ONLY_WHEN_PUBLISHED = new DiscordBotErrorType(101);

    private DiscordBotErrorType(int errorKey) {
        super(DiscordBot.class, errorKey);
    }
}
