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
import com.bytechef.automation.assetfile.tool.ListAssetFilesToolCallback.AssetFileSummary;
import com.bytechef.commons.util.JsonUtils;
import com.bytechef.platform.configuration.domain.Environment;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ListAssetFilesToolCallbackIntTest extends AbstractAssetFileToolIntTest {

    @Test
    void testCallListsTheFilesOfTheContextWorkspace() {
        AssetFile assetFile = assetFileFacade.createFromAi(
            workspaceId, Environment.DEVELOPMENT.ordinal(), "notes.md", "text/markdown", "some notes");

        createTextFile(otherWorkspaceId, Environment.DEVELOPMENT, "foreign.txt", "foreign");

        ListAssetFilesToolCallback toolCallback = new ListAssetFilesToolCallback(assetFileFacade);

        String result = toolCallback.call("{}", workspaceToolContext(workspaceId));

        AssetFileSummary[] summaries = JsonUtils.read(result, AssetFileSummary[].class);

        assertThat(summaries).singleElement()
            .satisfies(summary -> {
                assertThat(summary.id()).isEqualTo(assetFile.getId());
                assertThat(summary.name()).isEqualTo("notes.md");
                assertThat(summary.mimeType()).isEqualTo("text/markdown");
                assertThat(summary.sizeBytes()).isEqualTo(10L);
                assertThat(summary.createdDate()).isNotNull();
            });
    }

    @Test
    void testCallPrefersToolContextWorkspace() {
        createTextFile(workspaceId, Environment.DEVELOPMENT, "notes.md", "some notes");

        AssetFile otherWorkspaceAssetFile = createTextFile(
            otherWorkspaceId, Environment.DEVELOPMENT, "spec.md", "spec");

        ListAssetFilesToolCallback toolCallback = new ListAssetFilesToolCallback(assetFileFacade);

        String result = toolCallback.call("{}", workspaceToolContext(otherWorkspaceId));

        AssetFileSummary[] summaries = JsonUtils.read(result, AssetFileSummary[].class);

        assertThat(summaries).extracting(AssetFileSummary::id)
            .containsExactly(otherWorkspaceAssetFile.getId());
    }

    @Test
    void testCallReturnsErrorWhenWorkspaceContextMissing() {
        createTextFile(workspaceId, Environment.DEVELOPMENT, "notes.md", "some notes");

        ListAssetFilesToolCallback toolCallback = new ListAssetFilesToolCallback(assetFileFacade);

        String result = toolCallback.call("{}");

        assertThat(result).contains("error")
            .containsIgnoringCase("workspace context unavailable")
            .doesNotContain("notes.md");
    }
}
