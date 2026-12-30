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

package com.bytechef.security.web.oauth2;

import java.io.Serial;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

/**
 * Custom OidcUser implementation that wraps the internal ByteChef user login. The {@link #getName()} method returns the
 * internal user's login, which is critical for remember-me compatibility.
 *
 * @author Ivica Cardic
 */
public class CustomOidcUser implements OidcUser, UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Map<String, Object> attributes;
    private final Collection<? extends GrantedAuthority> authorities;
    private final Map<String, Object> claims;
    private final OidcIdToken idToken;
    private final String login;
    private final OidcUserInfo userInfo;

    public CustomOidcUser(String login, Collection<? extends GrantedAuthority> authorities, OidcUser oidcUser) {
        this(login, authorities, oidcUser, true);
    }

    public CustomOidcUser(
        String login, Collection<? extends GrantedAuthority> authorities, OidcUser oidcUser, boolean emailTrusted) {

        this.attributes = Collections.unmodifiableMap(copyClaims(oidcUser.getAttributes(), emailTrusted));
        this.authorities = List.copyOf(authorities);
        this.claims = Collections.unmodifiableMap(copyClaims(oidcUser.getClaims(), emailTrusted));
        this.idToken = oidcUser.getIdToken();
        this.login = login;
        this.userInfo = oidcUser.getUserInfo();
    }

    @Override
    public Map<String, Object> getAttributes() {
        return attributes;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public Map<String, Object> getClaims() {
        return claims;
    }

    @Override
    public OidcIdToken getIdToken() {
        return idToken;
    }

    @Override
    public String getName() {
        return login;
    }

    @Override
    public @Nullable String getPassword() {
        return null;
    }

    @Override
    public OidcUserInfo getUserInfo() {
        return userInfo;
    }

    @Override
    public String getUsername() {
        return login;
    }

    private static Map<String, Object> copyClaims(Map<String, Object> claims, boolean emailTrusted) {
        Map<String, Object> copiedClaims = new LinkedHashMap<>(claims);

        if (!emailTrusted) {
            copiedClaims.remove(StandardClaimNames.EMAIL);
        }

        return copiedClaims;
    }
}
