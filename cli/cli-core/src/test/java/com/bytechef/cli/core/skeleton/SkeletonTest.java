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

package com.bytechef.cli.core.skeleton;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.automation.project.ProjectHandler;
import com.bytechef.automation.project.definition.ProjectDefinition;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.skeleton.Skeleton.CodeWorkflow;
import com.bytechef.cli.core.skeleton.Skeleton.Language;
import com.bytechef.embedded.integration.IntegrationHandler;
import com.bytechef.embedded.integration.definition.IntegrationDefinition;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.stream.Stream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class SkeletonTest {

    private static final String SOURCE_DIRECTORY = "src/main/java";

    @TempDir
    Path tempDir;

    @ParameterizedTest
    @CsvSource({
        "false, false, false", "true, true, false", "true, false, true", "false, true, true", "true, true, true"
    })
    void testLanguageRequiresExactlyOneFlag(boolean java, boolean javascript, boolean python) {
        CliException cliException = assertThrows(
            CliException.class, () -> Skeleton.language(java, javascript, python));

        assertEquals(1, cliException.exitCode());
        assertEquals("Pass exactly one of --java, --js or --python.", cliException.getMessage());
    }

    @Test
    void testLanguagePicksTheOneFlag() {
        assertEquals(Language.JAVA, Skeleton.language(true, false, false));
        assertEquals(Language.JAVASCRIPT, Skeleton.language(false, true, false));
        assertEquals(Language.PYTHON, Skeleton.language(false, false, true));
    }

    @Test
    void testToCamelCaseJoinsTheDashedParts() {
        assertEquals("myComponent", Skeleton.toCamelCase("my-component"));
        assertEquals("myComponent", Skeleton.toCamelCase("MyComponent"));
        assertEquals("a1B2", Skeleton.toCamelCase("a1-b2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "1component", "my_component", "my component", "-component", "component-", "my--component"
    })
    void testToCamelCaseRejectsANameThatIsNoComponentName(String name) {
        CliException cliException = assertThrows(CliException.class, () -> Skeleton.toCamelCase(name));

        assertEquals(1, cliException.exitCode());
    }

    @Test
    void testToCamelCaseRejectsANameOverTheLimit() {
        assertThrows(CliException.class, () -> Skeleton.toCamelCase("a".repeat(129)));
    }

    @Test
    void testToPackageNameDefaultsOutsideByteChef() {
        assertEquals("com.example.mycomponent", Skeleton.toPackageName(null, "myComponent"));
        assertEquals("org.acme.tasks", Skeleton.toPackageName("org.acme.tasks", "myComponent"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "com.bytechef", "com.bytechef.component", "com.example.class", "com..example"
    })
    void testToPackageNameRejectsByteChefAndInvalidPackages(String basePackageName) {
        CliException cliException = assertThrows(
            CliException.class, () -> Skeleton.toPackageName(basePackageName, "myComponent"));

        assertEquals(1, cliException.exitCode());
    }

    @Test
    void testWriteRefusesAnExistingTargetAndWritesNothing() throws IOException {
        Path existingDirectory = Files.createDirectories(tempDir.resolve("my-project"));

        Files.writeString(existingDirectory.resolve("keep.txt"), "mine");

        CliException cliException = assertThrows(
            CliException.class,
            () -> Skeleton.write(
                tempDir.toString(), Map.of(Skeleton.FILE_NAME, "my-project"), Skeleton.javaProjectFiles(List.of())));

        assertEquals(1, cliException.exitCode());
        String message = cliException.getMessage();

        assertTrue(message.contains("already exists"), message);
        assertEquals(List.of(existingDirectory.resolve("keep.txt")), listFiles(tempDir));
    }

    @Test
    void testWriteProjectJavaScriptFillsTheServerPlaceholders() throws IOException {
        List<Path> paths = Skeleton.writeCodeWorkflow(
            CodeWorkflow.PROJECT, Language.JAVASCRIPT, "my-project", tempDir.toString(), 3);

        assertEquals(List.of(tempDir.resolve("my-project.js")), paths);

        String content = Files.readString(tempDir.resolve("my-project.js"));

        assertTrue(content.startsWith("({\n    name: \"my-project\",\n    version: \"3\","), content);
        assertTrue(!content.contains("__"), content);
    }

    @Test
    void testWriteIntegrationJavaScriptFillsTheServerPlaceholders() throws IOException {
        Skeleton.writeCodeWorkflow(
            CodeWorkflow.INTEGRATION, Language.JAVASCRIPT, "my-integration", tempDir.toString(), 2);

        String content = Files.readString(tempDir.resolve("my-integration.js"));

        assertTrue(
            content.startsWith(
                "({\n    componentName: \"myIntegration\",\n    name: \"my-integration\",\n    componentVersion: 2,"),
            content);
        assertTrue(!content.contains("__"), content);
    }

    @ParameterizedTest
    @CsvSource({
        "PROJECT, my-project, name=\"my-project\"", "INTEGRATION, my-integration, componentName=\"myIntegration\""
    })
    void testWritePythonEndsWithTheNamespace(CodeWorkflow codeWorkflow, String name, String expectedName)
        throws IOException {

        Skeleton.writeCodeWorkflow(codeWorkflow, Language.PYTHON, name, tempDir.toString(), 1);

        String content = Files.readString(tempDir.resolve(name + ".py"));

        assertEquals("types.SimpleNamespace(", lastTopLevelStatement(content));
        assertTrue(content.contains(expectedName), content);
        assertTrue(!content.contains("__NAME__") && !content.contains("__VERSION__"), content);
    }

    @Test
    void testWriteProjectJavaCompilesAndRegistersTheHandler() throws Exception {
        Skeleton.writeCodeWorkflow(CodeWorkflow.PROJECT, Language.JAVA, "my-project", tempDir.toString(), 4);

        Path projectDirectory = tempDir.resolve("my-project");

        assertTrue(Files.isExecutable(projectDirectory.resolve("gradlew")));
        assertTrue(Files.exists(projectDirectory.resolve("libs/project-api.jar")));
        assertTrue(Files.exists(projectDirectory.resolve("libs/workflow-api.jar")));
        assertTrue(Files.exists(projectDirectory.resolve("gradle/wrapper/gradle-wrapper.jar")));

        String settings = Files.readString(projectDirectory.resolve("settings.gradle.kts"));

        assertTrue(settings.contains("id(\"org.gradle.toolchains.foojay-resolver-convention\")"), settings);
        assertTrue(settings.contains("rootProject.name = \"my-project\""), settings);

        assertTrue(
            Files.exists(
                projectDirectory.resolve("src/test/java/com/example/myproject/MyProjectProjectHandlerTest.java")));

        try (URLClassLoader classLoader = compile(projectDirectory)) {
            ServiceLoader<ProjectHandler> serviceLoader = ServiceLoader.load(ProjectHandler.class, classLoader);

            Optional<ProjectHandler> projectHandlerOptional = serviceLoader.findFirst();

            ProjectHandler projectHandler = projectHandlerOptional.orElseThrow();

            ProjectDefinition projectDefinition = projectHandler.getDefinition();

            assertEquals("my-project", projectDefinition.getName());
            assertEquals("4", projectDefinition.getVersion());
        }
    }

    @Test
    void testWriteIntegrationJavaCompilesAndRegistersTheHandler() throws Exception {
        Skeleton.writeCodeWorkflow(CodeWorkflow.INTEGRATION, Language.JAVA, "my-integration", tempDir.toString(), 2);

        Path projectDirectory = tempDir.resolve("my-integration");

        assertTrue(Files.exists(projectDirectory.resolve("libs/integration-api.jar")));

        try (URLClassLoader classLoader = compile(projectDirectory)) {
            ServiceLoader<IntegrationHandler> serviceLoader = ServiceLoader.load(
                IntegrationHandler.class, classLoader);

            Optional<IntegrationHandler> integrationHandlerOptional = serviceLoader.findFirst();

            IntegrationHandler integrationHandler = integrationHandlerOptional.orElseThrow();

            IntegrationDefinition integrationDefinition = integrationHandler.getDefinition();

            assertEquals("myIntegration", integrationDefinition.getComponentName());
            assertEquals(2, integrationDefinition.getComponentVersion());
        }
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

        URI classesDirectoryUri = classesDirectory.toUri();

        return new URLClassLoader(new URL[] {
            classesDirectoryUri.toURL()
        }, SkeletonTest.class.getClassLoader());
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

    private static String lastTopLevelStatement(String content) {
        String lastStatement = null;

        for (String line : content.split("\n")) {
            if (!line.isBlank() && !Character.isWhitespace(line.charAt(0)) && "#)]}".indexOf(line.charAt(0)) < 0) {
                lastStatement = line;
            }
        }

        return lastStatement;
    }

    private static List<Path> listFiles(Path directory) throws IOException {
        try (Stream<Path> paths = Files.walk(directory)) {
            return paths.filter(Files::isRegularFile)
                .toList();
        }
    }
}
