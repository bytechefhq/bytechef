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

import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.SocialUserDTO;
import com.bytechef.platform.user.dto.TenantUserDTO;

/**
 * @author Ivica Cardic
 */
public interface UserRegistrationFacade {

    void acceptInvitation(String key, String newPassword);

    void activateRegistration(String key);

    TenantUserDTO linkSocialUser(SocialUserDTO socialUserDTO, String tenantId, String login);

    void registerUser(AdminUserDTO userDTO, String password);

    void sendActivationEmail(String email);

    TenantUserDTO signInSocialUser(SocialUserDTO socialUserDTO, boolean registration);
}
