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

package com.bytechef.component.commands.action;

import org.jspecify.annotations.Nullable;

/**
 * The languages that, next to shell, Python and Node, have an action of their own. The lines of each are one source
 * file.
 *
 * @author Ivica Cardic
 */
public enum CommandsLanguage {

    BUN("bun", "Bun", "a TypeScript or JavaScript program", "bun run", null),
    CSHARP("csharp", "C#", "a C# program", "dotnet run", "It is a file-based program, so it needs no project file."),
    DENO("deno", "Deno", "a TypeScript or JavaScript program", "deno run", "It runs with all permissions."),
    FSHARP("fsharp", "F#", "an F# script", "dotnet fsi", null),
    GO("go", "Go", "a Go program", "go run", "Start with package main and define func main()."),
    GROOVY("groovy", "Groovy", "a Groovy script", "groovy", null),
    JAVA(
        "java", "Java", "a Java program", "JBang",
        "They are saved as Main.java, so a public class must be named Main. A //DEPS line adds a Maven dependency."),
    JSHELL("jshell", "JShell", "a JShell script", "JBang", "A //DEPS line adds a Maven dependency."),
    JULIA("julia", "Julia", "a Julia script", "julia", null),
    KOTLIN(
        "kotlin", "Kotlin", "a Kotlin program", "JBang", "Define fun main(). A //DEPS line adds a Maven dependency."),
    LUA("lua", "Lua", "a Lua script", "lua", null),
    PERL("perl", "Perl", "a Perl script", "perl", null),
    PHP("php", "PHP", "a PHP script", "php", "Start with <?php, or the lines are printed instead of run."),
    POWERSHELL("powershell", "PowerShell", "a PowerShell script", "pwsh", null),
    R("r", "R", "an R script", "Rscript", null),
    RUBY("ruby", "Ruby", "a Ruby script", "ruby", null),
    ZX("zx", "zx", "a zx script", "zx", "Shell commands are written as $`command`, with await in front.");

    private final String command;
    private final @Nullable String hint;
    private final String name;
    private final String source;
    private final String title;

    CommandsLanguage(String name, String title, String source, String command, @Nullable String hint) {
        this.name = name;
        this.title = title;
        this.source = source;
        this.command = command;
        this.hint = hint;
    }

    /**
     * The program that runs the lines, as the user knows it.
     */
    public String getCommand() {
        return command;
    }

    /**
     * What the lines need besides being valid source.
     */
    public @Nullable String getHint() {
        return hint;
    }

    /**
     * The name of the action, which is also the id the task runners know the language by.
     */
    public String getName() {
        return name;
    }

    /**
     * What the lines make up, with its article.
     */
    public String getSource() {
        return source;
    }

    public String getTitle() {
        return title;
    }
}
