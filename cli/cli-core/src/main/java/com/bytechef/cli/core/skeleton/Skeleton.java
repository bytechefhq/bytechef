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

import com.bytechef.cli.core.error.CliException;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;

/**
 * @author Ivica Cardic
 */
public final class Skeleton {

    public static final String CLASS_NAME = "__CLASS_NAME__";
    public static final String FILE_NAME = "__FILE_NAME__";
    public static final String PACKAGE = "__PACKAGE__";
    public static final String PACKAGE_PATH = "__PACKAGE_PATH__";
    public static final String VERSION = "__VERSION__";
    public static final String MAIN_JAVA_DIRECTORY = FILE_NAME + "/src/main/java/" + PACKAGE_PATH + "/";
    public static final String TEST_JAVA_DIRECTORY = FILE_NAME + "/src/test/java/" + PACKAGE_PATH + "/";

    private static final String DISPLAY_NAME = "__DISPLAY_NAME__";
    private static final String NAME = "__NAME__";

    private static final String BYTECHEF_PACKAGE = "com.bytechef";
    private static final Pattern NAME_PATTERN = Pattern.compile("[a-zA-Z][a-zA-Z0-9]{0,127}");

    private Skeleton() {
    }

    public static Language language(boolean java, boolean javascript, boolean python) {
        List<Language> languages = new ArrayList<>();

        if (java) {
            languages.add(Language.JAVA);
        }

        if (javascript) {
            languages.add(Language.JAVASCRIPT);
        }

        if (python) {
            languages.add(Language.PYTHON);
        }

        if (languages.size() != 1) {
            throw new CliException(1, "Pass exactly one of --java, --js or --python.");
        }

        return languages.getFirst();
    }

    public static String toCamelCase(String name) {
        StringBuilder sb = new StringBuilder();

        for (String part : name.split("-", -1)) {
            if (!part.isEmpty()) {
                sb.append(Character.toUpperCase(part.charAt(0)));
                sb.append(part.substring(1));
            }
        }

        String camelCaseName = sb.isEmpty() ? "" : Character.toLowerCase(sb.charAt(0)) + sb.substring(1);

        Matcher nameMatcher = NAME_PATTERN.matcher(camelCaseName);

        if (!nameMatcher.matches() || name.startsWith("-") || name.endsWith("-") || name.contains("--")) {

            throw new CliException(
                1, "The --name '" + name + "' must become a letter followed by letters and digits, at most 128 "
                    + "characters, once its dashes are removed: my-component becomes myComponent.");
        }

        return camelCaseName;
    }

    public static String toClassName(String camelCaseName) {
        return Character.toUpperCase(camelCaseName.charAt(0)) + camelCaseName.substring(1);
    }

    public static String toPackageName(String basePackageName, String camelCaseName) {
        String packageName = basePackageName == null
            ? "com.example." + camelCaseName.toLowerCase(Locale.ROOT) : basePackageName;

        requireJavaPackageName(packageName);

        if (packageName.equals(BYTECHEF_PACKAGE) || packageName.startsWith(BYTECHEF_PACKAGE + ".")) {
            throw new CliException(
                1, "The server does not load classes in com.bytechef packages from a custom jar. Pass another "
                    + "--base-package-name.");
        }

        return packageName;
    }

    public static String requireJavaPackageName(String packageName) {
        if (!SourceVersion.isName(packageName)) {
            throw new CliException(1, "The package '" + packageName + "' is not a valid Java package name.");
        }

        return packageName;
    }

    public static List<SkeletonFile> javaProjectFiles(List<String> libraries) {
        List<SkeletonFile> skeletonFiles = new ArrayList<>(
            List.of(
                new SkeletonFile("skeleton/gradle/build.gradle.kts", FILE_NAME + "/build.gradle.kts"),
                new SkeletonFile("skeleton/gradle/settings.gradle.kts", FILE_NAME + "/settings.gradle.kts"),
                new SkeletonFile("skeleton/gradle/gitignore", FILE_NAME + "/.gitignore"),
                new SkeletonFile("skeleton/gradle/gradlew", FILE_NAME + "/gradlew"),
                new SkeletonFile("skeleton/gradle/gradlew.bat", FILE_NAME + "/gradlew.bat"),
                new SkeletonFile(
                    "skeleton/gradle/gradle/wrapper/gradle-wrapper.jar",
                    FILE_NAME + "/gradle/wrapper/gradle-wrapper.jar"),
                new SkeletonFile(
                    "skeleton/gradle/gradle/wrapper/gradle-wrapper.properties",
                    FILE_NAME + "/gradle/wrapper/gradle-wrapper.properties")));

        for (String library : libraries) {
            skeletonFiles.add(new SkeletonFile("skeleton/libs/" + library, FILE_NAME + "/libs/" + library));
        }

        return skeletonFiles;
    }

    public static List<Path> writeCodeWorkflow(
        CodeWorkflow codeWorkflow, Language language, String name, String outputPath, int version) {

        String camelCaseName = toCamelCase(name);
        String directory = "skeleton/" + codeWorkflow.directory + "/";

        Map<String, String> placeholders = new LinkedHashMap<>();

        placeholders.put(FILE_NAME, name);
        placeholders.put(DISPLAY_NAME, name);
        placeholders.put(NAME, codeWorkflow == CodeWorkflow.INTEGRATION ? camelCaseName : name);
        placeholders.put(VERSION, String.valueOf(version));

        List<SkeletonFile> skeletonFiles = switch (language) {
            case JAVASCRIPT -> List.of(new SkeletonFile(directory + "starter.js", FILE_NAME + ".js"));
            case PYTHON -> List.of(new SkeletonFile(directory + "starter.py", FILE_NAME + ".py"));
            case JAVA -> codeWorkflowJavaFiles(codeWorkflow, directory, camelCaseName, placeholders);
        };

        return write(outputPath, placeholders, skeletonFiles);
    }

    @SuppressFBWarnings(value = "PATH_TRAVERSAL_IN", justification = "The output path is supplied by the CLI user.")
    public static List<Path> write(
        String outputPath, Map<String, String> placeholders, List<SkeletonFile> skeletonFiles) {

        Path outputDirectory = Path.of(outputPath);
        List<Path> targetPaths = new ArrayList<>();
        Set<Path> topLevelPaths = new LinkedHashSet<>();

        for (SkeletonFile skeletonFile : skeletonFiles) {
            Path relativePath = Path.of(replace(skeletonFile.path(), placeholders));

            targetPaths.add(outputDirectory.resolve(relativePath));
            topLevelPaths.add(outputDirectory.resolve(relativePath.getName(0)));
        }

        for (Path topLevelPath : topLevelPaths) {
            if (Files.exists(topLevelPath)) {
                throw new CliException(1, topLevelPath + " already exists. Pass another --name or --output-path.");
            }
        }

        for (int index = 0; index < skeletonFiles.size(); index++) {
            writeFile(skeletonFiles.get(index), targetPaths.get(index), placeholders);
        }

        return targetPaths;
    }

    private static List<SkeletonFile> codeWorkflowJavaFiles(
        CodeWorkflow codeWorkflow, String directory, String camelCaseName, Map<String, String> placeholders) {

        String packageName = toPackageName(null, camelCaseName);

        placeholders.put(PACKAGE_PATH, packageName.replace('.', '/'));
        placeholders.put(PACKAGE, packageName);
        placeholders.put(CLASS_NAME, toClassName(camelCaseName));

        String handler = codeWorkflow.handler;

        List<SkeletonFile> skeletonFiles = javaProjectFiles(List.of(codeWorkflow.library, "workflow-api.jar"));

        skeletonFiles.add(
            new SkeletonFile(directory + "java/" + handler + ".java",
                MAIN_JAVA_DIRECTORY + CLASS_NAME + handler + ".java"));
        skeletonFiles.add(
            new SkeletonFile("skeleton/project/java/MyWorkflow.java",
                MAIN_JAVA_DIRECTORY + "workflow/MyWorkflow.java"));
        skeletonFiles.add(
            new SkeletonFile(
                directory + "java/" + handler + "Test.java", TEST_JAVA_DIRECTORY + CLASS_NAME + handler + "Test.java"));

        return skeletonFiles;
    }

    private static boolean isPosix() {
        FileSystem fileSystem = FileSystems.getDefault();

        Set<String> fileAttributeViews = fileSystem.supportedFileAttributeViews();

        return fileAttributeViews.contains("posix");
    }

    private static byte[] readResource(String resource) {
        ClassLoader classLoader = Skeleton.class.getClassLoader();

        try (InputStream inputStream = classLoader.getResourceAsStream(resource)) {

            if (inputStream == null) {
                throw new IllegalStateException("Missing skeleton resource: " + resource);
            }

            return inputStream.readAllBytes();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the skeleton resource " + resource, exception);
        }
    }

    private static String replace(String text, Map<String, String> placeholders) {
        String replacedText = text;

        for (Map.Entry<String, String> entry : placeholders.entrySet()) {
            replacedText = replacedText.replace(entry.getKey(), entry.getValue());
        }

        return replacedText;
    }

    private static void writeFile(SkeletonFile skeletonFile, Path targetPath, Map<String, String> placeholders) {
        String resource = skeletonFile.resource();

        byte[] bytes = readResource(resource);

        if (!resource.endsWith(".jar")) {

            String content = replace(new String(bytes, StandardCharsets.UTF_8), placeholders);

            bytes = content.getBytes(StandardCharsets.UTF_8);
        }

        Path parentPath = targetPath.getParent();

        try {
            if (parentPath != null) {
                Files.createDirectories(parentPath);
            }

            Files.write(targetPath, bytes, StandardOpenOption.CREATE_NEW);

            if (resource.endsWith("/gradlew") && isPosix()) {
                Set<PosixFilePermission> posixFilePermissions = Files.getPosixFilePermissions(targetPath);

                posixFilePermissions.add(PosixFilePermission.OWNER_EXECUTE);

                Files.setPosixFilePermissions(targetPath, posixFilePermissions);
            }
        } catch (IOException exception) {
            throw new CliException(1, "Could not write " + targetPath + ": " + exception.getMessage());
        }
    }

    public enum CodeWorkflow {

        INTEGRATION("integration", "IntegrationHandler", "integration-api.jar"),
        PROJECT("project", "ProjectHandler", "project-api.jar");

        private final String directory;
        private final String handler;
        private final String library;

        CodeWorkflow(String directory, String handler, String library) {
            this.directory = directory;
            this.handler = handler;
            this.library = library;
        }
    }

    public enum Language {
        JAVA, JAVASCRIPT, PYTHON
    }
}
