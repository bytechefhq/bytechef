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

package com.bytechef.cli.command.component;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.bytechef.cli.client.platformcustomcomponent.ApiClient;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class PlatformCustomComponentClientFactoryTest {

    @Test
    void testTheClientHasAConnectTimeout() {
        CliConfig config = new CliConfig("http://127.0.0.1:1", "btc_x", Environment.PRODUCTION, null);

        ApiClient apiClient = PlatformCustomComponentClientFactory.apiClient(config);

        assertEquals(Duration.ofSeconds(10), apiClient.getConnectTimeout());
    }
}
