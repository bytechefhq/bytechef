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

package com.bytechef.component.script.action;

/**
 * The languages that only a task runner outside the server can run. Each one is an action of the Script component that
 * runs a plain script, not a <code>perform</code> function.
 *
 * @author Ivica Cardic
 */
public enum ScriptLanguage {

    BUN(
        "bun", "Bun", "typescript", "TypeScript or JavaScript with Bun",
        """
            console.log('Hello from Bun');

            await Bun.write(`${process.env.BYTECHEF_OUTPUT_DIR}/output.json`, JSON.stringify({greeting: 'Hello from Bun'}));"""),
    CSHARP(
        "csharp", "C#", "csharp", "C#",
        """
            using System.Text.Json.Nodes;

            Console.WriteLine("Hello from C#");

            var output = new JsonObject { ["greeting"] = "Hello from C#" };

            File.WriteAllText(
                Path.Combine(Environment.GetEnvironmentVariable("BYTECHEF_OUTPUT_DIR")!, "output.json"), output.ToJsonString());"""),
    DENO(
        "deno", "Deno", "typescript", "TypeScript or JavaScript with Deno",
        """
            console.log('Hello from Deno');

            await Deno.writeTextFile(
                `${Deno.env.get('BYTECHEF_OUTPUT_DIR')}/output.json`, JSON.stringify({greeting: 'Hello from Deno'}));"""),
    FSHARP(
        "fsharp", "F#", "fsharp", "F#",
        """
            open System
            open System.IO
            open System.Text.Json

            printfn "Hello from F#"

            File.WriteAllText(
                Path.Combine(Environment.GetEnvironmentVariable "BYTECHEF_OUTPUT_DIR", "output.json"),
                JsonSerializer.Serialize {| greeting = "Hello from F#" |})"""),
    GO(
        "go", "Go", "go", "Go",
        """
            package main

            import (
            \t"encoding/json"
            \t"fmt"
            \t"os"
            \t"path/filepath"
            )

            func main() {
            \tfmt.Println("Hello from Go")

            \toutput, err := json.Marshal(map[string]any{"greeting": "Hello from Go"})

            \tif err != nil {
            \t\tpanic(err)
            \t}

            \terr = os.WriteFile(filepath.Join(os.Getenv("BYTECHEF_OUTPUT_DIR"), "output.json"), output, 0o644)

            \tif err != nil {
            \t\tpanic(err)
            \t}
            }"""),
    GROOVY(
        "groovy", "Groovy", "java", "Groovy",
        """
            import groovy.json.JsonOutput

            println 'Hello from Groovy'

            new File(System.getenv('BYTECHEF_OUTPUT_DIR'), 'output.json').text =
                JsonOutput.toJson([greeting: 'Hello from Groovy'])"""),
    JAVA(
        "java", "Java", "java", "Java with JBang",
        """
            import java.nio.file.Files;
            import java.nio.file.Path;

            public class Main {

                public static void main(String[] args) throws Exception {
                    System.out.println("Hello from Java");

                    Files.writeString(
                        Path.of(System.getenv("BYTECHEF_OUTPUT_DIR"), "output.json"), "{\\"greeting\\": \\"Hello from Java\\"}");
                }
            }"""),
    JSHELL(
        "jshell", "JShell", "java", "JShell with JBang",
        """
            import java.nio.file.*;

            System.out.println("Hello from JShell");

            Files.writeString(
                Path.of(System.getenv("BYTECHEF_OUTPUT_DIR"), "output.json"), "{\\"greeting\\": \\"Hello from JShell\\"}");"""),
    JULIA(
        "julia", "Julia", "julia", "Julia",
        """
            println("Hello from Julia")

            write(joinpath(ENV["BYTECHEF_OUTPUT_DIR"], "output.json"), "{\\"greeting\\": \\"Hello from Julia\\"}")"""),
    KOTLIN(
        "kotlin", "Kotlin", "kotlin", "Kotlin with JBang",
        """
            import java.io.File

            fun main() {
                println("Hello from Kotlin")

                File(System.getenv("BYTECHEF_OUTPUT_DIR"), "output.json").writeText("{\\"greeting\\": \\"Hello from Kotlin\\"}")
            }"""),
    LUA(
        "lua", "Lua", "lua", "Lua",
        """
            print("Hello from Lua")

            local output = assert(io.open(os.getenv("BYTECHEF_OUTPUT_DIR") .. "/output.json", "w"))

            output:write('{"greeting": "Hello from Lua"}')
            output:close()"""),
    PERL(
        "perl", "Perl", "perl", "Perl",
        """
            use strict;
            use warnings;
            use JSON::PP;

            print "Hello from Perl\\n";

            open(my $output, '>', "$ENV{BYTECHEF_OUTPUT_DIR}/output.json") or die $!;
            print $output encode_json({greeting => 'Hello from Perl'});
            close($output);"""),
    PHP(
        "php", "PHP", "php", "PHP",
        """
            <?php

            echo "Hello from PHP\\n";

            file_put_contents(getenv('BYTECHEF_OUTPUT_DIR') . '/output.json', json_encode(['greeting' => 'Hello from PHP']));"""),
    POWERSHELL(
        "powershell", "PowerShell", "powershell", "PowerShell",
        """
            $ErrorActionPreference = 'Stop'

            Write-Output 'Hello from PowerShell'

            @{greeting = 'Hello from PowerShell'} | ConvertTo-Json | Set-Content (Join-Path $env:BYTECHEF_OUTPUT_DIR 'output.json')"""),
    R(
        "r", "R", "r", "R",
        """
            cat("Hello from R\\n")

            writeLines('{"greeting": "Hello from R"}', file.path(Sys.getenv("BYTECHEF_OUTPUT_DIR"), "output.json"))"""),
    RUBY(
        "ruby", "Ruby", "ruby", "Ruby",
        """
            require 'json'

            puts 'Hello from Ruby'

            File.write("#{ENV['BYTECHEF_OUTPUT_DIR']}/output.json", JSON.generate({greeting: 'Hello from Ruby'}))"""),
    ZX(
        "zx", "zx", "typescript", "JavaScript shell with zx",
        """
            await $`echo ${'Hello from zx'}`.pipe(process.stdout);

            await fs.writeJson(`${process.env.BYTECHEF_OUTPUT_DIR}/output.json`, {greeting: 'Hello from zx'});""");

    private final String defaultScript;
    private final String description;
    private final String editorLanguageId;
    private final String name;
    private final String title;

    ScriptLanguage(String name, String title, String editorLanguageId, String description, String defaultScript) {
        this.name = name;
        this.title = title;
        this.editorLanguageId = editorLanguageId;
        this.description = description;
        this.defaultScript = defaultScript;
    }

    public String getDefaultScript() {
        return defaultScript;
    }

    /**
     * What the action runs, as it reads after the word "Executes".
     */
    public String getDescription() {
        return description;
    }

    /**
     * The code editor's name for the language, which is not always the language's own.
     */
    public String getEditorLanguageId() {
        return editorLanguageId;
    }

    /**
     * The name of the action, which is also the id the task runners know the language by.
     */
    public String getName() {
        return name;
    }

    public String getTitle() {
        return title;
    }
}
