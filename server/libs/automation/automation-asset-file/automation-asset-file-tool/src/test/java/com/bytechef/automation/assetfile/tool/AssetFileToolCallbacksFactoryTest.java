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
import static org.mockito.Mockito.mock;

import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.tool.ToolCallback;

@ExtendWith(ObjectMapperSetupExtension.class)
class AssetFileToolCallbacksFactoryTest {

    private final AssetFileToolCallbacksFactory factory =
        new AssetFileToolCallbacksFactory(mock(AssetFileFacade.class), null);

    @Test
    void testReadToolCallbacks() {
        assertThat(toolNames(factory.readToolCallbacks()))
            .containsExactlyInAnyOrder("listAssetFiles", "getAssetFileContent");
    }

    @Test
    void testWriteToolCallbacks() {
        assertThat(toolNames(factory.writeToolCallbacks()))
            .containsExactlyInAnyOrder(
                "listAssetFiles", "getAssetFileContent", "createAssetFile", "createBinaryAssetFile",
                "updateAssetFileContent", "cloneAssetFile", "createAssetFileFromUrl");
    }

    @Test
    void testCreateBinaryAssetFileLeavesNewPresentationsToTheirOwnTool() {
        ToolCallback toolCallback = new CreateBinaryAssetFileToolCallback(mock(AssetFileFacade.class));

        assertThat(toolCallback.getToolDefinition()
            .description()).contains("use createPresentation instead when that tool is available")
                .contains("application/vnd.openxmlformats-officedocument.presentationml.presentation");
    }

    private static List<String> toolNames(List<ToolCallback> toolCallbacks) {
        return toolCallbacks.stream()
            .map(toolCallback -> toolCallback.getToolDefinition()
                .name())
            .toList();
    }
}
