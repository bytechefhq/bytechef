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

package com.bytechef.security.web.authentication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.UserService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
class TwoFactorAuthenticationCustomizerTest {

    private static final String LOGIN = "user";

    private final UserService userService = mock(UserService.class);

    private final TwoFactorAuthenticationCustomizerImpl twoFactorAuthenticationCustomizer =
        new TwoFactorAuthenticationCustomizerImpl(userService);

    @Test
    void testIsTotpEnabledReadsTheStoredUserInsteadOfTheCachedOne() {
        User cachedUser = new User();

        cachedUser.setId(1L);

        User storedUser = new User();

        storedUser.setId(1L);
        storedUser.setTotpEnabled(true);

        when(userService.fetchUserByLogin(LOGIN)).thenReturn(Optional.of(cachedUser));
        when(userService.fetchUser(1L)).thenReturn(Optional.of(storedUser));

        org.springframework.security.core.userdetails.User principal =
            new org.springframework.security.core.userdetails.User(LOGIN, "", List.of());

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
            principal, null, List.of());

        assertThat(twoFactorAuthenticationCustomizer.isTotpEnabled(authentication)).isTrue();
    }
}
