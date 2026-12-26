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

package com.bytechef.automation.assetfile.facade;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.domain.AssetFileVersion;
import com.bytechef.platform.tag.domain.Tag;
import java.io.InputStream;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface AssetFileFacade {

    AssetFile createFromUpload(
        Long workspaceId, int environment, String filename, String contentType, InputStream data);

    AssetFile createFromAi(
        Long workspaceId, int environment, String filename, String contentType, String content);

    AssetFile createBinaryFromAi(
        Long workspaceId, int environment, String filename, String contentType, byte[] data);

    void delete(Long id);

    long getMaxFileSizeBytes();

    InputStream downloadContent(Long id);

    InputStream downloadVersionContent(Long id, Long versionId);

    List<AssetFile> findAllByWorkspaceIdAndEnvironment(Long workspaceId, int environment, List<Long> tagIds);

    AssetFile findById(Long id);

    AssetFile findByIdInWorkspace(Long id, Long workspaceId);

    void recordStreamFailure(String reason);

    AssetFile rename(Long id, String newName);

    AssetFile updateDescription(Long id, @Nullable String description);

    List<Tag> getAssetFileTags(AssetFile assetFile);

    List<Tag> getTags(Long workspaceId);

    List<AssetFileVersion> getVersions(Long id);

    AssetFile restoreVersion(Long id, Long versionId);

    String enablePublicLink(Long id);

    void disablePublicLink(Long id);

    AssetFile updateContent(Long id, String contentType, InputStream data);

    AssetFile updateTags(Long id, List<Tag> tags);

    AssetFile cloneToEnvironment(Long id, Long workspaceId, int targetEnvironmentId, @Nullable String newName);
}
