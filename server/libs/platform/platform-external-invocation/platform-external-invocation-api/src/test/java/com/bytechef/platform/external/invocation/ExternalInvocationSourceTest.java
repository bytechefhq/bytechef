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

package com.bytechef.platform.external.invocation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ExternalInvocationSourceTest {

    @Test
    void testSourceOrdinals() {
        assertThat(Arrays.stream(ExternalInvocationSource.values())
            .map(Enum::name)
            .toList())
                .containsExactly(
                    "MCP_SERVER", "API_ACTION", "API_TOOL", "A2A_SERVER", "API_TRIGGER", "APP_ACTION", "APP_TOOL",
                    "APP_PROXY", "APP_WORKFLOW", "APP_API", "APP_DATA_TABLE", "APP_AGENT");
    }
}
