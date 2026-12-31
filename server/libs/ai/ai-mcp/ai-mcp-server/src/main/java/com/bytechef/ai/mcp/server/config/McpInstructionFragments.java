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

package com.bytechef.ai.mcp.server.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * @author Ivica Cardic
 */
final class McpInstructionFragments {

    private static final String MCP_INSTRUCTIONS_RESOURCE = "bytechef/mcp-instructions.md";

    private static final String ALWAYS_SECTION_HEADING = "## always";

    private static final String TOOLS_SECTION_HEADING_PREFIX = "## tools: ";

    private McpInstructionFragments() {
    }

    static String build(Collection<String> registeredToolNames) {
        Set<String> toolNames = Set.copyOf(registeredToolNames);

        List<String> lines = readMcpInstructionFragments().lines()
            .toList();

        StringBuilder instructions = new StringBuilder();
        StringBuilder currentSection = null;
        boolean includeCurrentSection = false;

        for (String line : lines) {
            if (line.equals(ALWAYS_SECTION_HEADING) || line.startsWith(TOOLS_SECTION_HEADING_PREFIX)) {
                if (includeCurrentSection) {
                    appendSection(instructions, currentSection);
                }

                currentSection = new StringBuilder();
                includeCurrentSection = line.equals(ALWAYS_SECTION_HEADING) || sectionToolNames(line).stream()
                    .anyMatch(toolNames::contains);

                continue;
            }

            if (currentSection != null) {
                currentSection.append('\n');
                currentSection.append(line);
            }
        }

        if (includeCurrentSection) {
            appendSection(instructions, currentSection);
        }

        return instructions.toString();
    }

    private static void appendSection(StringBuilder instructions, StringBuilder section) {
        String sectionText = section.toString();

        sectionText = sectionText.strip();

        if (sectionText.isEmpty()) {
            return;
        }

        if (!instructions.isEmpty()) {
            instructions.append("\n\n");
        }

        instructions.append(sectionText);
    }

    private static String readMcpInstructionFragments() {
        try (InputStream inputStream = McpInstructionFragments.class.getClassLoader()
            .getResourceAsStream(MCP_INSTRUCTIONS_RESOURCE)) {

            if (inputStream == null) {
                throw new IllegalStateException("Missing classpath resource " + MCP_INSTRUCTIONS_RESOURCE);
            }

            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static List<String> sectionToolNames(String toolsSectionHeading) {
        String namesPart = toolsSectionHeading.substring(TOOLS_SECTION_HEADING_PREFIX.length());

        return Arrays.stream(namesPart.split(","))
            .map(String::strip)
            .toList();
    }
}
