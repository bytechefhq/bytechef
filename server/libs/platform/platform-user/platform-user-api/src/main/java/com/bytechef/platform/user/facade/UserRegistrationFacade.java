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

import com.bytechef.platform.user.domain.User;
import java.util.Optional;

/**
 * @author Ivica Cardic
 */
public interface UserRegistrationFacade {

    /**
     * Activates the self-registered account that holds {@code key}. In multi-tenant mode a sign-up gets its own tenant,
     * created before the sign-up is marked activated, so a failure leaves the key valid for another attempt.
     */
    Optional<User> activateRegistration(String key);
}
