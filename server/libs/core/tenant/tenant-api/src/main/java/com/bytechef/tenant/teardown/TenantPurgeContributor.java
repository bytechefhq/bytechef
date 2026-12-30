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

package com.bytechef.tenant.teardown;

/**
 * Deletes one kind of data of a tenant once the grace period of its deletion is over. The tenant's own schema is
 * dropped after all contributors have succeeded, so a contributor covers only data that lives elsewhere.
 *
 * @author Ivica Cardic
 */
public interface TenantPurgeContributor {

    /**
     * Deletes the data for good. It runs with the tenant as the current tenant and can still read its schema. When it
     * throws, the schema is kept and all contributors are called again on the next sweep, so it must be safe to repeat.
     */
    void purge(String tenantId);
}
