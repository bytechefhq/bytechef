/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.skill;

import com.bytechef.ee.ai.hub.config.ConditionalOnAiHub;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillApiFacade;
import com.bytechef.platform.ai.tool.SecurityContextRehydrator;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnAiHub
public class AiHubAppliedSkillResolver {

    public static final int MAX_INSTRUCTIONS_LENGTH = 32_000;

    private static final Logger log = LoggerFactory.getLogger(AiHubAppliedSkillResolver.class);

    private static final String SKILL_FILE_PATH = "SKILL.md";
    private static final String FRONTMATTER_DELIMITER = "---";

    private final AiSkillApiFacade aiSkillApiFacade;
    private final SecurityContextRehydrator securityContextRehydrator;

    @SuppressFBWarnings("EI_EXPOSE_REP2")
    public AiHubAppliedSkillResolver(
        AiSkillApiFacade aiSkillApiFacade, SecurityContextRehydrator securityContextRehydrator) {

        this.aiSkillApiFacade = aiSkillApiFacade;
        this.securityContextRehydrator = securityContextRehydrator;
    }

    public List<AiHubAppliedSkill> resolve(List<Long> skillIds, @Nullable Long userId) {
        if (userId == null) {
            return List.of();
        }

        Set<Long> distinctSkillIds = new LinkedHashSet<>(skillIds);

        List<AiHubAppliedSkill> appliedSkills = new ArrayList<>();

        for (Long skillId : distinctSkillIds) {
            try {
                appliedSkills.add(securityContextRehydrator.withUserSecurityContext(userId, () -> read(skillId)));
            } catch (RuntimeException runtimeException) {
                log.warn("Skipping AI Hub skill {}: {}", skillId, runtimeException.getMessage());
            }
        }

        return appliedSkills;
    }

    public String readFile(long skillId, String path, @Nullable Long userId) {
        if (userId == null) {
            throw new IllegalArgumentException("No user to read the skill as");
        }

        return securityContextRehydrator.withUserSecurityContext(
            userId, () -> aiSkillApiFacade.getAiSkillFileContent(skillId, path));
    }

    public static String stripFrontmatter(String skillMd) {
        String normalized = skillMd.replace("\r\n", "\n");

        if (!normalized.startsWith(FRONTMATTER_DELIMITER + "\n")) {
            return skillMd;
        }

        int closingIndex = normalized.indexOf("\n" + FRONTMATTER_DELIMITER, FRONTMATTER_DELIMITER.length());

        while (closingIndex != -1) {
            int lineEnd = closingIndex + 1 + FRONTMATTER_DELIMITER.length();

            if (lineEnd == normalized.length() || normalized.charAt(lineEnd) == '\n') {
                return normalized.substring(Math.min(lineEnd, normalized.length()))
                    .stripLeading();
            }

            closingIndex = normalized.indexOf("\n" + FRONTMATTER_DELIMITER, closingIndex + 1);
        }

        return skillMd;
    }

    private AiHubAppliedSkill read(long skillId) {
        AiSkill aiSkill = aiSkillApiFacade.getAiSkill(skillId);

        String body = stripFrontmatter(aiSkillApiFacade.getAiSkillFileContent(skillId, SKILL_FILE_PATH));

        boolean truncated = body.length() > MAX_INSTRUCTIONS_LENGTH;

        if (truncated) {
            body = body.substring(0, MAX_INSTRUCTIONS_LENGTH);
        }

        return new AiHubAppliedSkill(skillId, aiSkill.getName(), body, truncated);
    }
}
