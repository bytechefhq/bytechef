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

package com.bytechef.ai.tool.util;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;

/**
 * @author Ivica Cardic
 */
public final class ToolInstructionsUtils {

    private static final Pattern PARAGRAPH_SEPARATOR = Pattern.compile("\\R\\s*\\R");
    private static final Pattern LINE_SEPARATOR = Pattern.compile("\\s*\\R\\s*");

    private ToolInstructionsUtils() {
    }

    public static String read(String location) {
        ClassPathResource resource = new ClassPathResource(location);

        String content;

        try {
            content = resource.getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read instructions resource: " + location, exception);
        }

        List<String> paragraphs = new ArrayList<>();

        for (String paragraph : PARAGRAPH_SEPARATOR.split(content.strip())) {
            paragraphs.add(LINE_SEPARATOR.matcher(paragraph.strip())
                .replaceAll(" "));
        }

        return String.join("\n\n", paragraphs);
    }
}
