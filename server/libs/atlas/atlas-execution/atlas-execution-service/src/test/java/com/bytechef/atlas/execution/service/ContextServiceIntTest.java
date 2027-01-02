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

package com.bytechef.atlas.execution.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.bytechef.atlas.execution.config.AtlasExecutionServiceIntTestConfiguration;
import com.bytechef.atlas.execution.domain.Context;
import com.bytechef.file.storage.domain.FileEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * @author Ivica Cardic
 */
@SpringBootTest(classes = AtlasExecutionServiceIntTestConfiguration.class)
public class ContextServiceIntTest {

    private static final long STACK_ID = 4_810L;

    @Autowired
    private ContextService contextService;

    @AfterEach
    void afterEach() {
        contextService.deleteStackContexts(STACK_ID, Context.Classname.TASK_EXECUTION);
    }

    @Test
    void testFetchFirstReturnsTheContextThatWasPushedFirst() {
        FileEntry firstFileEntry = new FileEntry("first", "http://localhost/first");
        FileEntry newestFileEntry = new FileEntry("newest", "http://localhost/newest");

        contextService.push(STACK_ID, Context.Classname.TASK_EXECUTION, firstFileEntry);
        contextService.push(
            STACK_ID, 0, Context.Classname.TASK_EXECUTION, new FileEntry("subStack", "http://localhost/subStack"));
        contextService.push(STACK_ID, Context.Classname.TASK_EXECUTION, newestFileEntry);

        assertThat(contextService.fetchFirst(STACK_ID, Context.Classname.TASK_EXECUTION)).contains(firstFileEntry);
        assertThat(contextService.peek(STACK_ID, Context.Classname.TASK_EXECUTION)).isEqualTo(newestFileEntry);
    }

    @Test
    void testFetchFirstIgnoresSubStacks() {
        contextService.push(
            STACK_ID, 0, Context.Classname.TASK_EXECUTION, new FileEntry("subStack", "http://localhost/subStack"));

        assertThat(contextService.fetchFirst(STACK_ID, Context.Classname.TASK_EXECUTION)).isEmpty();
    }

    @Test
    void testFetchFirstOfAnUnknownStackIsEmpty() {
        assertThat(contextService.fetchFirst(STACK_ID, Context.Classname.TASK_EXECUTION)).isEmpty();
    }
}
