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

package com.bytechef.cli.command.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.cli.core.error.CliException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class EmbeddedIntegrationCommandTest {

    @TempDir
    Path tempDir;

    private Path dataFile;

    @BeforeEach
    void setUp() throws Exception {
        dataFile = tempDir.resolve("instance.json");

        Files.writeString(dataFile, "{\"connection\": {\"parameters\": {}}}");
    }

    private EmbeddedIntegrationCommand command() {
        EmbeddedIntegrationCommand embeddedIntegrationCommand = new EmbeddedIntegrationCommand();

        embeddedIntegrationCommand.setConfigPath(tempDir.resolve("no-config"));
        embeddedIntegrationCommand.setEnvironmentVariables(Map.of());

        return embeddedIntegrationCommand;
    }

    @Test
    void testInstanceCreateOfAnEmptyReplyFails() throws Exception {
        try (StubApi stub = StubApi.start(200, "")) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().integrationInstanceCreate(
                    "user-1", 3L, "@" + dataFile, null, stub.host(), "btc_x", "PRODUCTION"));

            assertEquals(1, cliException.exitCode());
            assertEquals(
                "ByteChef returned an empty response for the created integration instance id.",
                cliException.getMessage());
            assertEquals("POST", stub.lastMethod());
        }
    }

    @Test
    void testInstanceCreateUnreadableReplyNamesTheIntegrationToCheck() throws Exception {
        try (StubApi stub = StubApi.start(200, "<html>proxy</html>")) {
            CliException cliException = assertThrows(
                CliException.class,
                () -> command().integrationInstanceCreate(
                    "user-1", 3L, "@" + dataFile, null, stub.host(), "btc_x", "PRODUCTION"));

            assertEquals(1, cliException.exitCode());
            assertEquals(
                "ByteChef gave no usable reply. The request may have reached ByteChef: run 'bytechef embedded "
                    + "integration get --external-user-id user-1 --id 3' before retrying.",
                cliException.getMessage());
        }
    }

    @Test
    void testInstanceCreateOnAnUnreachableHostSaysItWasNotReached() throws Exception {
        String host;

        try (StubApi stub = StubApi.start(200, "")) {
            host = stub.host();
        }

        CliException cliException = assertThrows(
            CliException.class,
            () -> command().integrationInstanceCreate("user-1", 3L, "@" + dataFile, null, host, "btc_x", "PRODUCTION"));

        assertEquals(1, cliException.exitCode());
        assertTrue(cliException.getMessage()
            .startsWith("Cannot reach ByteChef: "), cliException.getMessage());
    }
}
