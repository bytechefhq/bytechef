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

package com.bytechef.cli.command.component.init;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.CliApplication;
import com.bytechef.component.ComponentHandler;
import com.bytechef.component.definition.ComponentDefinition;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledInNativeImage;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ComponentInitSkeletonTest {

    private static final String SOURCE_DIRECTORY = "src/main";

    @TempDir
    Path tempDir;

    @Test
    void testJavaScriptWritesTheStarterWithTheNameAndVersion() throws IOException {
        Result result = init("--name", "my-component", "--js", "--version", "2");

        Path file = tempDir.resolve("my-component.js");

        assertEquals(0, result.exitCode(), result.err());
        assertEquals(file.toString(), result.out());

        String content = Files.readString(file);

        assertTrue(
            content.startsWith("({\n    name: \"myComponent\",\n    title: \"my-component\",\n    version: 2,"),
            content);
        assertTrue(content.contains("name: \"myAction\""), content);
        assertFalse(content.contains("__"), content);
    }

    @Test
    void testPythonEndsWithTheNamespace() throws IOException {
        Result result = init("--name", "my-component", "--python");

        assertEquals(0, result.exitCode(), result.err());

        String content = Files.readString(tempDir.resolve("my-component.py"));
        String lastStatement = null;

        for (String line : content.split("\n")) {
            if (!line.isBlank() && !Character.isWhitespace(line.charAt(0)) && "#)]}".indexOf(line.charAt(0)) < 0) {
                lastStatement = line;
            }
        }

        assertEquals("types.SimpleNamespace(", lastStatement);
        assertTrue(content.contains("name=\"myComponent\",\n    title=\"my-component\",\n    version=1,"), content);
        assertTrue(content.contains("def perform_my_action(input, connection, context):\n    return input"), content);
    }

    @DisabledInNativeImage
    @Test
    void testJavaWritesAProjectThatCompilesAndRegistersTheHandler() throws Exception {
        Result result = init("--name", "my-component", "--java", "--version", "3");

        assertEquals(0, result.exitCode(), result.err());

        Path projectDirectory = tempDir.resolve("my-component");
        Path packageDirectory = projectDirectory.resolve("src/main/java/com/example/mycomponent");

        assertTrue(Files.exists(packageDirectory.resolve("MyComponentComponentHandler.java")));
        assertTrue(Files.exists(packageDirectory.resolve("action/MyComponentMyAction.java")));
        assertTrue(Files.exists(projectDirectory.resolve("src/main/resources/assets/my-component.svg")));
        assertTrue(
            Files.exists(
                projectDirectory
                    .resolve("src/test/java/com/example/mycomponent/MyComponentComponentHandlerTest.java")));
        assertTrue(Files.exists(projectDirectory.resolve("libs/component-api.jar")));
        assertTrue(Files.exists(projectDirectory.resolve("libs/definition-api.jar")));
        assertTrue(Files.isExecutable(projectDirectory.resolve("gradlew")));
        Path buildFile = projectDirectory.resolve("build.gradle.kts");
        String out = result.out();

        assertTrue(out.contains(buildFile.toString()), out);

        try (URLClassLoader classLoader = compile(projectDirectory)) {
            ServiceLoader<ComponentHandler> serviceLoader = ServiceLoader.load(ComponentHandler.class, classLoader);

            Optional<ComponentHandler> componentHandlerOptional = serviceLoader.findFirst();

            ComponentHandler componentHandler = componentHandlerOptional.orElseThrow();

            ComponentDefinition componentDefinition = componentHandler.getDefinition();

            assertEquals("myComponent", componentDefinition.getName());
            assertEquals(3, componentDefinition.getVersion());
        }
    }

    @Test
    void testJavaRejectsAByteChefPackage() {
        Result result = init("--name", "my-component", "--java", "--base-package-name", "com.bytechef.component");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "com.bytechef");
        assertFalse(Files.exists(tempDir.resolve("my-component")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1x", "com..example", "com.example.class"
    })
    void testJavaInternalComponentRejectsAnInvalidPackage(String basePackageName) {
        Result result = init(
            "--name", "my-component", "--java", "--internal-component", "true", "--base-package-name",
            basePackageName);

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "The package '" + basePackageName + "' is not a valid Java package name.");
        assertFalse(Files.exists(tempDir.resolve("my-component")));
    }

    @Test
    void testWithoutALanguageOrSpecificationFails() {
        Result result = init("--name", "my-component");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "Pass exactly one of --java, --js or --python.");
    }

    @Test
    void testTwoLanguagesFail() {
        Result result = init("--name", "my-component", "--js", "--python");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "Pass exactly one of --java, --js or --python.");
    }

    @Test
    void testJavaScriptWithAnOpenApiSpecificationFails() {
        Result result = init("--name", "my-component", "--js", "--open-api-path", "/tmp/openapi.yaml");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "--open-api-path generates a Java component");
    }

    @Test
    void testAnExistingTargetIsLeftAlone() throws IOException {
        Path file = Files.writeString(tempDir.resolve("my-component.js"), "mine");

        Result result = init("--name", "my-component", "--js");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "already exists");
        assertEquals("mine", Files.readString(file));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "my_component", "1component"
    })
    void testANameThatIsNoComponentNameFails(String name) {
        Result result = init("--name", name, "--js");

        assertEquals(1, result.exitCode());
        assertErrorContains(result, "must become a letter followed by letters and digits");
    }

    private Result init(String... options) {
        Path outputPath = tempDir.toAbsolutePath();

        List<String> arguments = new ArrayList<>(List.of("component", "init", "--output-path", outputPath.toString()));

        arguments.addAll(List.of(options));

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ByteArrayOutputStream errorStream = new ByteArrayOutputStream();
        PrintStream originalOutputStream = System.out;
        PrintStream originalErrorStream = System.err;

        System.setOut(new PrintStream(outputStream, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(errorStream, true, StandardCharsets.UTF_8));

        int exitCode;

        try {
            exitCode = CliApplication.execute(arguments.toArray(String[]::new));
        } finally {
            System.setOut(originalOutputStream);
            System.setErr(originalErrorStream);
        }

        String out = outputStream.toString(StandardCharsets.UTF_8);
        String err = errorStream.toString(StandardCharsets.UTF_8);

        return new Result(exitCode, out.strip(), err);
    }

    private static void assertErrorContains(Result result, String expected) {
        String err = result.err();

        assertTrue(err.contains(expected), err);
    }

    private static URLClassLoader compile(Path projectDirectory) throws IOException {
        Path classesDirectory = projectDirectory.resolve("build/classes");
        String testClassPath = System.getProperty("java.class.path");

        List<String> testClassPathEntries = List.of(testClassPath.split(File.pathSeparator));
        List<String> compileClassPathEntries = new ArrayList<>();

        try (Stream<Path> libraryPaths = Files.list(projectDirectory.resolve("libs"))) {
            libraryPaths.map(Path::toString)
                .filter(libraryPath -> libraryPath.endsWith(".jar"))
                .forEach(compileClassPathEntries::add);
        }

        compileClassPathEntries.addAll(jarsNamed(testClassPathEntries, "auto-service-annotations-"));

        List<String> processorPathEntries = jarsNamed(
            testClassPathEntries, "auto-service-", "auto-common-", "guava-", "failureaccess-");

        List<String> arguments = new ArrayList<>(
            List.of(
                "-proc:full", "-d", classesDirectory.toString(), "-classpath",
                String.join(File.pathSeparator, compileClassPathEntries), "-processorpath",
                String.join(File.pathSeparator, processorPathEntries)));

        try (Stream<Path> paths = Files.walk(projectDirectory.resolve(SOURCE_DIRECTORY))) {
            paths.map(Path::toString)
                .filter(path -> path.endsWith(".java"))
                .forEach(arguments::add);
        }

        JavaCompiler javaCompiler = ToolProvider.getSystemJavaCompiler();

        assertEquals(0, javaCompiler.run(null, null, null, arguments.toArray(String[]::new)));

        Path assetsDirectory = Files.createDirectories(classesDirectory.resolve("assets"));

        Files.copy(
            projectDirectory.resolve("src/main/resources/assets/my-component.svg"),
            assetsDirectory.resolve("my-component.svg"));

        URI classesDirectoryUri = classesDirectory.toUri();

        return new URLClassLoader(
            new URL[] {
                classesDirectoryUri.toURL()
            }, ComponentInitSkeletonTest.class.getClassLoader());
    }

    private static List<String> jarsNamed(List<String> classPathEntries, String... fileNamePrefixes) {
        List<String> jars = new ArrayList<>();

        for (String classPathEntry : classPathEntries) {
            Path classPathEntryPath = Path.of(classPathEntry);
            Path fileNamePath = classPathEntryPath.getFileName();

            if (fileNamePath == null) {
                continue;
            }

            String fileName = fileNamePath.toString();

            for (String fileNamePrefix : fileNamePrefixes) {
                if (fileName.startsWith(fileNamePrefix) && fileName.endsWith(".jar")) {
                    jars.add(classPathEntry);

                    break;
                }
            }
        }

        assertFalse(jars.isEmpty(), "No jar named " + List.of(fileNamePrefixes) + " on the test class path");

        return jars;
    }

    private record Result(int exitCode, String out, String err) {
    }
}
