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

package com.bytechef.cli.command.automation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bytechef.cli.core.error.CliException;
import com.fasterxml.jackson.core.type.TypeReference;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class JsonFilesTest {

    @Test
    void testInvalidJsonNamesThePositionWithoutEchoingTheValue() {
        ByteArrayInputStream standardInput = new ByteArrayInputStream(
            "{\"apiKey\": sk_live_x}".getBytes(StandardCharsets.UTF_8));

        CliException cliException = assertThrows(
            CliException.class,
            () -> JsonFiles.read("--parameters-file", "-", standardInput, new TypeReference<Map<String, Object>>() {}));

        assertEquals("Invalid JSON in --parameters-file at line 1, column 12.", cliException.getMessage());
    }
}
