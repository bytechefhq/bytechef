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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.automation.ai.tool.AutomationToolInvocationContext;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class UpdateAssetFileContentToolCallbackTest {

    private static final long ASSET_FILE_ID = 5L;
    private static final String TOOL_INPUT = "{\"assetFileId\":5,\"content\":\"changed\"}";
    private static final long WORKSPACE_ID = 7L;

    private final AssetFileFacade assetFileFacade = mock(AssetFileFacade.class);
    private final AssetFileToolChangeGuard firstGuard = mock(AssetFileToolChangeGuard.class);
    private final AssetFileToolChangeGuard secondGuard = mock(AssetFileToolChangeGuard.class);

    @BeforeEach
    void beforeEach() {
        AssetFile assetFile = new AssetFile();

        assetFile.setEnvironment(Environment.DEVELOPMENT);
        assetFile.setId(ASSET_FILE_ID);
        assetFile.setMimeType("text/plain");
        assetFile.setName("notes.txt");

        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID)).thenReturn(assetFile);
        when(assetFileFacade.updateContent(any(), any(), any())).thenReturn(assetFile);
        when(firstGuard.fetchRefusal(anyLong())).thenReturn(Optional.empty());
        when(secondGuard.fetchRefusal(anyLong())).thenReturn(Optional.empty());
    }

    @Test
    void testARefusedFileIsNotWritten() {
        when(secondGuard.fetchRefusal(ASSET_FILE_ID)).thenReturn(Optional.of("Use another tool"));

        assertThat(call(Map.of("first", firstGuard, "second", secondGuard)))
            .isEqualTo("{\"error\":\"Use another tool\"}");

        verify(assetFileFacade, never()).updateContent(any(), any(), any());
    }

    @Test
    void testAFailedLookupRefusesTheFile() {
        when(firstGuard.fetchRefusal(ASSET_FILE_ID)).thenThrow(new IllegalStateException("secret detail"));

        assertThat(call(Map.of("first", firstGuard)))
            .isEqualTo("{\"error\":\"updateAssetFileContent failed (IllegalStateException)\"}");

        verify(assetFileFacade, never()).updateContent(any(), any(), any());
    }

    @Test
    void testAFileThatThePersonCannotReadIsNotLookedUp() {
        when(assetFileFacade.findByIdInWorkspace(ASSET_FILE_ID, WORKSPACE_ID))
            .thenThrow(new AssetFileNotFoundException("missing"));

        assertThat(call(Map.of("first", firstGuard))).contains("File 5 not found in the current workspace.");

        verifyNoInteractions(firstGuard);
    }

    @Test
    void testAnyOtherFileIsWritten() {
        assertThat(call(Map.of("first", firstGuard, "second", secondGuard))).doesNotContain("error");
        assertThat(call(Map.of())).doesNotContain("error");

        verify(assetFileFacade, times(2)).updateContent(eq(ASSET_FILE_ID), eq("text/plain"), any());
    }

    private String call(Map<String, Object> guards) {
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory(guards);

        AssetFileToolCallbacksFactory assetFileToolCallbacksFactory = new AssetFileToolCallbacksFactory(
            assetFileFacade, null, beanFactory.getBeanProvider(AssetFileToolChangeGuard.class));

        ToolCallback updateToolCallback = assetFileToolCallbacksFactory.writeToolCallbacks()
            .stream()
            .filter(toolCallback -> toolCallback instanceof UpdateAssetFileContentToolCallback)
            .findFirst()
            .orElseThrow();

        ToolContext toolContext = new ToolContext(
            Map.of(
                AutomationToolInvocationContext.TOOL_CONTEXT_WORKSPACE_ID_KEY, WORKSPACE_ID,
                AutomationToolInvocationContext.TOOL_CONTEXT_ENVIRONMENT_ID_KEY,
                (long) Environment.DEVELOPMENT.ordinal()));

        return updateToolCallback.call(TOOL_INPUT, toolContext);
    }
}
