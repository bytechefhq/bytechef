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

package com.bytechef.task.dispatcher.parallel;

import com.bytechef.atlas.file.storage.TaskFileStorage;
import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.evaluator.Evaluator;
import com.bytechef.evaluator.SpelEvaluator;
import com.bytechef.platform.workflow.task.dispatcher.test.annotation.TaskDispatcherIntTest;
import com.bytechef.platform.workflow.task.dispatcher.test.task.handler.TestVarTaskHandler;
import com.bytechef.platform.workflow.task.dispatcher.test.workflow.TaskDispatcherJobTestExecutor;
import com.bytechef.task.dispatcher.parallel.completion.ParallelTaskCompletionHandler;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * @author Ivica Cardic
 */
@TaskDispatcherIntTest
public class ParallelTaskDispatcherIntTest {

    private static final Evaluator EVALUATOR = SpelEvaluator.create();

    private TestVarTaskHandler<Object, Object> testVarTaskHandler;

    @Autowired
    private TaskDispatcherJobTestExecutor taskDispatcherJobTestExecutor;

    @Autowired
    private TaskFileStorage taskFileStorage;

    @BeforeEach
    void beforeEach() {
        testVarTaskHandler = new TestVarTaskHandler<>(Map::put);
    }

    @Test
    public void testDispatch() {
        taskDispatcherJobTestExecutor.execute(
            EncodingUtils.base64EncodeToString("parallel_v1_1"),
            (contextService, counterService, taskExecutionService) -> List.of(
                (taskCompletionHandler, taskDispatcher) -> new ParallelTaskCompletionHandler(
                    counterService, taskCompletionHandler, taskExecutionService)),
            (eventPublisher, contextService, counterService, taskExecutionService) -> List.of(
                (taskDispatcher) -> new ParallelTaskDispatcher(
                    contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                    taskFileStorage)),
            () -> Map.of("var/v1/set", testVarTaskHandler));

        Assertions.assertEquals(42, testVarTaskHandler.get("sumVar1"));
        Assertions.assertEquals(73, testVarTaskHandler.get("sumVar2"));
    }

    @Test
    public void testATaskUsesTheOutputOfAnEarlierTask() {
        taskDispatcherJobTestExecutor.execute(
            EncodingUtils.base64EncodeToString("parallel_v1_2"),
            (contextService, counterService, taskExecutionService) -> List.of(
                (taskCompletionHandler, taskDispatcher) -> new ParallelTaskCompletionHandler(
                    counterService, taskCompletionHandler, taskExecutionService)),
            (eventPublisher, contextService, counterService, taskExecutionService) -> List.of(
                (taskDispatcher) -> new ParallelTaskDispatcher(
                    contextService, counterService, EVALUATOR, eventPublisher, taskDispatcher, taskExecutionService,
                    taskFileStorage)),
            () -> Map.of("var/v1/set", testVarTaskHandler));

        Assertions.assertEquals(42, testVarTaskHandler.get("copy"));
    }
}
