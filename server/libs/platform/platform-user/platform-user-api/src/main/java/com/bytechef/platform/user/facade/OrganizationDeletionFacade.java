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

package com.bytechef.platform.user.facade;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @author Ivica Cardic
 */
public interface OrganizationDeletionFacade {

    /**
     * Marks the current tenant for deletion. From then on the tenant is refused everywhere, so nothing can be read or
     * written for it after this call. Its data is purged after the grace period.
     *
     * @param confirmation the email of the current user, or the login when there is no email
     * @param password     the password of the current user; ignored when they sign in through an identity provider
     * @return the date from which the data of the tenant is purged
     */
    Instant requestDeletion(@Nullable String confirmation, @Nullable String password);
}
