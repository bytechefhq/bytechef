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

package com.bytechef.platform.ai.code;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ActionContext.Suspend;
import com.bytechef.platform.ai.tool.ToolSuspensionException;
import com.bytechef.platform.component.definition.ActionContextAware;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * @author Ivica Cardic
 */
class CodeCallSuspensionTest {

    @Test
    void testRejectSuspendFailsAToolThatWantsToPauseTheRun() {
        ActionContextAware actionContext = mock(ActionContextAware.class);
        ActionContextAware callContext = mock(ActionContextAware.class);

        when(actionContext.createMemberContext(any())).thenReturn(callContext);

        assertThat(CodeCallSuspension.rejectSuspend(actionContext)).isSameAs(callContext);

        ArgumentCaptor<BooleanSupplier> suspendReservationCaptor = ArgumentCaptor.forClass(BooleanSupplier.class);

        verify(actionContext).createMemberContext(suspendReservationCaptor.capture());

        BooleanSupplier suspendReservation = suspendReservationCaptor.getValue();

        assertThatThrownBy(suspendReservation::getAsBoolean).isInstanceOf(ToolSuspensionException.class)
            .hasMessageContaining("cannot pause the run");
    }

    @Test
    void testCheckNotSuspended() {
        ActionContextAware actionContext = mock(ActionContextAware.class);

        assertThatCode(() -> CodeCallSuspension.checkNotSuspended(actionContext)).doesNotThrowAnyException();
        assertThatCode(() -> CodeCallSuspension.checkNotSuspended(mock(ActionContext.class)))
            .doesNotThrowAnyException();

        when(actionContext.getSuspend()).thenReturn(new Suspend(Map.of(), null));

        assertThatThrownBy(() -> CodeCallSuspension.checkNotSuspended(actionContext))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("cannot pause the run");
    }
}
