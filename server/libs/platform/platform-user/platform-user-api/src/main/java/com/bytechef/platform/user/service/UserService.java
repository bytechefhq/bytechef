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

package com.bytechef.platform.user.service;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.ProviderLinkStatus;
import com.bytechef.platform.user.dto.SocialUserStatus;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * @author Ivica Cardic
 */
public interface UserService {

    Optional<User> activateInvitation(String key, String newPassword);

    Optional<User> activateRegistration(String key);

    Optional<User> activateRegistration(String key, Consumer<User> activatedUserConsumer);

    User bindIdentityProvider(long id, long identityProviderId, String scimUserName, boolean active);

    void changePassword(String currentClearTextPassword, String newPassword);

    void cancelEmailChange(long id);

    void cancelEmailChange(long id, String key);

    User confirmEmailChange(long id, String key);

    Optional<User> completePasswordReset(String newPassword, String key);

    long countActiveUsers();

    long countUsers();

    User create(AdminUserDTO userDTO);

    Optional<User> deactivate(long id);

    void delete(String login);

    void disableTotp(String login);

    void enableTotp(String login);

    Optional<User> fetchCurrentUser();

    Optional<User> fetchUser(long id);

    Optional<User> fetchUserByAuthProviderAndProviderId(String authProvider, String providerId);

    Optional<User> fetchUserByEmail(String email);

    Optional<User> fetchUserByLogin(String login);

    User findOrCreateSocialUser(
        String email, String firstName, String lastName, String imageUrl, String authProvider, String providerId,
        boolean autoProvision, String defaultAuthority, @Nullable Long identityProviderId);

    String generateTotpSecret(String login);

    SocialUserStatus getSocialUserStatus(String authProvider, String providerId, @Nullable String email);

    Page<User> getAllActiveUsers(Pageable pageable);

    Page<User> getAllManagedUsers(Pageable pageable);

    User getCurrentUser();

    User getUser(long id);

    User getUser(String login);

    List<User> getUsersByExternalId(String externalId);

    List<User> getUsersBySimilarEmail(String email);

    boolean isRegistrationPending(String activationKey);

    boolean isUserActivated(String login);

    ProviderLinkStatus linkProvider(String login, String authProvider, String providerId);

    User registerUser(AdminUserDTO userDTO, String password);

    void removeNotActivatedUsers();

    void removeOldPersistentTokens();

    void renewEmailChange(long id, String key);

    User requestEmailChange(long id, String email);

    User requestEmailChange(
        long id, String firstName, String lastName, String email, String langKey, String imageUrl);

    Optional<User> requestPasswordReset(String email);

    void reserveIdentity(String identity);

    void save(User user);

    void unbindIdentityProvider(long identityProviderId);

    void unlinkProvider(String login);

    Optional<User> update(AdminUserDTO userDTO);

    void update(String firstName, String lastName, String email, String langKey, String imageUrl);

    boolean verifyTotpCode(String login, String code);
}
