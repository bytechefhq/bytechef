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

package com.bytechef.automation.assetfile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
class AssetFileTagServiceIntTest extends AbstractAssetFileIntTest {

    @Autowired
    private AssetFileTagService assetFileTagService;

    @Autowired
    private TagService tagService;

    @Test
    void testUpdateTagsAssignsExistingAndNewlySavedTags() {
        AssetFile assetFile = createFile(workspaceId, "spec.md", "spec");

        List<Tag> savedTags = tagService.save(List.of(new Tag("existing")));

        Tag existingTag = savedTags.getFirst();

        assetFileTagService.updateTags(assetFile.getId(), List.of(existingTag, new Tag("new")));

        AssetFile stored = fetchAssetFile(assetFile.getId());

        List<Long> tagIds = stored.getTagIds();

        assertThat(tagIds).hasSize(2)
            .contains(existingTag.getId());
        assertThat(tagService.getTags(tagIds)).extracting(Tag::getName)
            .containsExactlyInAnyOrder("existing", "new");
    }

    @Test
    void testUpdateTagsWithAnEmptyListClearsTheTags() {
        AssetFile assetFile = createFile(workspaceId, "spec.md", "spec");

        assetFileTagService.updateTags(assetFile.getId(), List.of(new Tag("temporary")));
        assetFileTagService.updateTags(assetFile.getId(), List.of());

        AssetFile stored = fetchAssetFile(assetFile.getId());

        assertThat(stored.getTagIds()).isEmpty();
    }

    @Test
    void testUpdateTagsThrowsWhenAssetFileMissing() {
        assertThatThrownBy(() -> assetFileTagService.updateTags(Long.MAX_VALUE, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testGetAllTagsScopesToWorkspace() {
        AssetFile own = createFile(workspaceId, "own.md", "own");
        AssetFile foreign = createFile(otherWorkspaceId, "foreign.md", "foreign");

        assetFileTagService.updateTags(own.getId(), List.of(new Tag("a"), new Tag("b")));
        assetFileTagService.updateTags(foreign.getId(), List.of(new Tag("c")));

        List<Tag> tags = assetFileTagService.getAllTags(workspaceId);

        assertThat(tags).extracting(Tag::getName)
            .containsExactlyInAnyOrder("a", "b");
    }
}
