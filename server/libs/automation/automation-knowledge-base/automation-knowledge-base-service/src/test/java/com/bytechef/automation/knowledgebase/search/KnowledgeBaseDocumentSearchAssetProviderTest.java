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

package com.bytechef.automation.knowledgebase.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.automation.knowledgebase.domain.WorkspaceKnowledgeBase;
import com.bytechef.automation.knowledgebase.service.WorkspaceKnowledgeBaseService;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseService;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class KnowledgeBaseDocumentSearchAssetProviderTest {

    private final KnowledgeBaseDocumentService knowledgeBaseDocumentService = mock(KnowledgeBaseDocumentService.class);
    private final KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
    private final WorkspaceKnowledgeBaseService workspaceKnowledgeBaseService =
        mock(WorkspaceKnowledgeBaseService.class);
    private final KnowledgeBaseDocumentSearchAssetProvider knowledgeBaseDocumentSearchAssetProvider =
        new KnowledgeBaseDocumentSearchAssetProvider(
            knowledgeBaseDocumentService, knowledgeBaseService, workspaceKnowledgeBaseService);

    @BeforeEach
    void beforeEach() {
        WorkspaceKnowledgeBase developmentWorkspaceKnowledgeBase = mock(WorkspaceKnowledgeBase.class);
        WorkspaceKnowledgeBase productionWorkspaceKnowledgeBase = mock(WorkspaceKnowledgeBase.class);

        when(developmentWorkspaceKnowledgeBase.getKnowledgeBaseId()).thenReturn(1L);
        when(productionWorkspaceKnowledgeBase.getKnowledgeBaseId()).thenReturn(2L);
        when(workspaceKnowledgeBaseService.getWorkspaceKnowledgeBases(10L)).thenReturn(
            List.of(developmentWorkspaceKnowledgeBase, productionWorkspaceKnowledgeBase));

        List<KnowledgeBase> knowledgeBases = List.of(createKnowledgeBase(1L, 0L), createKnowledgeBase(2L, 2L));

        when(knowledgeBaseService.getKnowledgeBases()).thenReturn(knowledgeBases);

        List<KnowledgeBaseDocument> developmentDocuments = List.of(createDocument(11L, "Guide draft"));
        List<KnowledgeBaseDocument> productionDocuments = List.of(createDocument(21L, "Guide"));

        when(knowledgeBaseDocumentService.getKnowledgeBaseDocuments(1L)).thenReturn(developmentDocuments);
        when(knowledgeBaseDocumentService.getKnowledgeBaseDocuments(2L)).thenReturn(productionDocuments);
    }

    @Test
    void testReturnsDocumentsOfEveryEnvironmentWithoutEnvironment() {
        List<KnowledgeBaseDocumentSearchResult> results = knowledgeBaseDocumentSearchAssetProvider.search(
            "guide", 10, Set.of(10L));

        assertThat(results).extracting(KnowledgeBaseDocumentSearchResult::id)
            .containsExactlyInAnyOrder(11L, 21L);
    }

    @Test
    void testReturnsOnlyDocumentsOfKnowledgeBasesInTheEnvironment() {
        List<KnowledgeBaseDocumentSearchResult> results = knowledgeBaseDocumentSearchAssetProvider.search(
            "guide", 10, Set.of(10L), 2L);

        assertThat(results).extracting(KnowledgeBaseDocumentSearchResult::id)
            .containsExactly(21L);
    }

    private static KnowledgeBaseDocument createDocument(long id, String name) {
        KnowledgeBaseDocument knowledgeBaseDocument = mock(KnowledgeBaseDocument.class);

        when(knowledgeBaseDocument.getId()).thenReturn(id);
        when(knowledgeBaseDocument.getName()).thenReturn(name);

        return knowledgeBaseDocument;
    }

    private static KnowledgeBase createKnowledgeBase(long id, long environmentId) {
        KnowledgeBase knowledgeBase = mock(KnowledgeBase.class);

        when(knowledgeBase.getEnvironmentId()).thenReturn(environmentId);
        when(knowledgeBase.getId()).thenReturn(id);

        return knowledgeBase;
    }
}
