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

package com.bytechef.component.ai.vectorstore.knowledgebase.util;

import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_DOCUMENT_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_ID;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.KNOWLEDGE_BASE_NAME;
import static com.bytechef.component.ai.vectorstore.knowledgebase.constant.KnowledgeBaseVectorStoreConstants.TAG_NAMES;
import static com.bytechef.component.definition.ComponentDsl.array;
import static com.bytechef.component.definition.ComponentDsl.integer;
import static com.bytechef.component.definition.ComponentDsl.option;
import static com.bytechef.component.definition.ComponentDsl.string;

import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ClusterElementDefinition;
import com.bytechef.component.definition.ComponentDsl.ModifiableArrayProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableIntegerProperty;
import com.bytechef.component.definition.ComponentDsl.ModifiableStringProperty;
import com.bytechef.component.definition.Context;
import com.bytechef.component.definition.Option;
import com.bytechef.component.definition.OptionsDataSource.BaseOptionsFunction;
import com.bytechef.component.definition.Parameters;
import com.bytechef.definition.BaseProperty.ResourceType;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocument;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBaseDocumentChunk;
import com.bytechef.platform.knowledgebase.facade.KnowledgeBaseDocumentChunkFacade;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentService;
import com.bytechef.platform.knowledgebase.service.KnowledgeBaseDocumentTagService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Shared option builders used by Knowledge Base actions and cluster elements.
 *
 * @author Ivica Cardic
 */
public final class KnowledgeBaseOptionsUtils {

    public static final String KNOWLEDGE_BASE_ID_DISPLAY_CONDITION =
        "getOrDefault(${%s}, '') != '' and getOrDefault(${%s}, '') == ''".formatted(
            KNOWLEDGE_BASE_ID, KNOWLEDGE_BASE_NAME);
    public static final String KNOWLEDGE_BASE_NAME_DISPLAY_CONDITION =
        "(getOrDefault(${%s}, '') == '' or getOrDefault(${%s}, '') != '')".formatted(
            KNOWLEDGE_BASE_ID, KNOWLEDGE_BASE_NAME);

    private KnowledgeBaseOptionsUtils() {
    }

    public static ModifiableStringProperty knowledgeBaseProperty(
        String description, BaseOptionsFunction optionsFunction) {

        return string(KNOWLEDGE_BASE_NAME)
            .label("Knowledge Base")
            .resourceReference(ResourceType.KNOWLEDGE_BASE)
            .description(description)
            .options(optionsFunction)
            .displayCondition(KNOWLEDGE_BASE_NAME_DISPLAY_CONDITION)
            .required(true);
    }

    public static ModifiableIntegerProperty legacyKnowledgeBaseIdProperty(BaseOptionsFunction optionsFunction) {
        return integer(KNOWLEDGE_BASE_ID)
            .label("Knowledge Base")
            .resourceReference(ResourceType.KNOWLEDGE_BASE_ID)
            .description("Deprecated. The id of the knowledge base, used by steps saved before the name was stored.")
            .options(optionsFunction)
            .displayCondition(KNOWLEDGE_BASE_ID_DISPLAY_CONDITION)
            .required(false);
    }

    public static ModifiableArrayProperty tagNamesProperty(
        BaseOptionsFunction optionsFunction, String knowledgeBasePropertyName) {

        return array(TAG_NAMES)
            .label("Tags")
            .description(
                "Filter results by tags. Documents with ANY of the selected tags will be returned (OR logic).")
            .items(string())
            .options(optionsFunction)
            .optionsLookupDependsOn(knowledgeBasePropertyName)
            .displayCondition(getDisplayCondition(knowledgeBasePropertyName))
            .required(false);
    }

    public static ModifiableIntegerProperty documentProperty(
        BaseOptionsFunction optionsFunction, String knowledgeBasePropertyName) {

        return integer(KNOWLEDGE_BASE_DOCUMENT_ID)
            .label("Document")
            .description("The document to update in the knowledge base.")
            .options(optionsFunction)
            .optionsLookupDependsOn(knowledgeBasePropertyName)
            .displayCondition(getDisplayCondition(knowledgeBasePropertyName))
            .required(false);
    }

    public static ClusterElementDefinition.OptionsFunction<Long> knowledgeBaseIdOptions(
        KnowledgeBaseResolver knowledgeBaseResolver) {

        return (
            inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
            context) -> buildKnowledgeBaseIdOptions(searchText, knowledgeBaseResolver, context);
    }

    public static ActionDefinition.OptionsFunction<Long> knowledgeBaseIdActionOptions(
        KnowledgeBaseResolver knowledgeBaseResolver) {

        return (
            inputParameters, connectionParameters, dependencyPaths, searchText,
            context) -> buildKnowledgeBaseIdOptions(searchText, knowledgeBaseResolver, context);
    }

    public static ClusterElementDefinition.OptionsFunction<String> knowledgeBaseOptions(
        KnowledgeBaseResolver knowledgeBaseResolver) {

        return (
            inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
            context) -> buildKnowledgeBaseOptions(searchText, knowledgeBaseResolver, context);
    }

    public static ActionDefinition.OptionsFunction<String> knowledgeBaseActionOptions(
        KnowledgeBaseResolver knowledgeBaseResolver) {

        return (
            inputParameters, connectionParameters, dependencyPaths, searchText,
            context) -> buildKnowledgeBaseOptions(searchText, knowledgeBaseResolver, context);
    }

    public static ClusterElementDefinition.OptionsFunction<String> tagOptions(
        KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService, KnowledgeBaseResolver knowledgeBaseResolver) {

        return (inputParameters, connectionParameters, lookupDependsOnPaths, searchText, context) -> buildTagOptions(
            inputParameters, searchText, knowledgeBaseDocumentTagService, knowledgeBaseResolver, context);
    }

    public static ActionDefinition.OptionsFunction<String> tagActionOptions(
        KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService, KnowledgeBaseResolver knowledgeBaseResolver) {

        return (inputParameters, connectionParameters, dependencyPaths, searchText, context) -> buildTagOptions(
            inputParameters, searchText, knowledgeBaseDocumentTagService, knowledgeBaseResolver, context);
    }

    public static ClusterElementDefinition.OptionsFunction<Long> documentOptions(
        KnowledgeBaseDocumentService knowledgeBaseDocumentService, KnowledgeBaseResolver knowledgeBaseResolver) {

        return (
            inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
            context) -> buildDocumentOptions(
                inputParameters, searchText, knowledgeBaseDocumentService, knowledgeBaseResolver, context);
    }

    public static ActionDefinition.OptionsFunction<Long> documentActionOptions(
        KnowledgeBaseDocumentService knowledgeBaseDocumentService, KnowledgeBaseResolver knowledgeBaseResolver) {

        return (inputParameters, connectionParameters, dependencyPaths, searchText, context) -> buildDocumentOptions(
            inputParameters, searchText, knowledgeBaseDocumentService, knowledgeBaseResolver, context);
    }

    public static ClusterElementDefinition.OptionsFunction<Long> documentChunkOptions(
        KnowledgeBaseDocumentChunkFacade knowledgeBaseDocumentChunkFacade) {

        return (
            inputParameters, connectionParameters, lookupDependsOnPaths, searchText,
            context) -> buildDocumentChunkOptions(inputParameters, knowledgeBaseDocumentChunkFacade);
    }

    public static ActionDefinition.OptionsFunction<Long> documentChunkActionOptions(
        KnowledgeBaseDocumentChunkFacade knowledgeBaseDocumentChunkFacade) {

        return (
            inputParameters, connectionParameters, dependencyPaths, searchText,
            context) -> buildDocumentChunkOptions(inputParameters, knowledgeBaseDocumentChunkFacade);
    }

    private static List<Option<String>> buildKnowledgeBaseOptions(
        String searchText, KnowledgeBaseResolver knowledgeBaseResolver, Context context) {

        List<Option<String>> options = new ArrayList<>();

        for (KnowledgeBase knowledgeBase : knowledgeBaseResolver.getDevelopmentKnowledgeBases(context)) {
            String name = knowledgeBase.getName();

            if (matchesSearchText(name, searchText)) {
                options.add(option(name, name));
            }
        }

        return options;
    }

    private static List<Option<Long>> buildKnowledgeBaseIdOptions(
        String searchText, KnowledgeBaseResolver knowledgeBaseResolver, Context context) {

        List<Option<Long>> options = new ArrayList<>();

        for (KnowledgeBase knowledgeBase : knowledgeBaseResolver.getDevelopmentKnowledgeBases(context)) {
            String name = knowledgeBase.getName();

            if (matchesSearchText(name, searchText)) {
                Long knowledgeBaseId = knowledgeBase.getId();

                options.add(option(name, knowledgeBaseId.longValue()));
            }
        }

        return options;
    }

    private static List<Option<String>> buildTagOptions(
        Parameters inputParameters, String searchText,
        KnowledgeBaseDocumentTagService knowledgeBaseDocumentTagService, KnowledgeBaseResolver knowledgeBaseResolver,
        Context context) {

        Optional<Long> knowledgeBaseId = knowledgeBaseResolver.fetchDevelopmentKnowledgeBaseId(
            inputParameters, context);

        List<String> tagNames = knowledgeBaseId.isEmpty()
            ? knowledgeBaseDocumentTagService.getAllTagNames()
            : knowledgeBaseDocumentTagService.getTagNamesByKnowledgeBaseId(knowledgeBaseId.get());

        List<Option<String>> options = new ArrayList<>();

        for (String tagName : tagNames) {
            if (matchesSearchText(tagName, searchText)) {
                options.add(option(tagName, tagName));
            }
        }

        return options;
    }

    private static List<Option<Long>> buildDocumentOptions(
        Parameters inputParameters, String searchText, KnowledgeBaseDocumentService knowledgeBaseDocumentService,
        KnowledgeBaseResolver knowledgeBaseResolver, Context context) {

        Optional<Long> knowledgeBaseId = knowledgeBaseResolver.fetchDevelopmentKnowledgeBaseId(
            inputParameters, context);

        if (knowledgeBaseId.isEmpty()) {
            return List.of();
        }

        List<Option<Long>> options = new ArrayList<>();

        List<KnowledgeBaseDocument> documents = knowledgeBaseDocumentService.getKnowledgeBaseDocuments(
            knowledgeBaseId.get());

        for (KnowledgeBaseDocument document : documents) {
            String name = document.getName();

            if (matchesSearchText(name, searchText)) {
                Long documentId = document.getId();

                options.add(option(name, documentId.longValue()));
            }
        }

        return options;
    }

    private static List<Option<Long>> buildDocumentChunkOptions(
        Parameters inputParameters, KnowledgeBaseDocumentChunkFacade knowledgeBaseDocumentChunkFacade) {

        Long knowledgeBaseDocumentId = inputParameters.getLong(KNOWLEDGE_BASE_DOCUMENT_ID);

        if (knowledgeBaseDocumentId == null) {
            return List.of();
        }

        List<Option<Long>> options = new ArrayList<>();

        List<KnowledgeBaseDocumentChunk> chunks =
            knowledgeBaseDocumentChunkFacade.getKnowledgeBaseDocumentChunksByDocumentId(knowledgeBaseDocumentId);

        for (int i = 0; i < chunks.size(); i++) {
            KnowledgeBaseDocumentChunk chunk = chunks.get(i);

            String textContent = chunk.getTextContent();

            String label = (textContent != null && !textContent.isBlank())
                ? (textContent.length() > 50 ? textContent.substring(0, 50) + "..." : textContent)
                : "Chunk #" + (i + 1);

            Long chunkId = chunk.getId();

            options.add(option(label, chunkId.longValue()));
        }

        return options;
    }

    private static String getDisplayCondition(String knowledgeBasePropertyName) {
        return KNOWLEDGE_BASE_ID.equals(knowledgeBasePropertyName)
            ? KNOWLEDGE_BASE_ID_DISPLAY_CONDITION : KNOWLEDGE_BASE_NAME_DISPLAY_CONDITION;
    }

    private static boolean matchesSearchText(String value, String searchText) {
        if (searchText == null) {
            return true;
        }

        return value.toLowerCase(Locale.ROOT)
            .contains(searchText.toLowerCase(Locale.ROOT));
    }
}
