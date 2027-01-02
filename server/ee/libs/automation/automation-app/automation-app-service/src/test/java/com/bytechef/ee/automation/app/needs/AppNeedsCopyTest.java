/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.needs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppNeedsCopyTest {

    private static final Pattern CONSTRUCTOR_CALL_PATTERN = Pattern.compile(
        "new (AppNeeds|ConfirmedNeeds|AppNeedChoices)\\(");
    private static final int COUNT_WITHOUT_AGENTS = 4;
    private static final Set<String> FILES_WITHOUT_AGENTS = Set.of("AppContentFiles.java");
    private static final List<String> MODULE_NAMES = List.of("automation-app-service");

    @Test
    void testNoCopyForgetsAgents() throws IOException {
        Set<String> callsWithoutAgents = new TreeSet<>();
        int callCount = 0;

        for (String moduleName : MODULE_NAMES) {
            for (Path path : getMainJavaFiles(moduleName)) {
                String source = Files.readString(path);

                Matcher matcher = CONSTRUCTOR_CALL_PATTERN.matcher(source);

                while (matcher.find()) {
                    callCount++;

                    if (countArguments(source, matcher.end()) == COUNT_WITHOUT_AGENTS) {
                        callsWithoutAgents.add(path.getFileName() + ": " + matcher.group(1));
                    }
                }
            }
        }

        assertThat(callCount).isPositive();
        assertThat(callsWithoutAgents).allMatch(
            call -> FILES_WITHOUT_AGENTS.stream()
                .anyMatch(call::startsWith));
    }

    @Test
    void testArgumentsAreCountedAtTheDepthOfTheCall() {
        assertThat(countArguments("Map.of(1, 2), get(a, b), c, d);", 0)).isEqualTo(4);
        assertThat(countArguments("a, b, c, d, Map.of());", 0)).isEqualTo(5);
    }

    private static int countArguments(String source, int start) {
        int argumentCount = 1;
        int depth = 1;

        for (int index = start; depth > 0; index++) {
            char character = source.charAt(index);

            if (character == '(') {
                depth++;
            } else if (character == ')') {
                depth--;
            } else if (character == ',' && depth == 1) {
                argumentCount++;
            }
        }

        return argumentCount;
    }

    private static List<Path> getMainJavaFiles(String moduleName) {
        Path path = Path.of("")
            .toAbsolutePath();

        while (path != null && !Files.exists(path.resolve("settings.gradle.kts"))) {
            path = path.getParent();
        }

        assertThat(path).isNotNull();

        Path sourcesPath = path.resolve(
            Path.of("server", "ee", "libs", "automation", "automation-app", moduleName, "src", "main", "java"));

        try (Stream<Path> paths = Files.walk(sourcesPath)) {
            return paths.filter(file -> String.valueOf(file)
                .endsWith(".java"))
                .toList();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }
}
