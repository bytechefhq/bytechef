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

package com.bytechef.platform.openquestion.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.commons.util.JsonUtils;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
public class OpenQuestionTest {

    @Test
    public void testEveryFieldSurvivesJson() {
        Map<String, Object> openQuestionMap = Map.ofEntries(
            Map.entry("answerMessageId", "answer1"), Map.entry("closed", true), Map.entry("componentName", "slack"),
            Map.entry("connectionId", 2), Map.entry("conversationId", "C1"),
            Map.entry("createdDate", "2026-12-24T10:00:00.123456Z"),
            Map.entry("expiresAt", "2026-12-25T10:00:00.123456Z"), Map.entry("id", 3), Map.entry("jobId", 4),
            Map.entry("messageId", "question1"), Map.entry("personId", "U1"), Map.entry("resumeId", "resume1"),
            Map.entry("threadId", "thread1"));

        OpenQuestion openQuestion = JsonUtils.read(JsonUtils.write(openQuestionMap), OpenQuestion.class);

        assertThat(JsonUtils.readMap(JsonUtils.write(openQuestion))).isEqualTo(openQuestionMap);
    }
}
