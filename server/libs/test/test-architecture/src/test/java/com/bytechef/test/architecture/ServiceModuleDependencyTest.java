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

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ServiceModuleDependencyTest {

    @Test
    void testOnlyAppsDependOnServiceModules() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (ServerModule serverModule : ServerModule.readAll()) {
            if (serverModule.isApp() || serverModule.isTestSupport()) {
                continue;
            }

            for (String serviceModuleName : serverModule.getDependencyNames("-service")) {
                violations.add(serverModule.projectPath() + " -> " + serviceModuleName);
            }
        }

        assertThat(violations)
            .as(
                "Only apps include -service modules. Depend on the -api module, and put wiring that needs an " +
                    "implementation in the -service module or behind a factory interface.")
            .isEmpty();
    }
}
