/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.configuration.generator;

import com.bytechef.cli.command.component.init.openapi.ComponentInitOpenApiGenerator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenApiGenerator {

    private static final String[] LIBS = new String[] {
        "/libs/auto-service-annotations-1.1.1.jar",
        "/libs/component-api.jar",
        "/libs/definition-api.jar"
    };

    public static String generate(String componentName, Path openApiSpecificationPath) throws Exception {
        Path jarsDir = Files.createTempDirectory("jars");

        try {
            Path outputPath = Files.createTempDirectory("open_api_output");

            try {
                for (String lib : LIBS) {
                    extractJarFromResource(lib, jarsDir);
                }

                ComponentInitOpenApiGenerator generator = new ComponentInitOpenApiGenerator(
                    "com.bytechef.component", componentName, 1, true, openApiSpecificationPath.toString(),
                    outputPath.toString(), jarsDir.toString());

                try {
                    generator.generate();
                } catch (ClassNotFoundException classNotFoundException) {
                    throw new IllegalStateException(
                        "No actions could be generated from the document. It uses an OpenAPI feature that API " +
                            "connectors do not support; the server log says which one.",
                        classNotFoundException);
                }

                Path definitionPath = outputPath.resolve(componentName)
                    .resolve("src/test/resources/definition")
                    .resolve(componentName + "_v1.json");

                return Files.readString(definitionPath);
            } finally {
                deleteDirectoryRecursively(outputPath.toFile());
            }
        } finally {
            deleteDirectoryRecursively(jarsDir.toFile());
        }
    }

    private static void extractJarFromResource(String resourcePath, Path destDir) throws Exception {
        Path jarPath = destDir.resolve(new File(resourcePath).getName());

        try (InputStream is = OpenApiGenerator.class.getResourceAsStream(resourcePath)) {
            Files.copy(is, jarPath);
        }
    }

    @SuppressFBWarnings("RV")
    private static void deleteDirectoryRecursively(File dir) {
        File[] files = dir.listFiles();

        if (files != null) {
            for (File file : files) {
                deleteDirectoryRecursively(file);
            }
        }

        dir.delete();
    }
}
