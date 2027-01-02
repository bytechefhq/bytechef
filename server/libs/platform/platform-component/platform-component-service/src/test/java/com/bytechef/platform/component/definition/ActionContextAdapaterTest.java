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

package com.bytechef.platform.component.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.bytechef.component.definition.ActionContext;
import com.bytechef.component.definition.ClusterElementContext;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class ActionContextAdapaterTest {

    @Test
    void testEveryAdapterHasItsOwnIdempotencyKey() {
        ClusterElementContext clusterElementContext = mock(ClusterElementContext.class);

        ActionContext firstActionContext = new ActionContextAdapater(clusterElementContext);
        ActionContext secondActionContext = new ActionContextAdapater(clusterElementContext);

        String idempotencyKey = firstActionContext.getIdempotencyKey();
        String operationIdempotencyKey = firstActionContext.getIdempotencyKey("a");

        assertThat(idempotencyKey).isNotBlank()
            .isEqualTo(firstActionContext.getIdempotencyKey())
            .isNotEqualTo(secondActionContext.getIdempotencyKey());
        assertThat(operationIdempotencyKey).isEqualTo(firstActionContext.getIdempotencyKey("a"))
            .isNotEqualTo(idempotencyKey)
            .isNotEqualTo(firstActionContext.getIdempotencyKey("b"))
            .isNotEqualTo(secondActionContext.getIdempotencyKey("a"));
        assertThatThrownBy(() -> firstActionContext.getIdempotencyKey(" "))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
