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

package com.bytechef.automation.assetfile.web.graphql;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.facade.AssetFileFacade;
import com.bytechef.config.ApplicationProperties;
import com.bytechef.platform.tag.domain.Tag;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author Ivica Cardic
 */
@ExtendWith(MockitoExtension.class)
class AssetFileGraphQlControllerTest {

    private static final Long ASSET_FILE_ID = 42L;
    private static final Long WORKSPACE_ID = 7L;

    @Mock
    private AssetFileFacade assetFileFacade;

    private AssetFileGraphQlController assetFileGraphQlController;

    @BeforeEach
    void setUp() {
        assetFileGraphQlController = new AssetFileGraphQlController(
            new ApplicationProperties(), assetFileFacade);
    }

    @Test
    void testAssetFileTagsGoesThroughTheFacade() {
        Tag tag = new Tag();

        tag.setName("reviewed");

        when(assetFileFacade.getTags(WORKSPACE_ID)).thenReturn(List.of(tag));

        assertThat(assetFileGraphQlController.assetFileTags(WORKSPACE_ID)).containsExactly(tag);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testUpdateAssetFileTagsWritesTagsThroughTheFacade() {
        AssetFile assetFile = new AssetFile();

        assetFile.setId(ASSET_FILE_ID);

        when(assetFileFacade.updateTags(eq(ASSET_FILE_ID), anyList())).thenReturn(assetFile);

        AssetFile result = assetFileGraphQlController.updateAssetFileTags(
            new AssetFileGraphQlController.UpdateAssetFileTagsInput(
                ASSET_FILE_ID, List.of(new AssetFileGraphQlController.TagInput(null, "reviewed"))));

        ArgumentCaptor<List<Tag>> tagsCaptor = ArgumentCaptor.forClass(List.class);

        verify(assetFileFacade).updateTags(eq(ASSET_FILE_ID), tagsCaptor.capture());

        assertThat(result).isSameAs(assetFile);
        assertThat(tagsCaptor.getValue()).extracting(Tag::getName)
            .containsExactly("reviewed");
    }
}
