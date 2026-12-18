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
class TestClassNamingTest {

    private static final String EXTRA_TEST_CLASSES_RESOURCE = "/extra_test_classes.txt";
    private static final Pattern CONTEXT_TEST_PATTERN = Pattern.compile(
        "^@(ComponentIntTest|GraphQlTest|SpringBootTest|Testcontainers|WebMvcTest)\\b", Pattern.MULTILINE);
    private static final Pattern IMPLEMENTATION_TEST_PATTERN = Pattern.compile(".*Impl([A-Z]\\w*)?Test");
    private static final Pattern SUBJECT_PATTERN = Pattern.compile("(Repository|Service|Facade)");
    private static final Pattern TEST_SUFFIX_PATTERN = Pattern.compile("(IntTest|Test)$");

    @Test
    void testContextTestsAreNamedIntTest() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (Path testSourcePath : getSourcePaths("/src/test/java/")) {
            String path = testSourcePath.toString();

            if (!path.endsWith("Test.java") || path.endsWith("IntTest.java")) {
                continue;
            }

            Matcher matcher = CONTEXT_TEST_PATTERN.matcher(Files.readString(testSourcePath));

            if (matcher.find()) {
                violations.add(path);
            }
        }

        assertThat(violations)
            .as(
                "A test that starts a Spring Boot context, a web or GraphQL slice or a container is named *IntTest: "
                    + "the test task skips that suffix and the testIntegration task runs it.")
            .isEmpty();
    }

    @Test
    void testEveryRecordedExtraTestClassStillExists() throws IOException {
        Set<String> staleNames = new TreeSet<>(readRecordedExtraTestClassNames());

        staleNames.removeAll(findExtraTestClassNames());

        assertThat(staleNames)
            .as("These entries of %s no longer name a second test class. Remove them.", EXTRA_TEST_CLASSES_RESOURCE)
            .isEmpty();
    }

    @Test
    void testRepositoriesServicesAndFacadesHaveOneTestClassOfEachKind() throws IOException {
        Set<String> violations = findExtraTestClassNames();

        violations.removeAll(readRecordedExtraTestClassNames());

        assertThat(violations)
            .as(
                "A repository, service or facade has one unit test class and one integration test class: " +
                    "XServiceTest and XServiceIntTest. Add the cases to that class instead of a new one.")
            .isEmpty();
    }

    @Test
    void testTestClassesAreNotNamedAfterAnImplementation() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (String testClassName : getClassNames("/src/test/java/")) {
            Matcher matcher = IMPLEMENTATION_TEST_PATTERN.matcher(testClassName);

            if (matcher.matches()) {
                violations.add(testClassName);
            }
        }

        assertThat(violations)
            .as("A test class is named after the interface it tests: XServiceTest, not XServiceImplTest.")
            .isEmpty();
    }

    private static Set<String> findExtraTestClassNames() throws IOException {
        Set<String> mainClassNames = getClassNames("/src/main/java/");
        Set<String> extraTestClassNames = new TreeSet<>();

        for (String testClassName : getClassNames("/src/test/java/")) {
            Matcher suffixMatcher = TEST_SUFFIX_PATTERN.matcher(testClassName);

            if (!suffixMatcher.find()) {
                continue;
            }

            String testedName = testClassName.substring(0, suffixMatcher.start());

            String subjectName = getSubjectName(testedName, mainClassNames);

            if (subjectName != null && !subjectName.equals(testedName)) {
                extraTestClassNames.add(testClassName);
            }
        }

        return extraTestClassNames;
    }

    private static Set<String> getClassNames(String sourceRoot) throws IOException {
        return getSourcePaths(sourceRoot)
            .stream()
            .map(Path::toString)
            .map(path -> path.substring(path.lastIndexOf('/') + 1, path.length() - ".java".length()))
            .collect(Collectors.toCollection(TreeSet::new));
    }

    private static List<Path> getSourcePaths(String sourceRoot) throws IOException {
        Path serverPath = ServerModule.getRootPath()
            .resolve("server");

        try (Stream<Path> paths = Files.walk(serverPath)) {
            return paths
                .filter(path -> isSource(serverPath.relativize(path), sourceRoot))
                .toList();
        }
    }

    private static String getSubjectName(String testedName, Set<String> mainClassNames) {
        Matcher matcher = SUBJECT_PATTERN.matcher(testedName);
        String subjectName = null;

        while (matcher.find()) {
            String candidateName = testedName.substring(0, matcher.end());

            if (mainClassNames.contains(candidateName)) {
                subjectName = candidateName;
            }
        }

        return subjectName;
    }

    private static boolean isSource(Path relativePath, String sourceRoot) {
        String path = relativePath.toString();

        return path.endsWith(".java") && path.contains(sourceRoot) && !path.contains("/build/");
    }

    private static Set<String> readRecordedExtraTestClassNames() throws IOException {
        try (InputStream inputStream = TestClassNamingTest.class.getResourceAsStream(EXTRA_TEST_CLASSES_RESOURCE)) {
            String content = new String(Objects.requireNonNull(inputStream)
                .readAllBytes(), StandardCharsets.UTF_8);

            return content.lines()
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));
        }
    }
}
