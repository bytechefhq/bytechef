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

import java.util.List;

/**
 * Stops one kind of activity of a tenant whose deletion was requested. The data stays until the purge.
 *
 * @author Ivica Cardic
 */
public interface TenantTeardownContributor {

    /**
     * Stops the activity of the current tenant. It is called again until it reports no failure, so it must be safe to
     * repeat, and one failure must not keep it from stopping the rest.
     *
     * @return one line for each thing that could not be stopped, empty when everything is stopped
     */
    List<String> tearDown();

    /**
     * Returns whether the tenant's data must be kept while {@link #tearDown()} reports failures, because the data is
     * needed to stop the activity. By default the purge goes ahead: a customer's provider that stays unreachable must
     * not keep the data from being deleted.
     */
    default boolean isRequiredForPurge() {
        return false;
    }
}
