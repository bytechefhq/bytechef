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

package com.bytechef.tenant.service;

import com.bytechef.tenant.constant.Tenancy;
import java.util.List;

/**
 * @author Ivica Cardic
 */
public interface TenantService {

    String createTenant();

    void deleteTenant(String tenantId);

    String getTenantIdByUserActivationKey(String key);

    List<String> getTenantIdsBySimilarUserEmail(String email);

    List<String> getTenantIdsByUserEmail(String email);

    /**
     * Returns the ids of the tenants that have a user with the given email or login. Includes the tenants whose
     * deletion was requested, because their users come back when the deletion is cancelled. Use it to find out whether
     * an email or a login is taken, and never to sign a user in.
     */
    List<String> getTenantIdsByUserIdentityIncludingPendingDeletion(String identity);

    List<String> getTenantIdsByUserLogin(String login);

    String getTenantIdByUserResetKey(String key);

    /**
     * Returns the ids of the active tenants. A tenant whose deletion was requested is left out.
     */
    List<String> getTenantIds();

    /**
     * Returns the ids of the active tenants and of the tenants whose deletion was requested but whose data still
     * exists. Use it for work that must cover all existing data, such as migrations, and never to run something for a
     * tenant.
     */
    List<String> getTenantIdsIncludingPendingDeletion();

    boolean isMultiTenantEnabled();

    void loadChangelog(List<String> tenantIds, Tenancy tenancy);

    void lockUserIdentity(String identity);

    /**
     * Also counts the tenants whose deletion was requested, so that their emails cannot be registered again while the
     * deletion can still be cancelled.
     */
    boolean tenantIdsByUserEmailExist(String email);

    /**
     * Also counts the tenants whose deletion was requested, see {@link #tenantIdsByUserEmailExist(String)}.
     */
    boolean tenantIdsByUserLoginExist(String email);
}
