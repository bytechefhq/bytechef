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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class LayerDependencyTest {

    private static final Pattern LAYER_PATTERN = Pattern.compile("^:server:(?:ee:)?libs:([^:]+):.+");

    @Test
    void testPlatformModulesDoNotDependOnAutomationModules() throws IOException {
        assertNoDependencies("platform", "automation");
    }

    @Test
    void testPlatformModulesDoNotDependOnEmbeddedModules() throws IOException {
        assertNoDependencies("platform", "embedded");
    }

    @Test
    void testAutomationModulesDoNotDependOnEmbeddedModules() throws IOException {
        assertNoDependencies("automation", "embedded");
    }

    private static void assertNoDependencies(String layer, String forbiddenLayer) throws IOException {
        Set<String> violations = new TreeSet<>();

        for (ServerModule serverModule : ServerModule.readAll()) {
            if (!isInLayer(serverModule.projectPath(), layer)) {
                continue;
            }

            for (String dependency : serverModule.dependencies()) {
                if (isInLayer(dependency, forbiddenLayer)) {
                    violations.add(serverModule.projectPath() + " -> " + dependency);
                }
            }
        }

        assertThat(violations)
            .as(
                "Modules in %s do not depend on modules in %s. Declare an interface in an -api module of %s and " +
                    "implement it in %s.",
                layer, forbiddenLayer, layer, forbiddenLayer)
            .isEmpty();
    }

    private static boolean isInLayer(String projectPath, String layer) {
        Matcher matcher = LAYER_PATTERN.matcher(projectPath);

        return matcher.matches() && layer.equals(matcher.group(1));
    }
}
