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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.knowledgebase.config.KnowledgeBaseIntTestConfiguration;
import com.bytechef.platform.knowledgebase.config.KnowledgeBaseIntTestConfigurationSharedMocks;
import com.bytechef.platform.knowledgebase.domain.KnowledgeBase;
import com.bytechef.platform.knowledgebase.repository.KnowledgeBaseRepository;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Integration tests for {@link KnowledgeBaseService}.
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = KnowledgeBaseIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@KnowledgeBaseIntTestConfigurationSharedMocks
class KnowledgeBaseServiceIntTest {

    private static final long OTHER_WORKSPACE_ID = 2L;
    private static final long WORKSPACE_ID = 1L;

    @Autowired
    private KnowledgeBaseService knowledgeBaseService;

    @Autowired
    private KnowledgeBaseRepository knowledgeBaseRepository;

    @BeforeEach
    public void beforeEach() {
        knowledgeBaseRepository.deleteAll();
    }

    @AfterEach
    public void afterEach() {
        knowledgeBaseRepository.deleteAll();
    }

    @Test
    void testCreateKnowledgeBase() {
        KnowledgeBase knowledgeBase = createKnowledgeBase("Test KnowledgeBase");

        KnowledgeBase savedKnowledgeBase = knowledgeBaseService.createKnowledgeBase(knowledgeBase);

        assertThat(savedKnowledgeBase.getId()).isNotNull();
        assertThat(savedKnowledgeBase.getName()).isEqualTo("Test KnowledgeBase");
        assertThat(savedKnowledgeBase.getCreatedDate()).isNotNull();
    }

    @Test
    void testGetKnowledgeBase() {
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("Test KnowledgeBase"));

        KnowledgeBase retrievedKnowledgeBase = knowledgeBaseService.getKnowledgeBase(knowledgeBase.getId());

        assertThat(retrievedKnowledgeBase).isNotNull();
        assertThat(retrievedKnowledgeBase.getId()).isEqualTo(knowledgeBase.getId());
        assertThat(retrievedKnowledgeBase.getName()).isEqualTo("Test KnowledgeBase");
    }

    @Test
    void testGetKnowledgeBaseNotFound() {
        assertThatThrownBy(() -> knowledgeBaseService.getKnowledgeBase(Long.MAX_VALUE))
            .isInstanceOf(NoSuchElementException.class)
            .hasMessage("Knowledge base " + Long.MAX_VALUE + " not found");
    }

    @Test
    void testGetKnowledgeBasesById() {
        KnowledgeBase firstKnowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 1"));

        knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 2"));

        KnowledgeBase thirdKnowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 3"));

        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases(
            List.of(firstKnowledgeBase.getId(), thirdKnowledgeBase.getId()));

        assertThat(knowledgeBases)
            .extracting(KnowledgeBase::getName)
            .containsExactlyInAnyOrder("KnowledgeBase 1", "KnowledgeBase 3");
    }

    @Test
    void testUpdateKnowledgeBaseTagIdsOfAMissingKnowledgeBaseFails() {
        assertThatThrownBy(() -> knowledgeBaseService.updateKnowledgeBaseTagIds(Long.MAX_VALUE, List.of()))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testUpdateKnowledgeBaseTagIdsWithNoTagIdsClearsTheTags() {
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 1"));

        knowledgeBaseService.updateKnowledgeBaseTagIds(knowledgeBase.getId(), List.of());

        KnowledgeBase updatedKnowledgeBase = knowledgeBaseService.getKnowledgeBase(knowledgeBase.getId());

        assertThat(updatedKnowledgeBase.getTagIds()).isEmpty();
    }

    @Test
    void testGetKnowledgeBases() {
        knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 1"));
        knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 2"));
        knowledgeBaseRepository.save(createKnowledgeBase("KnowledgeBase 3"));

        List<KnowledgeBase> knowledgeBases = knowledgeBaseService.getKnowledgeBases();

        assertThat(knowledgeBases).hasSize(3);
    }

    @Test
    void testUpdateKnowledgeBase() {
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("Original Name"));

        KnowledgeBase updateData = new KnowledgeBase();

        updateData.setName("Updated Name");
        updateData.setDescription("Updated Description");
        updateData.setMaxChunkSize(1000);
        updateData.setMinChunkSizeChars(100);
        updateData.setOverlap(50);

        KnowledgeBase updatedKnowledgeBase =
            knowledgeBaseService.updateKnowledgeBase(knowledgeBase.getId(), updateData);

        assertThat(updatedKnowledgeBase.getId()).isEqualTo(knowledgeBase.getId());
        assertThat(updatedKnowledgeBase.getName()).isEqualTo("Updated Name");
        assertThat(updatedKnowledgeBase.getDescription()).isEqualTo("Updated Description");
        assertThat(updatedKnowledgeBase.getMaxChunkSize()).isEqualTo(1000);
        assertThat(updatedKnowledgeBase.getMinChunkSizeChars()).isEqualTo(100);
        assertThat(updatedKnowledgeBase.getOverlap()).isEqualTo(50);
    }

    @Test
    void testDeleteKnowledgeBase() {
        KnowledgeBase knowledgeBase = knowledgeBaseRepository.save(createKnowledgeBase("Test KnowledgeBase"));

        assertThat(knowledgeBaseRepository.findById(knowledgeBase.getId())).isPresent();

        knowledgeBaseService.deleteKnowledgeBase(knowledgeBase.getId());

        assertThat(knowledgeBaseRepository.findById(knowledgeBase.getId())).isNotPresent();
    }

    @Test
    void testCreateKnowledgeBaseWithAllFields() {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setName("Full KnowledgeBase");
        knowledgeBase.setDescription("A comprehensive knowledge base");
        knowledgeBase.setMaxChunkSize(2048);
        knowledgeBase.setMinChunkSizeChars(256);
        knowledgeBase.setOverlap(128);

        KnowledgeBase savedKnowledgeBase = knowledgeBaseService.createKnowledgeBase(knowledgeBase);

        assertThat(savedKnowledgeBase.getId()).isNotNull();
        assertThat(savedKnowledgeBase.getName()).isEqualTo("Full KnowledgeBase");
        assertThat(savedKnowledgeBase.getDescription()).isEqualTo("A comprehensive knowledge base");
        assertThat(savedKnowledgeBase.getMaxChunkSize()).isEqualTo(2048);
        assertThat(savedKnowledgeBase.getMinChunkSizeChars()).isEqualTo(256);
        assertThat(savedKnowledgeBase.getOverlap()).isEqualTo(128);
    }

    @Test
    void testCreateKnowledgeBaseWithSameNameInAnotherEnvironment() {
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.DEVELOPMENT));

        KnowledgeBase productionKnowledgeBase =
            knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.PRODUCTION));

        assertThat(productionKnowledgeBase.getId()).isNotNull();
        assertThat(productionKnowledgeBase.getEnvironment()).isEqualTo(Environment.PRODUCTION);
    }

    @Test
    void testCreateKnowledgeBaseWithDuplicateNameInSameEnvironment() {
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.DEVELOPMENT));

        KnowledgeBase duplicateKnowledgeBase = createKnowledgeBase("support-docs", Environment.DEVELOPMENT);

        assertThatThrownBy(() -> knowledgeBaseService.createKnowledgeBase(duplicateKnowledgeBase))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void testCreateKnowledgeBaseWithSameNameInAnotherWorkspace() {
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.DEVELOPMENT));

        KnowledgeBase otherWorkspaceKnowledgeBase = knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.DEVELOPMENT, OTHER_WORKSPACE_ID));

        assertThat(otherWorkspaceKnowledgeBase.getId()).isNotNull();
        assertThat(otherWorkspaceKnowledgeBase.getWorkspaceId()).isEqualTo(OTHER_WORKSPACE_ID);
    }

    @Test
    void testFetchKnowledgeBaseMatchesWorkspaceNameAndEnvironment() {
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.DEVELOPMENT));
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("other-docs", Environment.PRODUCTION));
        knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.PRODUCTION, OTHER_WORKSPACE_ID));

        KnowledgeBase productionKnowledgeBase = knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.PRODUCTION));

        assertThat(
            knowledgeBaseService.fetchKnowledgeBase(WORKSPACE_ID, "support-docs", Environment.PRODUCTION.ordinal()))
                .map(KnowledgeBase::getId)
                .contains(productionKnowledgeBase.getId());
        assertThat(
            knowledgeBaseService.fetchKnowledgeBase(WORKSPACE_ID, "support-docs", Environment.STAGING.ordinal()))
                .isEmpty();
        assertThat(
            knowledgeBaseService.fetchKnowledgeBase(WORKSPACE_ID, "Support-Docs", Environment.PRODUCTION.ordinal()))
                .isEmpty();
    }

    @Test
    void testGetKnowledgeBasesByWorkspaceAndEnvironment() {
        KnowledgeBase knowledgeBase = knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.DEVELOPMENT));

        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.PRODUCTION));
        knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("other-docs", Environment.DEVELOPMENT, OTHER_WORKSPACE_ID));

        assertThat(knowledgeBaseService.getKnowledgeBases(WORKSPACE_ID, Environment.DEVELOPMENT.ordinal()))
            .extracting(KnowledgeBase::getId)
            .containsExactly(knowledgeBase.getId());
    }

    @Test
    void testGetKnowledgeBasesByNameSpansWorkspaces() {
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.DEVELOPMENT));
        knowledgeBaseService.createKnowledgeBase(createKnowledgeBase("support-docs", Environment.PRODUCTION));
        knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.DEVELOPMENT, OTHER_WORKSPACE_ID));

        assertThat(knowledgeBaseService.getKnowledgeBases("support-docs", Environment.DEVELOPMENT.ordinal()))
            .extracting(KnowledgeBase::getWorkspaceId)
            .containsExactlyInAnyOrder(WORKSPACE_ID, OTHER_WORKSPACE_ID);
    }

    @Test
    void testUpdateKnowledgeBaseKeepsTheWorkspace() {
        KnowledgeBase knowledgeBase = knowledgeBaseService.createKnowledgeBase(
            createKnowledgeBase("support-docs", Environment.DEVELOPMENT));

        KnowledgeBase renamedKnowledgeBase = new KnowledgeBase();

        renamedKnowledgeBase.setName("renamed-docs");

        knowledgeBaseService.updateKnowledgeBase(knowledgeBase.getId(), renamedKnowledgeBase);

        KnowledgeBase updatedKnowledgeBase = knowledgeBaseService.getKnowledgeBase(knowledgeBase.getId());

        assertThat(updatedKnowledgeBase.getName()).isEqualTo("renamed-docs");
        assertThat(updatedKnowledgeBase.getWorkspaceId()).isEqualTo(WORKSPACE_ID);
    }

    private KnowledgeBase createKnowledgeBase(String name, Environment environment, long workspaceId) {
        KnowledgeBase knowledgeBase = createKnowledgeBase(name, environment);

        knowledgeBase.setWorkspaceId(workspaceId);

        return knowledgeBase;
    }

    private KnowledgeBase createKnowledgeBase(String name, Environment environment) {
        KnowledgeBase knowledgeBase = createKnowledgeBase(name);

        knowledgeBase.setEnvironment(environment);

        return knowledgeBase;
    }

    private KnowledgeBase createKnowledgeBase(String name) {
        KnowledgeBase knowledgeBase = new KnowledgeBase();

        knowledgeBase.setName(name);
        knowledgeBase.setWorkspaceId(WORKSPACE_ID);

        return knowledgeBase;
    }
}
