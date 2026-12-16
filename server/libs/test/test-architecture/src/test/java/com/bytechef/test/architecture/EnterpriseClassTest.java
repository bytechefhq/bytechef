/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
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
 * @author Ivica Cardic
 */
class EnterpriseClassTest {

    private static final String LICENSE_HEADER = """
        /*
         * Copyright 2025 ByteChef
         *
         * Licensed under the ByteChef Enterprise license (the "Enterprise License");
         * you may not use this file except in compliance with the Enterprise License.
         */
        """;
    private static final Pattern PACKAGE_PATTERN = Pattern.compile("^package\\s+([\\w.]+);", Pattern.MULTILINE);
    private static final Pattern VERSION_PATTERN = Pattern.compile("@version\\s+ee\\b");

    @Test
    void testEnterpriseClassesAreInEnterprisePackage() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (Path sourcePath : getEnterpriseSourcePaths("/src/main/java/")) {
            String packageName = getPackageName(Files.readString(sourcePath));

            if (!packageName.startsWith("com.bytechef.ee")) {
                violations.add(sourcePath + " (" + packageName + ")");
            }
        }

        assertThat(violations)
            .as("Classes under server/ee belong in a com.bytechef.ee package.")
            .isEmpty();
    }

    @Test
    void testEnterpriseClassesHaveEnterpriseVersion() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (Path sourcePath : getEnterpriseSourcePaths("/src/main/java/")) {
            String path = sourcePath.toString();

            if (path.endsWith("/package-info.java")) {
                continue;
            }

            Matcher matcher = VERSION_PATTERN.matcher(Files.readString(sourcePath));

            if (!matcher.find()) {
                violations.add(sourcePath.toString());
            }
        }

        assertThat(violations)
            .as("Classes under server/ee carry @version ee in their Javadoc.")
            .isEmpty();
    }

    @Test
    void testEnterpriseSourcesHaveEnterpriseLicenseHeader() throws IOException {
        Set<String> violations = new TreeSet<>();

        for (Path sourcePath : getEnterpriseSourcePaths("/src/")) {
            String source = Files.readString(sourcePath);

            if (!source.startsWith(LICENSE_HEADER)) {
                violations.add(sourcePath.toString());
            }
        }

        assertThat(violations)
            .as("Sources under server/ee, tests and package-info files included, carry the Enterprise license header. "
                +
                "Spotless adds it to a class with @version ee; a package-info file needs it by hand.")
            .isEmpty();
    }

    private static List<Path> getEnterpriseSourcePaths(String sourceRoot) throws IOException {
        Path enterprisePath = ServerModule.getRootPath()
            .resolve("server/ee");

        try (Stream<Path> paths = Files.walk(enterprisePath)) {
            return paths
                .filter(path -> isSource(enterprisePath.relativize(path), sourceRoot))
                .toList();
        }
    }

    private static String getPackageName(String source) {
        Matcher matcher = PACKAGE_PATTERN.matcher(source);

        if (matcher.find()) {
            return matcher.group(1);
        }

        return "";
    }

    private static boolean isSource(Path relativePath, String sourceRoot) {
        String path = relativePath.toString();

        return path.endsWith(".java") && path.contains(sourceRoot) && !path.contains("/build/") &&
            !path.contains("/generated/");
    }
}
