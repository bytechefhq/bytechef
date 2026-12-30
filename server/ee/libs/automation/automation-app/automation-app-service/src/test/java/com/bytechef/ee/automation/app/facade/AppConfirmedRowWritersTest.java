/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.ee.automation.app.service.AppAgentService;
import com.bytechef.ee.automation.app.service.AppApiCollectionService;
import com.bytechef.ee.automation.app.service.AppConnectionService;
import com.bytechef.ee.automation.app.service.AppDataTableService;
import com.bytechef.ee.automation.app.service.AppWorkflowService;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AppConfirmedRowWritersTest {

    private static final Set<String> ALLOWED_WRITERS = Set.of(
        "AppConfirmedNeedsFacadeImpl.java", "AppNeedFillings.java", "AppPreviews.java");

    private static final List<Class<?>> CONFIRMED_ROW_SERVICES = List.of(
        AppAgentService.class, AppApiCollectionService.class, AppConnectionService.class, AppDataTableService.class,
        AppWorkflowService.class);

    private static final Pattern WRITE_CALL_PATTERN = Pattern.compile(
        "app(Agent|ApiCollection|Connection|DataTable|Workflow)Service\\s*\\.\\s*(bind|confirm|unbind|withdraw)\\s*\\(");

    private static final Set<String> SKIPPED_DIRECTORY_NAMES = Set.of(
        ".git", ".gradle", "bin", "build", "generated", "node_modules", "testFixtures");

    private static final Path TEST_SOURCES_PATH = Path.of("src", "test");

    @Test
    void testOnlyTheNeedCodeWritesConfirmedRows() {
        Path rootPath = getRootPath();

        Set<String> writerFileNames = new TreeSet<>();

        for (String sourceRoot : List.of("server", "cli")) {
            for (Path path : getMainJavaFiles(rootPath.resolve(sourceRoot))) {
                if (callsAWriter(path)) {
                    writerFileNames.add(String.valueOf(path.getFileName()));
                }
            }
        }

        assertThat(writerFileNames).containsExactlyInAnyOrderElementsOf(ALLOWED_WRITERS);
    }

    @Test
    void testTheConfirmedRowServicesHaveNoDirectBind() {
        for (Class<?> serviceClass : CONFIRMED_ROW_SERVICES) {
            List<String> methodNames = Arrays.stream(serviceClass.getMethods())
                .map(Method::getName)
                .toList();

            assertThat(methodNames)
                .as(serviceClass.getSimpleName())
                .doesNotContain("bind", "unbind");
        }
    }

    @Test
    void testWithdrawAlwaysNamesTheRowItRemoves() {
        for (Class<?> serviceClass : CONFIRMED_ROW_SERVICES) {
            Method withdrawMethod = Arrays.stream(serviceClass.getMethods())
                .filter(method -> method.getName()
                    .equals("withdraw"))
                .findFirst()
                .orElseThrow();

            Parameter[] parameters = withdrawMethod.getParameters();
            Parameter needHashParameter = parameters[parameters.length - 1];

            assertThat(needHashParameter.isAnnotationPresent(Nullable.class))
                .as(serviceClass.getSimpleName())
                .isFalse();
            assertThat(needHashParameter.getAnnotatedType()
                .isAnnotationPresent(Nullable.class))
                    .as(serviceClass.getSimpleName())
                    .isFalse();
        }
    }

    private static boolean callsAWriter(Path path) {
        try {
            String source = Files.readString(path);

            return WRITE_CALL_PATTERN.matcher(source)
                .find();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static Path getRootPath() {
        Path path = Path.of("")
            .toAbsolutePath();

        while (path != null && !Files.exists(path.resolve("settings.gradle.kts"))) {
            path = path.getParent();
        }

        assertThat(path).isNotNull();

        return path;
    }

    private static List<Path> getMainJavaFiles(Path sourceRootPath) {
        List<Path> paths = new ArrayList<>();

        try {
            Files.walkFileTree(sourceRootPath, new SimpleFileVisitor<>() {

                @Override
                public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attributes) {
                    return isSkippedDirectory(path) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) {
                    String fileName = String.valueOf(path.getFileName());

                    if (fileName.endsWith(".java")) {
                        paths.add(path);
                    }

                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }

        return paths;
    }

    private static boolean isSkippedDirectory(Path path) {
        return SKIPPED_DIRECTORY_NAMES.contains(String.valueOf(path.getFileName())) ||
            path.endsWith(TEST_SOURCES_PATH);
    }
}
