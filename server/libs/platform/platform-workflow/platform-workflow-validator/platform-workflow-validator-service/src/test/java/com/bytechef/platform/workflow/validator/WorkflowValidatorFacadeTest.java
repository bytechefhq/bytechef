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

package com.bytechef.platform.workflow.validator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WorkflowValidatorFacadeTest {

    private static final Logger log = (Logger) LoggerFactory.getLogger(WorkflowValidatorFacadeImpl.class);

    private final ListAppender<ILoggingEvent> listAppender = new ListAppender<>();

    @BeforeEach
    void beforeEach() {
        listAppender.start();

        log.setLevel(Level.DEBUG);
        log.addAppender(listAppender);
    }

    @AfterEach
    void afterEach() {
        log.detachAppender(listAppender);
        log.setLevel(null);
    }

    @Test
    void testUnreadableWorkflowLogsNoPartOfTheDefinition() {
        String definition = "{\"tasks\": secrettoken}";
        WorkflowValidatorFacadeImpl workflowValidatorFacade = mock(
            WorkflowValidatorFacadeImpl.class, CALLS_REAL_METHODS);

        ReflectionTestUtils.invokeMethod(WorkflowValidatorFacadeImpl.class, "getDisabledTaskNames", definition);
        ReflectionTestUtils.invokeMethod(
            workflowValidatorFacade, "appendFormulaErrors", definition, new StringBuilder());

        assertThat(listAppender.list).hasSize(2)
            .allSatisfy(WorkflowValidatorFacadeTest::assertNoSecret);
    }

    private static void assertNoSecret(ILoggingEvent loggingEvent) {
        assertThat(loggingEvent.getFormattedMessage()).doesNotContain("secrettoken");

        IThrowableProxy throwableProxy = loggingEvent.getThrowableProxy();

        if (throwableProxy != null) {
            assertThat(ThrowableProxyUtil.asString(throwableProxy)).doesNotContain("secrettoken");
        }
    }
}
