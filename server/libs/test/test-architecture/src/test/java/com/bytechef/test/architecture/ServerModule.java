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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
record ServerModule(String projectPath, Set<String> dependencies) {

    private static final Pattern DEPENDENCY_PATTERN = Pattern.compile(
        "^\\s*(?:api|implementation|compileOnly|runtimeOnly)\\(project\\(\"(:server:[^\"]+)\"\\)", Pattern.MULTILINE);
    private static final Pattern INCLUDE_PATTERN =
        Pattern.compile("^\\s*include\\(\"(server:[^\"]+)\"\\)", Pattern.MULTILINE);

    static List<ServerModule> readAll() throws IOException {
        Path rootPath = getRootPath();
        List<ServerModule> serverModules = new ArrayList<>();

        Matcher includeMatcher = INCLUDE_PATTERN.matcher(Files.readString(rootPath.resolve("settings.gradle.kts")));

        while (includeMatcher.find()) {
            String projectPath = includeMatcher.group(1);

            Path buildFilePath = rootPath.resolve(projectPath.replace(':', '/'))
                .resolve("build.gradle.kts");

            if (Files.exists(buildFilePath)) {
                serverModules.add(
                    new ServerModule(":" + projectPath, readDependencies(Files.readString(buildFilePath))));
            }
        }

        return serverModules;
    }

    static String getName(String projectPath) {
        return projectPath.substring(projectPath.lastIndexOf(':') + 1);
    }

    Set<String> getDependencyNames(String suffix) {
        Set<String> dependencyNames = new TreeSet<>();

        for (String dependency : dependencies) {
            String dependencyName = getName(dependency);

            if (dependencyName.endsWith(suffix)) {
                dependencyNames.add(dependencyName);
            }
        }

        return dependencyNames;
    }

    boolean isApp() {
        return projectPath.startsWith(":server:apps:") || projectPath.startsWith(":server:ee:apps:");
    }

    boolean isTestSupport() {
        String name = name();

        return name.endsWith("test-support") || name.endsWith("test-int-support");
    }

    String name() {
        return getName(projectPath);
    }

    private static Path getRootPath() {
        Path path = Path.of("")
            .toAbsolutePath();

        while (path != null && !Files.exists(path.resolve("settings.gradle.kts"))) {
            path = path.getParent();
        }

        if (path == null) {
            throw new IllegalStateException("settings.gradle.kts not found");
        }

        return path;
    }

    private static Set<String> readDependencies(String buildFile) {
        Set<String> dependencies = new TreeSet<>();

        Matcher dependencyMatcher = DEPENDENCY_PATTERN.matcher(buildFile);

        while (dependencyMatcher.find()) {
            dependencies.add(dependencyMatcher.group(1));
        }

        return dependencies;
    }
}
