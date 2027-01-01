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

package com.bytechef.platform.ai.skill.web.graphql;

import com.bytechef.platform.ai.skill.domain.AiSkill;
import com.bytechef.platform.ai.skill.domain.AiSkillSource;
import com.bytechef.platform.ai.skill.dto.AiSkillImportPreviewDTO;
import com.bytechef.platform.ai.skill.dto.AiSkillUpdateDTO;
import com.bytechef.platform.ai.skill.facade.AiSkillApiFacade;
import com.bytechef.platform.ai.skill.facade.AiSkillImportFacade.ImportRequest;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

/**
 * @author Ivica Cardic
 */
@Controller
@SuppressFBWarnings("EI")
class AiSkillImportGraphQlController {

    private final AiSkillApiFacade aiSkillApiFacade;

    AiSkillImportGraphQlController(AiSkillApiFacade aiSkillApiFacade) {
        this.aiSkillApiFacade = aiSkillApiFacade;
    }

    @MutationMapping
    AiSkill acceptAiSkillUpdate(@Argument long id, @Argument String commitSha, @Argument int version) {
        return aiSkillApiFacade.acceptAiSkillUpdate(id, commitSha, version);
    }

    @QueryMapping
    AiSkillImportPreviewDTO aiSkillImportPreview(
        @Argument String repository, @Argument @Nullable String branch, @Argument @Nullable String path,
        @Argument @Nullable Long connectionId) {

        return aiSkillApiFacade.previewAiSkillImport(repository, branch, path, connectionId);
    }

    @QueryMapping
    List<AiSkillSourceModel> aiSkillSources() {
        return aiSkillApiFacade.getAiSkillSources()
            .stream()
            .map(AiSkillSourceModel::of)
            .toList();
    }

    @QueryMapping
    AiSkillUpdateDTO aiSkillUpdate(@Argument long id) {
        return aiSkillApiFacade.getAiSkillUpdate(id);
    }

    @MutationMapping
    AiSkillSourceModel checkAiSkillUpdate(@Argument long id) {
        return AiSkillSourceModel.of(aiSkillApiFacade.checkAiSkillUpdate(id));
    }

    @MutationMapping
    boolean deleteAiSkillSource(@Argument long id) {
        aiSkillApiFacade.deleteAiSkillSource(id);

        return true;
    }

    @MutationMapping
    List<AiSkill> importAiSkills(@Argument AiSkillImportInput input) {
        return aiSkillApiFacade.importAiSkills(
            new ImportRequest(
                input.repositoryOwner(), input.repositoryName(), input.branch(), input.commitSha(), input.paths(),
                input.connectionId(), input.linked()));
    }

    @SuppressFBWarnings("EI")
    record AiSkillImportInput(
        String repositoryOwner, String repositoryName, String branch, String commitSha, List<String> paths,
        @Nullable Long connectionId, boolean linked) {
    }

    record AiSkillSourceModel(
        long aiSkillId, String repositoryOwner, String repositoryName, String branch, String path, String commitSha,
        boolean updateAvailable, Instant checkedDate) {

        private static AiSkillSourceModel of(AiSkillSource aiSkillSource) {
            return new AiSkillSourceModel(
                aiSkillSource.getAiSkillId(), aiSkillSource.getRepositoryOwner(), aiSkillSource.getRepositoryName(),
                aiSkillSource.getBranch(), aiSkillSource.getPath(), aiSkillSource.getCommitSha(),
                aiSkillSource.isUpdateAvailable(), aiSkillSource.getCheckedDate());
        }
    }
}
