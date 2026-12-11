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

package com.bytechef.ai.copilot.service;

import com.bytechef.ai.agent.ChatModelUnavailableException;
import com.bytechef.ai.agent.OverrideChatClientResolver;
import com.bytechef.ai.copilot.CopilotGenerationException;
import com.bytechef.ai.copilot.annotation.ConditionalOnCopilot;
import com.bytechef.platform.ai.skill.generator.AiSkillGenerator;
import com.bytechef.platform.security.web.authentication.PrincipalEnvironment;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;

/**
 * @author Ivica Cardic
 */
@Service
@ConditionalOnCopilot
@SuppressFBWarnings("EI")
public class CopilotAiSkillGeneratorImpl implements AiSkillGenerator {

    private static final Pattern FENCED_BLOCK_PATTERN = Pattern.compile(
        "^```[a-zA-Z]*\\R(.*)\\R```$", Pattern.DOTALL);

    static final String SYSTEM_PROMPT = """
        You write Agent Skills. A skill is a SKILL.md file that teaches an AI agent how to handle one kind of request.
        Turn the user's brief into a complete SKILL.md. When the brief is short or unclear, choose the most plausible
        reading and write the skill for it.

        Reply with the SKILL.md content only, nothing before or after it, not wrapped in a code fence. It starts with
        YAML frontmatter:

        ---
        name: <kebab-case-name>
        description: <what the skill does and when to use it>
        ---

        Rules:
        - name: 1-64 characters, lowercase ASCII letters and digits separated by single hyphens.
        - description: one or two sentences on one line, at most 200 characters, imperative. Say what the skill does
          AND when to use it, naming the main trigger words. Never list every phrasing; put example phrasings in the
          body instead.
        - After the frontmatter, a Markdown body with a "# <Title>" heading and these sections: "## Instructions"
          (numbered, concrete steps), "## Examples" (at least one input and the expected output), and "## Edge Cases".
          Add "## Decision Logic" or "## Output Format" when the task needs them.
        - Write the body for an agent, not for a person: direct instructions, no marketing language.
        """;

    private final OverrideChatClientResolver overrideChatClientResolver;

    public CopilotAiSkillGeneratorImpl(OverrideChatClientResolver overrideChatClientResolver) {
        this.overrideChatClientResolver = overrideChatClientResolver;
    }

    @Override
    public String generateAiSkillInstructions(String brief, long environmentId) {
        int environment = Math.toIntExact(PrincipalEnvironment.resolveEffectiveEnvironmentId(environmentId));

        ChatModel chatModel = overrideChatClientResolver.resolveDefaultChatModel(environment);

        if (chatModel == null) {
            throw ChatModelUnavailableException.noProviderEnabled(environment);
        }

        ChatResponse chatResponse = chatModel.call(
            new Prompt(new SystemMessage(SYSTEM_PROMPT), new UserMessage(brief)));

        Generation generation = Objects.requireNonNull(chatResponse.getResult(), "generation is required");

        String instructions = clean(generation.getOutput()
            .getText());

        if (!instructions.startsWith("---")) {
            throw new CopilotGenerationException("The AI model did not return a skill; please try again.");
        }

        return instructions;
    }

    static String clean(@Nullable String text) {
        if (text == null) {
            return "";
        }

        String strippedText = text.strip();

        Matcher matcher = FENCED_BLOCK_PATTERN.matcher(strippedText);

        if (matcher.matches()) {
            return matcher.group(1)
                .strip();
        }

        return strippedText;
    }
}
