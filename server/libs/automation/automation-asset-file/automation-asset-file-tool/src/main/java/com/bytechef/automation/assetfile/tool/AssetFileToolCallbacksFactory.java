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

import com.bytechef.ai.tool.artifact.ToolArtifactRecorder;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.automation.assetfile.facade.AssetFileToolChangeGuard;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;

/**
 * @author Ivica Cardic
 */
public class AssetFileToolCallbacksFactory {

    private final AssetFileFacade assetFileFacade;
    private final @Nullable ToolArtifactRecorder artifactRecorder;
    private final ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AssetFileToolCallbacksFactory(
        AssetFileFacade assetFileFacade, @Nullable ToolArtifactRecorder artifactRecorder,
        ObjectProvider<AssetFileToolChangeGuard> assetFileToolChangeGuardProvider) {

        this.assetFileFacade = assetFileFacade;
        this.artifactRecorder = artifactRecorder;
        this.assetFileToolChangeGuardProvider = assetFileToolChangeGuardProvider;
    }

    public List<ToolCallback> readToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>();

        toolCallbacks.add(new ListAssetFilesToolCallback(assetFileFacade));
        toolCallbacks.add(new GetAssetFileContentToolCallback(assetFileFacade));

        return toolCallbacks;
    }

    public List<ToolCallback> writeToolCallbacks() {
        List<ToolCallback> toolCallbacks = new ArrayList<>(readToolCallbacks());

        toolCallbacks.add(new CreateAssetFileToolCallback(assetFileFacade, artifactRecorder));
        toolCallbacks.add(new CreateBinaryAssetFileToolCallback(assetFileFacade, artifactRecorder));
        toolCallbacks.add(
            new UpdateAssetFileContentToolCallback(
                assetFileFacade, artifactRecorder, assetFileToolChangeGuardProvider));
        toolCallbacks.add(new CloneAssetFileToolCallback(assetFileFacade));
        toolCallbacks.add(new CreateAssetFileFromUrlToolCallback(assetFileFacade, artifactRecorder));

        return toolCallbacks;
    }
}
