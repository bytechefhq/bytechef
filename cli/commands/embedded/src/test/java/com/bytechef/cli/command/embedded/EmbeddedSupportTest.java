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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.bytechef.cli.client.embeddedconfiguration.model.CreateFrontendIntegrationInstanceRequestModel;
import com.bytechef.cli.core.config.CliConfig;
import com.bytechef.cli.core.config.Environment;
import com.bytechef.cli.core.error.CliException;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * @author Ivica Cardic
 */
class EmbeddedSupportTest {

    private static final InputStream EMPTY_INPUT = new ByteArrayInputStream(new byte[0]);

    @TempDir
    Path tempDir;

    @Test
    void testReadBodyAcceptsLiteralJson() {
        Map<?, ?> body = EmbeddedSupport.readBody("{\"name\":\"New Name\"}", Map.class, EMPTY_INPUT);

        assertEquals("New Name", body.get("name"));
    }

    @Test
    void testReadBodyReadsAFile() throws Exception {
        Path dataFile = tempDir.resolve("body.json");

        Files.writeString(dataFile, "{\"name\":\"From File\"}");

        Map<?, ?> body = EmbeddedSupport.readBody("@" + dataFile, Map.class, EMPTY_INPUT);

        assertEquals("From File", body.get("name"));
    }

    @Test
    void testReadBodyReadsStandardInput() {
        InputStream standardInput = new ByteArrayInputStream(
            "{\"name\":\"From Stdin\"}".getBytes(StandardCharsets.UTF_8));

        Map<?, ?> body = EmbeddedSupport.readBody("-", Map.class, standardInput);

        assertEquals("From Stdin", body.get("name"));
    }

    @Test
    void testReadCredentialBodyRefusesLiteralJson() {
        CliException cliException = assertThrows(
            CliException.class,
            () -> EmbeddedSupport.readCredentialBody("{\"apiKey\":\"sk_live_x\"}", Map.class, EMPTY_INPUT));

        assertFalse(cliException.getMessage()
            .contains("sk_live_x"));
    }

    @Test
    void testInvalidJsonNamesThePositionWithoutEchoingTheValue() {
        CliException cliException = assertThrows(
            CliException.class, () -> EmbeddedSupport.readBody("{\"apiKey\": sk_live_x}", Map.class, EMPTY_INPUT));

        assertEquals("Invalid --data JSON at line 1, column 12.", cliException.getMessage());
    }

    @Test
    void testAMissingFileIsReportedAsAFileError() {
        Path missingFile = tempDir.resolve("missing.json");

        CliException cliException = assertThrows(
            CliException.class, () -> EmbeddedSupport.readBody("@" + missingFile, Map.class, EMPTY_INPUT));

        assertEquals("Could not read the --data file " + missingFile + ".", cliException.getMessage());
    }

    @Test
    void testNullDataIsRefused() {
        CliException cliException = assertThrows(
            CliException.class, () -> EmbeddedSupport.readBody("null", Map.class, EMPTY_INPUT));

        assertEquals(1, cliException.exitCode());
        assertEquals("Invalid --data JSON: it is empty.", cliException.getMessage());
    }

    @Test
    void testAnUnknownFieldIsNamedWithoutEchoingTheValue() {
        CliException cliException = assertThrows(
            CliException.class,
            () -> EmbeddedSupport.readBody(
                "{\"connection\": {\"parameters\": {}, \"apiKey\": \"sk_live_x\"}}",
                CreateFrontendIntegrationInstanceRequestModel.class, EMPTY_INPUT));

        assertEquals("Invalid --data: unknown field 'connection.apiKey'.", cliException.getMessage());
        assertFalse(cliException.getMessage()
            .contains("sk_live_x"));
    }

    @Test
    void testAFieldOfTheWrongTypeIsNamedWithoutEchoingTheValue() {
        CliException cliException = assertThrows(
            CliException.class,
            () -> EmbeddedSupport.readBody(
                "{\"connection\": \"sk_live_x\"}", CreateFrontendIntegrationInstanceRequestModel.class, EMPTY_INPUT));

        assertEquals("Invalid --data: field 'connection' does not have the expected type.", cliException.getMessage());
    }

    @Test
    void testRequiredRefusesAnEmptyReply() {
        CliException cliException = assertThrows(
            CliException.class, () -> EmbeddedSupport.required(null, "the deployed project"));

        assertEquals(1, cliException.exitCode());
        assertEquals("ByteChef returned an empty response for the deployed project.", cliException.getMessage());
    }

    @Test
    void testEveryClientHasAConnectTimeout() {
        CliConfig config = new CliConfig("http://127.0.0.1:1", "btc_x", Environment.PRODUCTION, null);
        com.bytechef.cli.client.embeddedconfiguration.ApiClient configurationApiClient =
            EmbeddedConfigurationClientFactory.apiClient(config);
        com.bytechef.cli.client.embeddedexecution.ApiClient executionApiClient =
            EmbeddedExecutionClientFactory.apiClient(config);

        assertEquals(Duration.ofSeconds(10), configurationApiClient.getConnectTimeout());
        assertEquals(Duration.ofSeconds(10), executionApiClient.getConnectTimeout());
    }
}
