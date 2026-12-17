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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ModulePlacementTest {

    private static final String EXCEPTIONS_RESOURCE = "/module_placement_exceptions.txt";
    private static final Pattern IMPLEMENTATION_PATTERN = Pattern.compile(
        "/([\\w-]+)/src/main/java/.*/(\\w+(?:Service|Facade)Impl)\\.java$");
    private static final Pattern INTERFACE_DECLARATION_PATTERN = Pattern.compile(
        "^public (sealed )?interface \\w+(Service|Facade)\\b", Pattern.MULTILINE);
    private static final Pattern INTERFACE_PATTERN = Pattern.compile(
        "/([\\w-]+)/src/main/java/.*/(\\w+(?:Service|Facade))\\.java$");

    @Test
    void testEveryRecordedExceptionIsStillNeeded() throws IOException {
        Set<String> staleNames = new TreeSet<>(readExceptionNames());

        staleNames.removeAll(findMisplacedClassNames());

        assertThat(staleNames)
            .as("These entries of %s are in the right module now. Remove them.", EXCEPTIONS_RESOURCE)
            .isEmpty();
    }

    @Test
    void testInterfacesAreInApiModulesAndImplementationsInServiceModules() throws IOException {
        Set<String> violations = findMisplacedClassNames();

        violations.removeAll(readExceptionNames());

        assertThat(violations)
            .as(
                "A *Service or *Facade interface lives in an -api module and its *ServiceImpl or *FacadeImpl in a " +
                    "-service module.")
            .isEmpty();
    }

    private static Set<String> findMisplacedClassNames() throws IOException {
        Set<String> misplacedClassNames = new TreeSet<>();

        for (Path sourcePath : getMainSourcePaths()) {
            String path = sourcePath.toString();

            Matcher implementationMatcher = IMPLEMENTATION_PATTERN.matcher(path);

            if (implementationMatcher.find()) {
                String moduleName = implementationMatcher.group(1);

                if (!moduleName.endsWith("-service")) {
                    misplacedClassNames.add(implementationMatcher.group(2));
                }

                continue;
            }

            Matcher interfaceMatcher = INTERFACE_PATTERN.matcher(path);

            if (interfaceMatcher.find()) {
                String moduleName = interfaceMatcher.group(1);

                if (!moduleName.endsWith("-api") && isInterface(sourcePath)) {
                    misplacedClassNames.add(interfaceMatcher.group(2));
                }
            }
        }

        return misplacedClassNames;
    }

    private static List<Path> getMainSourcePaths() throws IOException {
        Path rootPath = ServerModule.getRootPath();

        List<Path> libraryPaths = List.of(rootPath.resolve("server/libs"), rootPath.resolve("server/ee/libs"));
        Set<Path> sourcePaths = new TreeSet<>();

        for (Path libraryPath : libraryPaths) {
            try (Stream<Path> paths = Files.walk(libraryPath)) {
                sourcePaths.addAll(
                    paths
                        .filter(path -> isMainSource(rootPath.relativize(path)))
                        .toList());
            }
        }

        return List.copyOf(sourcePaths);
    }

    private static boolean isInterface(Path sourcePath) throws IOException {
        Matcher matcher = INTERFACE_DECLARATION_PATTERN.matcher(Files.readString(sourcePath));

        return matcher.find();
    }

    private static boolean isMainSource(Path relativePath) {
        String path = relativePath.toString();

        return path.endsWith(".java") && path.contains("/src/main/java/") && !path.contains("/build/") &&
            !path.startsWith("server/libs/modules/");
    }

    private static Set<String> readExceptionNames() throws IOException {
        try (InputStream inputStream = ModulePlacementTest.class.getResourceAsStream(EXCEPTIONS_RESOURCE)) {
            String content = new String(Objects.requireNonNull(inputStream)
                .readAllBytes(), StandardCharsets.UTF_8);

            return content.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));
        }
    }
}
