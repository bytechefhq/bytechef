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

package com.bytechef.component.wait.action;

import static com.bytechef.component.wait.constant.WaitConstants.DATE_TIME;
import static com.bytechef.component.wait.constant.WaitConstants.TIMEZONE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.component.definition.ActionDefinition.ResumePerformFunction.ResumeResponse;
import com.bytechef.component.definition.Parameters;
import com.bytechef.component.definition.Property;
import com.bytechef.component.test.definition.MockParametersFactory;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
class WaitAtSpecifiedTimeActionTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-12-31T08:00:00Z");
    private static final String TIMEZONE_ID = "Etc/GMT-1";

    private final ActionContext actionContext = mock(ActionContext.class);
    private final Parameters emptyParameters = MockParametersFactory.create(Map.of());

    @Test
    void testFormFieldsAreTheOnesPerformReads() {
        List<? extends Property> properties = WaitAtSpecifiedTimeAction.ACTION_DEFINITION.getProperties();

        assertThat(properties).allMatch(Property::getRequired)
            .extracting(Property::getName)
            .containsExactly(DATE_TIME, TIMEZONE);
    }

    @Test
    void testPerformSuspendsUntilTheDateInTheTimezone() {
        Parameters inputParameters = MockParametersFactory.create(
            Map.of(DATE_TIME, "2026-12-31T09:00", TIMEZONE, TIMEZONE_ID));

        WaitAtSpecifiedTimeAction.perform(inputParameters, emptyParameters, actionContext);

        ArgumentCaptor<Suspend> suspendArgumentCaptor = ArgumentCaptor.forClass(Suspend.class);

        verify(actionContext).suspend(suspendArgumentCaptor.capture());

        Suspend suspend = suspendArgumentCaptor.getValue();

        assertThat(suspend.expiresAt()).isEqualTo(EXPIRES_AT);
        assertThat(suspend.continueParameters()).isEqualTo(
            Map.of("expiresAt", EXPIRES_AT.toEpochMilli(), TIMEZONE, TIMEZONE_ID));
    }

    @Test
    void testResumePerformReturnsTheDateInTheTimezone() {
        Parameters continueParameters = MockParametersFactory.create(
            Map.of("expiresAt", EXPIRES_AT.toEpochMilli(), TIMEZONE, TIMEZONE_ID));

        ResumeResponse resumeResponse = WaitAtSpecifiedTimeAction.resumePerform(
            emptyParameters, emptyParameters, continueParameters, emptyParameters, actionContext);

        assertThat(resumeResponse.get(ResumeResponse.DATA)).isEqualTo(
            Map.of("scheduledAt", LocalDateTime.of(2026, 12, 31, 9, 0)));
        assertThat(resumeResponse.get(ResumeResponse.RESUMED)).isEqualTo(true);
    }
}
