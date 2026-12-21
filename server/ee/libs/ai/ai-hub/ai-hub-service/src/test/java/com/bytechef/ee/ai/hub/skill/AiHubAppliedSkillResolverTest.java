/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.skill;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillApiFacade;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class AiHubAppliedSkillResolverTest {

    private AiSkillApiFacade aiSkillApiFacade;
    private SecurityContextRehydrator securityContextRehydrator;
    private AiHubAppliedSkillResolver aiHubAppliedSkillResolver;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void beforeEach() {
        aiSkillApiFacade = mock(AiSkillApiFacade.class);
        securityContextRehydrator = mock(SecurityContextRehydrator.class);

        when(securityContextRehydrator.withUserSecurityContext(any(), any(Supplier.class)))
            .thenAnswer(invocation -> ((Supplier<?>) invocation.getArgument(1)).get());

        aiHubAppliedSkillResolver = new AiHubAppliedSkillResolver(aiSkillApiFacade, securityContextRehydrator);
    }

    @Test
    void testResolveReturnsStrippedInstructions() {
        stubSkill(1L, "alpha", "---\nname: a\n---\n\nDo X.");

        List<AiHubAppliedSkill> appliedSkills = aiHubAppliedSkillResolver.resolve(List.of(1L), 7L);

        assertThat(appliedSkills).containsExactly(new AiHubAppliedSkill(1L, "alpha", "Do X.", false));
    }

    @Test
    void testResolveSkipsSkillTheFacadeDenies() {
        stubSkill(1L, "alpha", "Do X.");

        when(aiSkillApiFacade.getAiSkill(2L)).thenThrow(new AccessDeniedException("denied"));

        List<AiHubAppliedSkill> appliedSkills = aiHubAppliedSkillResolver.resolve(List.of(1L, 2L), 7L);

        assertThat(appliedSkills).extracting(AiHubAppliedSkill::id)
            .containsExactly(1L);
    }

    @Test
    void testResolveSkipsSkillWithoutSkillMd() {
        stubSkill(1L, "alpha", "Do X.");

        when(aiSkillApiFacade.getAiSkillFileContent(1L, "SKILL.md")).thenThrow(new IllegalArgumentException("none"));

        assertThat(aiHubAppliedSkillResolver.resolve(List.of(1L), 7L)).isEmpty();
    }

    @Test
    void testResolveTruncatesLongInstructions() {
        stubSkill(1L, "alpha", "---\nname: a\n---\n" + "x".repeat(40_000));

        List<AiHubAppliedSkill> appliedSkills = aiHubAppliedSkillResolver.resolve(List.of(1L), 7L);

        assertThat(appliedSkills).hasSize(1);
        assertThat(appliedSkills.getFirst()
            .instructions()).hasSize(AiHubAppliedSkillResolver.MAX_INSTRUCTIONS_LENGTH);
        assertThat(appliedSkills.getFirst()
            .truncated()).isTrue();
    }

    @Test
    void testResolveDeduplicatesIds() {
        stubSkill(1L, "alpha", "Do X.");
        stubSkill(2L, "beta", "Do Y.");

        List<AiHubAppliedSkill> appliedSkills = aiHubAppliedSkillResolver.resolve(List.of(2L, 1L, 2L, 1L), 7L);

        assertThat(appliedSkills).extracting(AiHubAppliedSkill::id)
            .containsExactly(2L, 1L);
    }

    @Test
    void testResolveReturnsEmptyWithoutUser() {
        assertThat(aiHubAppliedSkillResolver.resolve(List.of(1L), null)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    @Test
    void testResolveRunsUnderTheUsersSecurityContext() {
        stubSkill(1L, "alpha", "Do X.");

        aiHubAppliedSkillResolver.resolve(List.of(1L), 7L);

        verify(securityContextRehydrator).withUserSecurityContext(eq(7L), any(Supplier.class));
    }

    @Test
    void testReadFileReadsUnderTheUsersSecurityContext() {
        when(aiSkillApiFacade.getAiSkillFileContent(1L, "refs/a.md")).thenReturn("content");

        assertThat(aiHubAppliedSkillResolver.readFile(1L, "refs/a.md", 7L)).isEqualTo("content");
    }

    @Test
    void testReadFileRefusesWithoutUser() {
        assertThatThrownBy(() -> aiHubAppliedSkillResolver.readFile(1L, "refs/a.md", null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("No user to read the skill as");

        verifyNoInteractions(aiSkillApiFacade);
    }

    @Test
    void testStripFrontmatterKeepsTextWithoutFrontmatter() {
        assertThat(AiHubAppliedSkillResolver.stripFrontmatter("Do X.")).isEqualTo("Do X.");
    }

    private void stubSkill(long id, String name, String skillMd) {
        AiSkill aiSkill = mock(AiSkill.class);

        when(aiSkill.getName()).thenReturn(name);
        when(aiSkillApiFacade.getAiSkill(id)).thenReturn(aiSkill);
        when(aiSkillApiFacade.getAiSkillFileContent(id, "SKILL.md")).thenReturn(skillMd);
    }
}
