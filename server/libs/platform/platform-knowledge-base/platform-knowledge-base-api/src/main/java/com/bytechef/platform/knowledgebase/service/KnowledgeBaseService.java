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

package com.bytechef.platform.knowledgebase.service;

import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import java.util.List;
import java.util.Optional;

public interface KnowledgeBaseService {

    /**
     * Creates a new KnowledgeBase instance and persists it.
     *
     * @param knowledgeBase the KnowledgeBase object to be created
     * @return the newly created KnowledgeBase object with its generated attributes populated
     */
    KnowledgeBase createKnowledgeBase(KnowledgeBase knowledgeBase);

    /**
     * Deletes the knowledge base identified by the specified ID.
     *
     * @param id the unique identifier of the knowledge base to be deleted
     */
    void deleteKnowledgeBase(Long id);

    /**
     * Retrieves the knowledge base associated with the specified unique identifier.
     *
     * @param id the unique identifier of the knowledge base to retrieve
     * @return the KnowledgeBase object associated with the given ID
     * @throws RuntimeException if no knowledge base exists with the given ID
     */
    KnowledgeBase getKnowledgeBase(Long id);

    /**
     * Retrieves the knowledge base with the given name in a workspace and environment.
     */
    Optional<KnowledgeBase> fetchKnowledgeBase(long workspaceId, String name, int environment);

    /**
     * Retrieves a list of all available knowledge bases.
     *
     * @return a list of {@code KnowledgeBase} objects representing the knowledge bases.
     */
    List<KnowledgeBase> getKnowledgeBases();

    /**
     * Retrieves a list of knowledge bases for the specified environment.
     *
     * @param environment the environment ordinal to filter by
     * @return a list of {@code KnowledgeBase} objects in the given environment
     */
    List<KnowledgeBase> getKnowledgeBases(int environment);

    /**
     * Retrieves the knowledge bases of a workspace in the given environment.
     */
    List<KnowledgeBase> getKnowledgeBases(long workspaceId, int environment);

    /**
     * Retrieves the knowledge bases with the given name in the given environment, across all workspaces.
     */
    List<KnowledgeBase> getKnowledgeBases(String name, int environment);

    /**
     * Updates an existing KnowledgeBase identified by the given ID with the provided new values.
     *
     * @param id            the unique identifier of the KnowledgeBase to update
     * @param knowledgeBase the KnowledgeBase object containing the updated values
     * @return the updated KnowledgeBase object after persisting the changes
     */
    KnowledgeBase updateKnowledgeBase(Long id, KnowledgeBase knowledgeBase);

    List<KnowledgeBase> getKnowledgeBases(List<Long> ids);

    void updateKnowledgeBaseTagIds(long id, List<Long> tagIds);
}
