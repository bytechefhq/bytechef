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

package com.bytechef.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.tenant.exception.InactiveTenantException;
import org.junit.jupiter.api.Test;

/**
 * @author Ivica Cardic
 */
class TenantContextTest {

    private static final String TENANT_ID = "000001";

    @Test
    void testRunUnlessInactiveDropsWorkOfInactiveTenant() {
        assertThatCode(() -> TenantContext.runUnlessInactive(TENANT_ID, () -> {
            throw new IllegalStateException("transaction failed", new InactiveTenantException(TENANT_ID));
        })).doesNotThrowAnyException();

        assertThat(TenantContext.getCurrentTenantId()).isEqualTo(TenantContext.DEFAULT_TENANT_ID);
    }

    @Test
    void testRunUnlessInactiveRethrowsOtherFailures() {
        assertThatThrownBy(() -> TenantContext.runUnlessInactive(TENANT_ID, () -> {
            throw new IllegalStateException("handler failed");
        })).hasStackTraceContaining("handler failed");
    }
}
