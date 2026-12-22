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

package com.bytechef.platform.component.runner.external;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public enum ExternalLanguage {

    BASH("script.sh", List.of("bash"), "bash"),
    BUN("script.ts", List.of("bun", "run"), "bun"),
    CSHARP("script.cs", List.of("dotnet", "run", "-p:PublishAot=false", "--file"), "csharp"),
    DENO("script.ts", List.of("deno", "run", "--allow-all"), "deno"),
    FSHARP("script.fsx", List.of("dotnet", "fsi"), "fsharp"),
    GO("script.go", List.of("go", "run"), "go"),
    GROOVY("script.groovy", List.of("groovy"), "groovy"),
    JAVA("Main.java", List.of("jbang"), "java"),
    JAVASCRIPT("script.js", List.of("node"), "javascript", "js"),
    JSHELL("script.jsh", List.of("jbang"), "jshell"),
    JULIA("script.jl", List.of("julia"), "julia"),
    KOTLIN("script.kt", List.of("jbang"), "kotlin"),
    LUA("script.lua", List.of("lua"), "lua"),
    PERL("script.pl", List.of("perl"), "perl"),
    PHP("script.php", List.of("php"), "php"),
    POWERSHELL("script.ps1", List.of("pwsh", "-NoProfile", "-NonInteractive", "-File"), "powershell"),
    PYTHON("script.py", List.of("python3"), "python"),
    R("script.R", List.of("Rscript"), "r"),
    RUBY("script.rb", List.of("ruby"), "ruby"),
    SHELL("commands.sh", List.of("/bin/sh"), "shell"),
    ZX("script.mjs", List.of("zx"), "zx") {

        /**
         * The official zx image has no zx command on its PATH, only the script its own entrypoint starts.
         */
        @Override
        public List<String> getContainerInterpreter() {
            return List.of("node", "/zx/build/cli.js");
        }
    };

    private static final Map<String, ExternalLanguage> EXTERNAL_LANGUAGES_BY_ID = buildIndex();

    private final List<String> interpreter;
    private final List<String> languageIds;
    private final String sourceFileName;

    ExternalLanguage(String sourceFileName, List<String> interpreter, String... languageIds) {
        this.sourceFileName = sourceFileName;
        this.interpreter = List.copyOf(interpreter);
        this.languageIds = List.of(languageIds);
    }

    public static ExternalLanguage of(String languageId) {
        return find(languageId).orElseThrow(
            () -> new IllegalArgumentException(
                "Language '%s' cannot be executed by an external task runner".formatted(languageId)));
    }

    public static Optional<ExternalLanguage> find(String languageId) {
        return Optional.ofNullable(EXTERNAL_LANGUAGES_BY_ID.get(languageId));
    }

    /**
     * The command a container runs, followed by the source file, in the language's default image.
     */
    public List<String> getContainerInterpreter() {
        return interpreter;
    }

    /**
     * The command that runs the source file appended to it: the program first, then its arguments.
     */
    public List<String> getInterpreter() {
        return interpreter;
    }

    public String getLanguageId() {
        return languageIds.getFirst();
    }

    public String getSourceFileName() {
        return sourceFileName;
    }

    private static Map<String, ExternalLanguage> buildIndex() {
        Map<String, ExternalLanguage> externalLanguagesById = new HashMap<>();

        for (ExternalLanguage externalLanguage : values()) {
            for (String languageId : externalLanguage.languageIds) {
                externalLanguagesById.put(languageId, externalLanguage);
            }
        }

        return Map.copyOf(externalLanguagesById);
    }
}
