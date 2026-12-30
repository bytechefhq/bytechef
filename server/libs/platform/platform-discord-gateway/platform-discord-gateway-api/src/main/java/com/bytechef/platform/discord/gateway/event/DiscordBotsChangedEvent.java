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

package com.bytechef.platform.discord.gateway.event;

import com.bytechef.message.event.MessageEvent;
import com.bytechef.platform.discord.gateway.message.route.DiscordBotMessageRoute;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * @author Ivica Cardic
 */
public class DiscordBotsChangedEvent implements MessageEvent<DiscordBotMessageRoute> {

    private Instant createDate = Instant.now();
    private Map<String, Object> metadata = new HashMap<>();
    private DiscordBotMessageRoute route = DiscordBotMessageRoute.DISCORD_BOTS_CHANGED;

    @Override
    public Instant getCreateDate() {
        return createDate;
    }

    @Override
    public Object getMetadata(String name) {
        return metadata.get(name);
    }

    @Override
    public DiscordBotMessageRoute getRoute() {
        return route;
    }

    @Override
    public void putMetadata(String name, Object value) {
        metadata.put(name, value);
    }

    @Override
    public String toString() {
        return "DiscordBotsChangedEvent{" +
            "createDate=" + createDate +
            ", route=" + route +
            "} ";
    }
}
