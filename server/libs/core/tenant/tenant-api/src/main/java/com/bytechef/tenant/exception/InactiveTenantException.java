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

package com.bytechef.tenant.exception;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.jspecify.annotations.Nullable;

/**
 * Thrown when work is attempted for a tenant whose deletion was requested or carried out. Transaction and tenant
 * helpers wrap it, so use {@link #isCauseOf(Throwable)} to recognize it.
 *
 * @author Ivica Cardic
 */
public class InactiveTenantException extends RuntimeException {

    public InactiveTenantException(String tenantId) {
        super("Tenant " + tenantId + " is being deleted or was deleted");
    }

    public static boolean isCauseOf(@Nullable Throwable throwable) {
        return ExceptionUtils.indexOfType(throwable, InactiveTenantException.class) >= 0;
    }
}
