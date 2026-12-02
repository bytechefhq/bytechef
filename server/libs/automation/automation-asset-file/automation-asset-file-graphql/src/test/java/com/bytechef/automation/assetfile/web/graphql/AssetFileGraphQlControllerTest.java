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
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.assetfile.config.AutomationAssetFileQuotaProperties;
import com.bytechef.automation.assetfile.config.AutomationAssetFileSharingProperties;
import com.bytechef.automation.assetfile.domain.AssetFile;
import com.bytechef.automation.assetfile.exception.AssetFileNotFoundException;
import com.bytechef.automation.assetfile.service.AssetFileFacade;
import com.bytechef.platform.tag.domain.Tag;
import com.bytechef.platform.tag.service.TagService;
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

    @Mock
    private TagService tagService;

    private AssetFileGraphQlController assetFileGraphQlController;

    @BeforeEach
    void setUp() {
        AutomationAssetFileQuotaProperties quotaProperties = new AutomationAssetFileQuotaProperties(
            26_214_400L, 1_073_741_824L, 1_048_576L, 10);
        AutomationAssetFileSharingProperties sharingProperties = new AutomationAssetFileSharingProperties(true);

        assetFileGraphQlController = new AssetFileGraphQlController(
            quotaProperties, sharingProperties, tagService, assetFileFacade);
    }

    @Test
    void testAssetFileTagsReadsTheWorkspaceTagsThroughTheFacade() {
        Tag tag = new Tag();

        tag.setName("reviewed");

        when(assetFileFacade.getAssetFileTags(WORKSPACE_ID)).thenReturn(List.of(tag));

        assertThat(assetFileGraphQlController.assetFileTags(WORKSPACE_ID)).containsExactly(tag);
    }

    @Test
    void testUpdateAssetFileTagsDoesNotReadTheFileWhenTheFacadeDeniesTheTagWrite() {
        doThrow(new AssetFileNotFoundException("Asset file %d not found".formatted(ASSET_FILE_ID)))
            .when(assetFileFacade)
            .updateAssetFileTags(eq(ASSET_FILE_ID), anyList());

        assertThatExceptionOfType(AssetFileNotFoundException.class)
            .isThrownBy(() -> assetFileGraphQlController.updateAssetFileTags(
                new AssetFileGraphQlController.UpdateAssetFileTagsInput(
                    ASSET_FILE_ID, List.of(new AssetFileGraphQlController.TagInput(null, "confidential")))));

        verify(assetFileFacade, never()).findById(ASSET_FILE_ID);
    }

    @Test
    void testUpdateAssetFileTagsWritesTheTagsThroughTheFacade() {
        AssetFile assetFile = new AssetFile();

        assetFile.setId(ASSET_FILE_ID);

        when(assetFileFacade.findById(ASSET_FILE_ID)).thenReturn(assetFile);

        AssetFile updatedAssetFile = assetFileGraphQlController.updateAssetFileTags(
            new AssetFileGraphQlController.UpdateAssetFileTagsInput(
                ASSET_FILE_ID, List.of(new AssetFileGraphQlController.TagInput(3L, "reviewed"))));

        ArgumentCaptor<List<Tag>> tagsArgumentCaptor = ArgumentCaptor.captor();

        verify(assetFileFacade).updateAssetFileTags(eq(ASSET_FILE_ID), tagsArgumentCaptor.capture());

        assertThat(tagsArgumentCaptor.getValue())
            .extracting(Tag::getId, Tag::getName)
            .containsExactly(tuple(3L, "reviewed"));
        assertThat(updatedAssetFile).isSameAs(assetFile);
    }
}
