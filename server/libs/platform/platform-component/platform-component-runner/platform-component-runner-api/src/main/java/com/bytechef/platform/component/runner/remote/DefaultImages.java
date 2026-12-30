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

package com.bytechef.platform.component.runner.remote;

import java.util.Map;
import java.util.Optional;

/**
 * The container image a remote task runner uses for a language when the task names none.
 *
 * @author Ivica Cardic
 */
public final class DefaultImages {

    private static final String BUN = "oven/bun:1.3-alpine";
    private static final String DENO = "denoland/deno:2.5.6";
    private static final String DOTNET = "mcr.microsoft.com/dotnet/sdk:10.0";
    private static final String GO = "golang:1.25-alpine";
    private static final String GROOVY = "groovy:5.0-jdk21";
    private static final String JBANG = "jbangdev/jbang:0.145.0-java-21";
    private static final String JULIA = "julia:1.12";
    private static final String LUA = "nickblah/lua:5.4-alpine";
    private static final String NODE = "node:22-alpine";
    private static final String PERL = "perl:5.42-slim";
    private static final String PHP = "php:8.4-cli-alpine";
    private static final String PYTHON = "python:3.12-slim";
    private static final String R = "r-base:4.5.2";
    private static final String RUBY = "ruby:3.4-slim";
    private static final String UBUNTU = "ubuntu:24.04";
    private static final String ZX = "ghcr.io/google/zx:8.8.5";

    private static final Map<String, String> DEFAULT_IMAGES = Map.ofEntries(
        Map.entry("bash", UBUNTU), Map.entry("bun", BUN), Map.entry("csharp", DOTNET), Map.entry("deno", DENO),
        Map.entry("fsharp", DOTNET), Map.entry("go", GO), Map.entry("groovy", GROOVY), Map.entry("java", JBANG),
        Map.entry("javascript", NODE), Map.entry("js", NODE), Map.entry("jshell", JBANG), Map.entry("julia", JULIA),
        Map.entry("kotlin", JBANG), Map.entry("lua", LUA), Map.entry("perl", PERL), Map.entry("php", PHP),
        Map.entry("powershell", DOTNET), Map.entry("python", PYTHON), Map.entry("r", R), Map.entry("ruby", RUBY),
        Map.entry("shell", UBUNTU), Map.entry("zx", ZX));

    private DefaultImages() {
    }

    public static Optional<String> find(String languageId) {
        return Optional.ofNullable(DEFAULT_IMAGES.get(languageId));
    }
}
