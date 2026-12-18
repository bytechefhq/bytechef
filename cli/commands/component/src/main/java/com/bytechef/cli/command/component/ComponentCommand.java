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

package com.bytechef.cli.command.component;

import com.bytechef.cli.command.component.init.openapi.ComponentInitOpenApiGenerator;
import com.bytechef.cli.core.error.CliException;
import com.bytechef.cli.core.skeleton.Skeleton;
import com.bytechef.cli.core.skeleton.SkeletonFile;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * @author Ivica Cardic
 */
@org.springframework.stereotype.Component
public class ComponentCommand {

    private static final String DEFAULT_OPEN_API_PACKAGE_NAME = "com.bytechef.component";

    private static final String NATIVE_IMAGE_CODE_PROPERTY = "org.graalvm.nativeimage.imagecode";

    private static final String NATIVE_REFUSAL =
        "Generating a component from an OpenAPI specification is not available in the native build yet. Run it from "
            + "the JVM build: build it with './gradlew :cli:cli-app:installDist' and run "
            + "'cli/cli-app/build/install/bytechef/bin/bytechef component init ...', or run "
            + "'./gradlew :cli:cli-app:run --args=\"component init ...\"' with absolute paths.";

    private static final String TITLE = "__TITLE__";

    @Command(
        name = "component init",
        description = "Generate a component: a JavaScript, Python or Java skeleton, or a Java component from an "
            + "OpenAPI specification.")
    public void init(
        @Option(
            longName = "base-package-name",
            description = "package for generated Java classes (com.example.<name> for a custom Java skeleton, "
                + "com.bytechef.component otherwise)") String basePackageName,
        @Option(
            longName = "internal-component",
            description = "if a component is the internal one(ships with the platform) or the custom one",
            defaultValue = "false") boolean internalComponent,
        @Option(longName = "java", description = "write a Java Gradle project", defaultValue = "false") boolean java,
        @Option(longName = "js", description = "write a JavaScript file", defaultValue = "false") boolean javascript,
        @Option(longName = "name", shortName = 'n', description = "component name", required = true) String name,
        @Option(longName = "open-api-path", description = "path to the OpenAPI specification") String openApiPath,
        @Option(
            longName = "output-path", shortName = 'o',
            description = "where to write the generated files (current dir by default)",
            required = true) String outputPath,
        @Option(longName = "python", description = "write a Python file", defaultValue = "false") boolean python,
        @Option(
            longName = "version", shortName = 'v', description = "the component version",
            defaultValue = "1") int version)
        throws Exception {

        if (openApiPath != null && !openApiPath.isEmpty()) {
            if (javascript || python) {
                throw new CliException(1, "--open-api-path generates a Java component: drop --js and --python.");
            }

            if (System.getProperty(NATIVE_IMAGE_CODE_PROPERTY) != null) {
                throw new CliException(1, NATIVE_REFUSAL);
            }

            generateOpenApiComponent(
                basePackageName == null ? DEFAULT_OPEN_API_PACKAGE_NAME : basePackageName, internalComponent, name,
                openApiPath, outputPath, version);

            return;
        }

        Skeleton.Language language = Skeleton.language(java, javascript, python);

        String componentName = Skeleton.toCamelCase(name);

        Map<String, String> placeholders = new LinkedHashMap<>();

        placeholders.put(Skeleton.FILE_NAME, name);
        placeholders.put("__NAME__", componentName);
        placeholders.put(TITLE, name);
        placeholders.put(Skeleton.VERSION, String.valueOf(version));

        List<SkeletonFile> skeletonFiles = switch (language) {
            case JAVASCRIPT -> List.of(new SkeletonFile("skeleton/component/starter.js", Skeleton.FILE_NAME + ".js"));
            case PYTHON -> List.of(new SkeletonFile("skeleton/component/starter.py", Skeleton.FILE_NAME + ".py"));
            case JAVA -> javaFiles(basePackageName, internalComponent, componentName, placeholders);
        };

        for (Path path : Skeleton.write(outputPath, placeholders, skeletonFiles)) {
            System.out.println(path);
        }
    }

    private static List<SkeletonFile> javaFiles(
        String basePackageName, boolean internalComponent, String componentName, Map<String, String> placeholders) {

        String packageName = internalComponent
            ? Skeleton.requireJavaPackageName(
                basePackageName == null ? DEFAULT_OPEN_API_PACKAGE_NAME : basePackageName)
            : Skeleton.toPackageName(basePackageName, componentName);

        placeholders.put(Skeleton.PACKAGE_PATH, packageName.replace('.', '/'));
        placeholders.put(Skeleton.PACKAGE, packageName);
        placeholders.put(Skeleton.CLASS_NAME, Skeleton.toClassName(componentName));

        List<SkeletonFile> skeletonFiles =
            Skeleton.javaProjectFiles(List.of("component-api.jar", "definition-api.jar"));

        skeletonFiles.addAll(
            List.of(
                new SkeletonFile(
                    "skeleton/component/java/ComponentHandler.java",
                    Skeleton.MAIN_JAVA_DIRECTORY + Skeleton.CLASS_NAME + "ComponentHandler.java"),
                new SkeletonFile(
                    "skeleton/component/java/MyAction.java",
                    Skeleton.MAIN_JAVA_DIRECTORY + "action/" + Skeleton.CLASS_NAME + "MyAction.java"),
                new SkeletonFile(
                    "skeleton/component/java/ComponentHandlerTest.java",
                    Skeleton.TEST_JAVA_DIRECTORY + Skeleton.CLASS_NAME + "ComponentHandlerTest.java"),
                new SkeletonFile(
                    "skeleton/component/java/icon.svg",
                    Skeleton.FILE_NAME + "/src/main/resources/assets/" + Skeleton.FILE_NAME + ".svg")));

        return skeletonFiles;
    }

    @SuppressFBWarnings("PATH_TRAVERSAL_IN")
    private void generateOpenApiComponent(
        String basePackageName, boolean internalComponent, String name, String openApiPath, String outputPath,
        int version) throws Exception {

        if (!openApiPath.matches("^http(s)?://.*") && !new File(openApiPath).exists()) {
            throw new RuntimeException("The OpenAPI file is not found: " + openApiPath);
        }

        ComponentInitOpenApiGenerator generator = new ComponentInitOpenApiGenerator(
            basePackageName, name.toLowerCase(), version, internalComponent, openApiPath, outputPath, null);

        generator.generate();
    }
}
