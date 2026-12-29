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

package com.bytechef.component.ai.agent.utils.action;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionDefinition;
import com.bytechef.component.definition.ActionDefinition.BasePerformFunction;
import com.bytechef.component.definition.ActionDefinition.PerformFunction;
import com.bytechef.component.definition.Parameters;
import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.facade.AiSkillFacade;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.definition.ActionContextAware;
import com.bytechef.platform.component.definition.ParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class AiAgentUtilsAiSkillActionsTest {

    private static final long JOB_ID = 5L;
    private static final long SKILL_ID = 3L;
    private static final String STARTED_BY_AN_APP = "Skills can't be changed in a run that an app started.";
    private static final String UNREADABLE_RUN = "Skills can't be changed because this run could not be read.";

    private final ActionContextAware actionContext = mock(ActionContextAware.class);
    private final AiSkillFacade aiSkillFacade = mock(AiSkillFacade.class);
    private final JobService jobService = mock(JobService.class);

    @BeforeEach
    void beforeEach() {
        when(actionContext.getJobId()).thenReturn(JOB_ID);
    }

    @ParameterizedTest
    @EnumSource(SkillAction.class)
    void testAnAppRunCannotChangeSkills(SkillAction skillAction) {
        Job job = new Job();

        job.setMetadata(Map.of("startedFromApp", true));

        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(job));

        assertRefused(skillAction, actionContext, STARTED_BY_AN_APP);
    }

    @ParameterizedTest
    @EnumSource(SkillAction.class)
    void testARunThatCannotBeReadCannotChangeSkills(SkillAction skillAction) {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.empty());

        assertRefused(skillAction, actionContext, UNREADABLE_RUN);

        when(jobService.fetchJob(JOB_ID)).thenThrow(new IllegalStateException("Connection pool exhausted"));

        assertRefused(skillAction, actionContext, UNREADABLE_RUN);
        assertRefused(skillAction, mock(ActionContext.class), UNREADABLE_RUN);
    }

    @ParameterizedTest
    @EnumSource(SkillAction.class)
    void testAnotherRunChangesSkills(SkillAction skillAction) throws Exception {
        when(jobService.fetchJob(JOB_ID)).thenReturn(Optional.of(new Job()));

        assertPerformed(skillAction);
    }

    @ParameterizedTest
    @EnumSource(SkillAction.class)
    void testATestRunChangesSkills(SkillAction skillAction) throws Exception {
        when(actionContext.isEditorEnvironment()).thenReturn(true);

        assertPerformed(skillAction);

        verifyNoInteractions(jobService);
    }

    @ParameterizedTest
    @EnumSource(SkillAction.class)
    void testACallWithoutARunChangesSkills(SkillAction skillAction) throws Exception {
        when(actionContext.getJobId()).thenReturn(null);

        assertPerformed(skillAction);

        verifyNoInteractions(jobService);
    }

    private void assertPerformed(SkillAction skillAction) throws Exception {
        AiSkill aiSkill = createAiSkill();

        when(aiSkillFacade.createAdditionalFilesInSkill(anyLong(), anyMap())).thenReturn(aiSkill);
        when(aiSkillFacade.createAiSkillFromInstructions(anyString(), any(), anyString(), any())).thenReturn(aiSkill);
        when(aiSkillFacade.removeFileInSkill(anyLong(), anyString())).thenReturn(aiSkill);
        when(aiSkillFacade.updateAiSkill(anyLong(), anyString(), any())).thenReturn(aiSkill);

        perform(skillAction, actionContext);

        skillAction.verification.accept(verify(aiSkillFacade));
    }

    private void assertRefused(SkillAction skillAction, ActionContext context, String message) {
        assertThatThrownBy(() -> perform(skillAction, context))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage(message);

        verifyNoInteractions(aiSkillFacade);
    }

    private void perform(SkillAction skillAction, ActionContext context) throws Exception {
        ActionDefinition actionDefinition = skillAction.factory.apply(aiSkillFacade, jobService);

        Optional<? extends BasePerformFunction> performFunctionOptional = actionDefinition.getPerform();

        PerformFunction performFunction = (PerformFunction) performFunctionOptional.orElseThrow();
        Parameters inputParameters = ParametersFactory.create(skillAction.inputParameters);

        performFunction.apply(inputParameters, ParametersFactory.create(Map.of()), context);
    }

    private static AiSkill createAiSkill() {
        AiSkill aiSkill = new AiSkill();

        aiSkill.setId(SKILL_ID);
        aiSkill.setName("refunds");

        return aiSkill;
    }

    private enum SkillAction {

        APPEND_FILES(
            AiAgentUtilsAppendFilesToAiSkillAction::of,
            Map.of("id", SKILL_ID, "additionalFiles", List.of(Map.of("path", "notes.md", "content", "body"))),
            facade -> facade.createAdditionalFilesInSkill(SKILL_ID, Map.of("notes.md", "body"))),
        CREATE(
            AiAgentUtilsCreateAiSkillAction::of,
            Map.of("name", "refunds", "description", "About refunds", "instructions", "Be kind"),
            facade -> facade.createAiSkillFromInstructions("refunds", "About refunds", "Be kind", null)),
        DELETE(
            AiAgentUtilsDeleteAiSkillAction::of, Map.of("id", SKILL_ID), facade -> facade.deleteAiSkill(SKILL_ID)),
        REMOVE_FILE(
            AiAgentUtilsRemoveFileFromAiSkillAction::of, Map.of("id", SKILL_ID, "path", "notes.md"),
            facade -> facade.removeFileInSkill(SKILL_ID, "notes.md")),
        UPDATE(
            AiAgentUtilsUpdateAiSkillAction::of,
            Map.of("id", SKILL_ID, "name", "refunds", "description", "About refunds"),
            facade -> facade.updateAiSkill(SKILL_ID, "refunds", "About refunds"));

        private final BiFunction<AiSkillFacade, JobService, ActionDefinition> factory;
        private final Map<String, ?> inputParameters;
        private final Consumer<AiSkillFacade> verification;

        SkillAction(
            BiFunction<AiSkillFacade, JobService, ActionDefinition> factory, Map<String, ?> inputParameters,
            Consumer<AiSkillFacade> verification) {

            this.factory = factory;
            this.inputParameters = inputParameters;
            this.verification = verification;
        }
    }
}
