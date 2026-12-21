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

package com.bytechef.platform.workflow.execution.facade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.bytechef.platform.workflow.execution.JobResumeId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class InMemoryTaskStateFacadeTest {

    @Test
    void testSaveFetchAndDelete() {
        InMemoryTaskStateFacade taskStateFacade = new InMemoryTaskStateFacade();

        JobResumeId jobResumeId = JobResumeId.of("tenant", 1L);

        taskStateFacade.save(jobResumeId, "value");

        Optional<String> value = taskStateFacade.fetchValue(jobResumeId);

        assertEquals("value", value.orElseThrow());

        taskStateFacade.delete(jobResumeId);

        Optional<String> deletedValue = taskStateFacade.fetchValue(jobResumeId);

        assertTrue(deletedValue.isEmpty());
    }
}
