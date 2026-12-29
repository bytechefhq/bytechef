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

package com.bytechef.automation.assetfile.tool;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.tool.GetAssetFileContentToolCallback.GetAssetFileContentOutput;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @author Ivica Cardic
 */
class GetAssetFileContentToolCallbackIntTest extends AbstractAssetFileToolIntTest {

    @Test
    void testCallReturnsTheStoredContent() {
        AssetFile assetFile = assetFileFacade.createFromAi(
            workspaceId, Environment.DEVELOPMENT.ordinal(), "spec.md", "text/markdown", "hello world");

        GetAssetFileContentToolCallback toolCallback = new GetAssetFileContentToolCallback(assetFileFacade);

        String result = toolCallback.call(
            "{\"id\":%d}".formatted(assetFile.getId()), workspaceToolContext(workspaceId));

        GetAssetFileContentOutput output = JsonUtils.read(result, GetAssetFileContentOutput.class);

        assertThat(output.id()).isEqualTo(assetFile.getId());
        assertThat(output.name()).isEqualTo("spec.md");
        assertThat(output.mimeType()).isEqualTo("text/markdown");
        assertThat(output.content()).isEqualTo("hello world");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
        script.py   | #!/usr/bin/env python
        page.html   | <html xmlns="http://www.w3.org/1999/xhtml"><head><title>T</title></head><body>Hi</body></html>
        mail.txt    | From: bob@acme.io
        data.json   | {"key": 1}
        orders.csv  | id,name
        config.yaml | key: value
        """)
    void testCallReadsUploadedTextFiles(String name, String content) {
        AssetFile assetFile = assetFileFacade.createFromUpload(
            workspaceId, Environment.DEVELOPMENT.ordinal(), name, "application/octet-stream",
            new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8)));

        GetAssetFileContentToolCallback toolCallback = new GetAssetFileContentToolCallback(assetFileFacade);

        String result = toolCallback.call(
            "{\"id\":%d}".formatted(assetFile.getId()), workspaceToolContext(workspaceId));

        assertThat(result).doesNotContain("\"error\"");
        assertThat(JsonUtils.read(result, GetAssetFileContentOutput.class)
            .content()).isEqualTo(content);
    }

    @Test
    void testCallReturnsErrorWhenNoWorkspaceContext() {
        AssetFile assetFile = createTextFile(workspaceId, Environment.DEVELOPMENT, "spec.md", "hello world");

        GetAssetFileContentToolCallback toolCallback = new GetAssetFileContentToolCallback(assetFileFacade);

        String result = toolCallback.call("{\"id\":%d}".formatted(assetFile.getId()));

        assertThat(result).contains("\"error\"")
            .contains("workspace context")
            .doesNotContain("hello world");
    }

    @Test
    void testCallReturnsErrorWhenFileBelongsToDifferentWorkspace() {
        AssetFile assetFile = createTextFile(otherWorkspaceId, Environment.DEVELOPMENT, "spec.md", "hello world");

        GetAssetFileContentToolCallback toolCallback = new GetAssetFileContentToolCallback(assetFileFacade);

        String result = toolCallback.call(
            "{\"id\":%d}".formatted(assetFile.getId()), workspaceToolContext(workspaceId));

        assertThat(result).contains("\"error\"")
            .contains("Asset file %d not found in workspace %d".formatted(assetFile.getId(), workspaceId))
            .doesNotContain("hello world");
    }
}
