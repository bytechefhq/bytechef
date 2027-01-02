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

package com.bytechef.platform.ai.skill.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doReturn;

import com.bytechef.platform.ai.skill.config.AiSkillIntTestConfiguration;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.facade.AiSkillVersionFacade.RestoreResult;
import com.bytechef.platform.ai.skill.repository.AiSkillRepository;
import com.bytechef.platform.ai.skill.service.AiSkillService;
import com.bytechef.platform.ai.skill.service.AiSkillSourceService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
@SpringBootTest(classes = AiSkillIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
class AiSkillApiFacadeIntTest {

    private static final String SKILL_MD = "---\nname: \"%s\"\ndescription: \"\"\n---\n\nInstructions";

    @Autowired
    private AiSkillApiFacade aiSkillApiFacade;

    @MockitoSpyBean
    private AiSkillFacade aiSkillFacade;

    @Autowired
    private AiSkillRepository aiSkillRepository;

    @MockitoSpyBean
    private AiSkillService aiSkillService;

    @Autowired
    private AiSkillSourceService aiSkillSourceService;

    @AfterEach
    void afterEach() {
        SecurityContextHolder.clearContext();

        aiSkillRepository.deleteAll();
    }

    @Test
    void testOwnerCanDelete() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        authenticate("alice");

        aiSkillApiFacade.deleteAiSkill(aiSkill.getId());

        assertThat(aiSkillRepository.findById(aiSkill.getId())).isEmpty();
    }

    @Test
    void testNonOwnerCannotDelete() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        authenticate("bob");

        assertThatThrownBy(() -> aiSkillApiFacade.deleteAiSkill(aiSkill.getId()))
            .isInstanceOf(AccessDeniedException.class);

        assertThat(aiSkillRepository.findById(aiSkill.getId())).isPresent();
    }

    @Test
    void testNonOwnerCannotUpdateOrRead() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        long id = aiSkill.getId();

        authenticate("bob");

        assertThatThrownBy(() -> aiSkillApiFacade.updateAiSkill(id, "renamed", "d"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.updateAiSkillContent(id, "SKILL.md", "x"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillFileContent(id, "SKILL.md"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillWithDownload(id))
            .isInstanceOf(AccessDeniedException.class);

        AiSkill persistedAiSkill = aiSkillRepository.findById(id)
            .orElseThrow();

        assertThat(persistedAiSkill.getName()).isEqualTo("alice-skill");
        assertThat(persistedAiSkill.getSkillFile()).isEqualTo(aiSkill.getSkillFile());
    }

    @Test
    void testNonOwnerCannotUseVersions() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        long id = aiSkill.getId();

        authenticate("bob");

        assertThatThrownBy(() -> aiSkillApiFacade.deleteAiSkillVersion(id, 1))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillUsages(id, null))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillVersionFileContent(id, 1, "SKILL.md"))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillVersionFiles(id, 1))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillVersions(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.restoreAiSkillVersion(id, 1))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testOwnerCanUseVersions() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        long id = aiSkill.getId();

        authenticate("alice");

        aiSkillApiFacade.updateAiSkillContent(id, "notes.md", "Notes");

        assertThat(aiSkillApiFacade.getAiSkillVersions(id)).hasSize(2);
        assertThat(aiSkillApiFacade.getAiSkillVersionFiles(id, 1)).hasSize(1);
        assertThat(aiSkillApiFacade.getAiSkillVersionFileContent(id, 2, "notes.md")).isEqualTo("Notes");

        RestoreResult restoreResult = aiSkillApiFacade.restoreAiSkillVersion(id, 1);

        assertThat(restoreResult.version()).isEqualTo(3);

        aiSkillApiFacade.deleteAiSkillVersion(id, 2);

        assertThat(aiSkillApiFacade.getAiSkillVersions(id)).hasSize(2);
    }

    @Test
    void testRestoreKeepsTheNameWhenAnotherSkillTakesItMeanwhile() {
        long id = createSkillAs("alice", "old-name").getId();

        authenticate("alice");

        aiSkillApiFacade.updateAiSkill(id, "new-name", null);

        createSkillAs("bob", "old-name");

        authenticate("alice");

        doReturn(false).doCallRealMethod()
            .when(aiSkillService)
            .existsByName("old-name");

        RestoreResult restoreResult = aiSkillApiFacade.restoreAiSkillVersion(id, 1);

        assertThat(restoreResult.nameKept()).isTrue();
        assertThat(restoreResult.aiSkill()
            .getName()).isEqualTo("new-name");
    }

    @Test
    void testAdminBypass() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        authenticate("root", "ROLE_ADMIN");

        aiSkillApiFacade.deleteAiSkill(aiSkill.getId());

        assertThat(aiSkillRepository.findById(aiSkill.getId())).isEmpty();
    }

    @Test
    void testNonOwnerCannotUseTheRepositoryLink() {
        long id = createLinkedSkillAs("alice", "alice-skill");

        authenticate("bob");

        assertThatThrownBy(() -> aiSkillApiFacade.acceptAiSkillUpdate(id, "a".repeat(40), 1))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.checkAiSkillUpdate(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.deleteAiSkillSource(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.fetchAiSkillSource(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkillUpdate(id))
            .isInstanceOf(AccessDeniedException.class);
        assertThat(aiSkillApiFacade.getAiSkillSources()).isEmpty();
        assertThat(aiSkillSourceService.fetchAiSkillSource(id)).isPresent();
    }

    @Test
    void testOwnerAndAdminCanUseTheRepositoryLink() {
        long id = createLinkedSkillAs("alice", "alice-skill");

        authenticate("root", "ROLE_ADMIN");

        assertThat(aiSkillApiFacade.getAiSkillSources()).hasSize(1);
        assertThat(aiSkillApiFacade.fetchAiSkillSource(id)).isPresent();

        authenticate("alice");

        assertThat(aiSkillApiFacade.getAiSkillSources()).hasSize(1);

        aiSkillApiFacade.deleteAiSkillSource(id);

        assertThat(aiSkillApiFacade.fetchAiSkillSource(id)).isEmpty();
    }

    @Test
    void testNullCreatedByDenied() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        AiSkill ownerlessAiSkill = aiSkillRepository.findById(aiSkill.getId())
            .orElseThrow();

        // created_by is NOT NULL in the schema, so an owner-less row cannot exist in Postgres; the spy returns the
        // persisted row with its owner cleared to keep the fail-closed check covered.
        ownerlessAiSkill.setCreatedBy(null);

        doReturn(ownerlessAiSkill).when(aiSkillFacade)
            .getAiSkill(aiSkill.getId());

        authenticate("alice");

        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkill(aiSkill.getId()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testUnauthenticatedDenied() {
        AiSkill aiSkill = createSkillAs("alice", "alice-skill");

        assertThatThrownBy(() -> aiSkillApiFacade.getAiSkill(aiSkill.getId()))
            .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void testGetAiSkillsFiltersToOwnerForNonAdmin() {
        createSkillAs("alice", "alice-skill");
        createSkillAs("bob", "bob-skill");

        authenticate("alice");

        List<AiSkill> result = aiSkillApiFacade.getAiSkills();

        assertThat(result).hasSize(1);
        assertThat(result.getFirst()
            .getCreatedBy()).isEqualTo("alice");
    }

    @Test
    void testGetAiSkillsReturnsAllForAdmin() {
        createSkillAs("alice", "alice-skill");
        createSkillAs("bob", "bob-skill");

        authenticate("root", "ROLE_ADMIN");

        assertThat(aiSkillApiFacade.getAiSkills()).hasSize(2);
    }

    private long createLinkedSkillAs(String login, String name) {
        AiSkill aiSkill = createSkillAs(login, name);

        AiSkillSource aiSkillSource = new AiSkillSource();

        aiSkillSource.setAiSkillId(aiSkill.getId());
        aiSkillSource.setAiSkillVersion(1);
        aiSkillSource.setBranch("main");
        aiSkillSource.setCheckedDate(Instant.now());
        aiSkillSource.setCommitSha("a".repeat(40));
        aiSkillSource.setPath("");
        aiSkillSource.setRepositoryName("skills");
        aiSkillSource.setRepositoryOwner("acme");
        aiSkillSource.setTreeSha("tree-1");

        aiSkillSourceService.saveAiSkillSource(aiSkillSource);

        return aiSkill.getId();
    }

    private AiSkill createSkillAs(String login, String name) {
        authenticate(login);

        AiSkill aiSkill = aiSkillApiFacade.createAiSkillFromInstructions(name, null, SKILL_MD.formatted(name));

        SecurityContextHolder.clearContext();

        assertThat(aiSkill.getCreatedBy()).isEqualTo(login);

        return aiSkill;
    }

    private static void authenticate(String login, String... authorities) {
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(
                login, null, Arrays.stream(authorities)
                    .map(SimpleGrantedAuthority::new)
                    .toList()));

        SecurityContextHolder.setContext(securityContext);
    }
}
