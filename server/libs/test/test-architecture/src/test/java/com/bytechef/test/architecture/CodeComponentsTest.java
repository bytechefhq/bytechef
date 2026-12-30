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

import com.bytechef.platform.component.runner.CodeComponents;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class CodeComponentsTest {

    private static final Pattern ACTION_PATTERN = Pattern.compile("\\baction\\(");
    private static final Pattern CLUSTER_ELEMENT_NAME_PATTERN = Pattern.compile(
        "\\bclusterElement\\(\\s*(?:\"(\\w+)\"|(\\w+))");
    private static final Pattern CODE_PATTERN = Pattern.compile(
        "\\b(ProcessBuilder|Runtime\\.getRuntime|org\\.zeroturnaround\\.exec|org\\.apache\\.commons\\.exec" +
            "|org\\.graalvm\\.polyglot|com\\.bytechef\\.platform\\.component\\.(runner|polyglot)|javax\\.script" +
            "|javax\\.tools|io\\.github\\.markpollack\\.claude|org\\.springaicommunity\\.agent\\.(common\\.)?exec" +
            "|URLClassLoader|SecureClassLoader|defineClass)\\b");
    private static final List<String> COMPONENTS_PATHS = List.of(
        "server/libs/modules/components", "server/ee/libs/modules/components");
    private static final Pattern DEFINITION_CLUSTER_ELEMENT_NAME_PATTERN = Pattern.compile(
        "^ {4}\"name\" ?: \"(\\w+)\"", Pattern.MULTILINE);
    private static final Pattern DEFINITION_COMPONENT_NAME_PATTERN = Pattern.compile(
        "^ {2}\"name\" ?: \"(\\w+)\"", Pattern.MULTILINE);
    private static final Pattern LIMITED_SCRIPT_PATTERN = Pattern.compile("\\bScriptCaller\\.AGENT_SKILL\\b");
    private static final Pattern SCRIPT_IMPORT_PATTERN = Pattern.compile(
        "^import com\\.bytechef\\.platform\\.component\\.(runner|polyglot)\\..*;$", Pattern.MULTILINE);
    private static final String SOURCE_PATH = "/src/main/java/";

    @Test
    void testCodeOfComponentsIsClosedToTheScriptsOfAnAgent() throws IOException {
        Map<Path, Map<Path, String>> moduleSources = getModuleSources();
        Set<String> violations = new TreeSet<>();
        int codeSourceCount = 0;

        for (Map.Entry<Path, Map<Path, String>> moduleEntry : moduleSources.entrySet()) {
            Map<Path, String> sources = moduleEntry.getValue();
            Set<String> openComponentNames = getComponentNames(moduleEntry.getKey());

            openComponentNames.removeIf(CodeComponents::isCodeComponent);

            for (Map.Entry<Path, String> sourceEntry : sources.entrySet()) {
                if (!runsCode(sourceEntry.getValue())) {
                    continue;
                }

                codeSourceCount++;

                for (String usage : getUsages(sourceEntry.getKey(), sources)) {
                    for (String componentName : openComponentNames) {
                        if (!CodeComponents.isCodeClusterElement(componentName, usage)) {
                            violations.add(
                                "%s/%s through %s".formatted(
                                    componentName, usage, getClassName(sourceEntry.getKey())));
                        }
                    }
                }
            }
        }

        assertThat(codeSourceCount).isPositive();
        assertThat(violations)
            .as(
                "These run code or commands on the server. Add the names of the components, or of the cluster " +
                    "elements that do it, to CodeComponents, so that a script of an AI agent cannot call them.")
            .isEmpty();
    }

    @Test
    void testNamesOfCodeComponentsExist() throws IOException {
        Set<String> names = new TreeSet<>();

        for (Path modulePath : getModuleSources().keySet()) {
            names.addAll(getComponentNames(modulePath));
        }

        for (Path definitionPath : getPaths("/src/test/resources/definition/", ".json")) {
            String definition = Files.readString(definitionPath);

            for (String componentName : getMatches(DEFINITION_COMPONENT_NAME_PATTERN, definition)) {
                for (String elementName : getMatches(DEFINITION_CLUSTER_ELEMENT_NAME_PATTERN, definition)) {
                    names.add(componentName + "/" + elementName);
                }
            }
        }

        assertThat(names).containsAll(CodeComponents.getComponentNames());
        assertThat(names).containsAll(CodeComponents.getClusterElementNames());
    }

    private static String getClassName(Path sourcePath) {
        String fileName = String.valueOf(sourcePath.getFileName());

        return fileName.substring(0, fileName.indexOf('.'));
    }

    private static Set<String> getClusterElementNames(String source) {
        Set<String> clusterElementNames = new TreeSet<>();
        Matcher matcher = CLUSTER_ELEMENT_NAME_PATTERN.matcher(source);

        while (matcher.find()) {
            String name = matcher.group(1);

            if (name == null) {
                name = matcher.group(2);

                Matcher constantMatcher = Pattern.compile("\\b" + name + " = \"(\\w+)\"")
                    .matcher(source);

                if (constantMatcher.find()) {
                    name = constantMatcher.group(1);
                }
            }

            clusterElementNames.add(name);
        }

        return clusterElementNames;
    }

    private static Set<String> getComponentNames(Path modulePath) throws IOException {
        Set<String> componentNames = new TreeSet<>();
        Path definitionsPath = modulePath.resolve("src/test/resources/definition");

        if (Files.isDirectory(definitionsPath)) {
            try (Stream<Path> pathStream = Files.list(definitionsPath)) {
                for (Path definitionPath : pathStream.toList()) {
                    componentNames.addAll(
                        getMatches(DEFINITION_COMPONENT_NAME_PATTERN, Files.readString(definitionPath)));
                }
            }
        }

        if (componentNames.isEmpty()) {
            componentNames.add(toComponentName(String.valueOf(modulePath.getFileName())));
        }

        return componentNames;
    }

    private static Set<String> getMatches(Pattern pattern, String content) {
        Set<String> matches = new TreeSet<>();
        Matcher matcher = pattern.matcher(content);

        while (matcher.find()) {
            matches.add(matcher.group(1));
        }

        return matches;
    }

    private static Map<Path, Map<Path, String>> getModuleSources() throws IOException {
        Map<Path, Map<Path, String>> moduleSources = new TreeMap<>();

        for (Path sourcePath : getPaths(SOURCE_PATH, ".java")) {
            String path = sourcePath.toString();
            Path modulePath = Path.of(path.substring(0, path.indexOf(SOURCE_PATH)));

            Map<Path, String> sources = moduleSources.computeIfAbsent(modulePath, key -> new TreeMap<>());

            sources.put(sourcePath, Files.readString(sourcePath));
        }

        return moduleSources;
    }

    private static List<Path> getPaths(String directory, String extension) throws IOException {
        Path rootPath = ServerModule.getRootPath();
        List<Path> paths = new ArrayList<>();

        for (String componentsPath : COMPONENTS_PATHS) {
            try (Stream<Path> pathStream = Files.walk(rootPath.resolve(componentsPath))) {
                pathStream.filter(
                    path -> {
                        String pathString = path.toString();

                        return pathString.contains(directory) && pathString.endsWith(extension);
                    })
                    .forEach(paths::add);
            }
        }

        return paths;
    }

    private static Set<String> getUsages(Path codeSourcePath, Map<Path, String> sources) {
        Set<String> usages = new TreeSet<>();
        Set<Path> visitedPaths = new TreeSet<>();
        Deque<Path> paths = new ArrayDeque<>(List.of(codeSourcePath));

        while (!paths.isEmpty()) {
            Path path = paths.pop();

            if (!visitedPaths.add(path)) {
                continue;
            }

            String source = sources.get(path);
            String className = getClassName(path);

            Set<String> clusterElementNames = getClusterElementNames(source);
            Matcher actionMatcher = ACTION_PATTERN.matcher(source);

            usages.addAll(clusterElementNames);

            if (actionMatcher.find()) {
                usages.add(className);
            } else if (clusterElementNames.isEmpty()) {
                Pattern classNamePattern = Pattern.compile("\\b" + className + "\\b");

                for (Map.Entry<Path, String> entry : sources.entrySet()) {
                    Matcher classNameMatcher = classNamePattern.matcher(entry.getValue());

                    if (classNameMatcher.find()) {
                        paths.add(entry.getKey());
                    }
                }
            }
        }

        if (usages.isEmpty()) {
            usages.add(getClassName(codeSourcePath));
        }

        return usages;
    }

    private static boolean runsCode(String source) {
        String checkedSource = source;
        Matcher limitedScriptMatcher = LIMITED_SCRIPT_PATTERN.matcher(source);

        if (limitedScriptMatcher.find()) {
            Matcher scriptImportMatcher = SCRIPT_IMPORT_PATTERN.matcher(source);

            checkedSource = scriptImportMatcher.replaceAll("");
        }

        Matcher codeMatcher = CODE_PATTERN.matcher(checkedSource);

        return codeMatcher.find();
    }

    private static String toComponentName(String moduleName) {
        Matcher matcher = Pattern.compile("-(\\w)")
            .matcher(moduleName);

        return matcher.replaceAll(
            matchResult -> matchResult.group(1)
                .toUpperCase());
    }
}
