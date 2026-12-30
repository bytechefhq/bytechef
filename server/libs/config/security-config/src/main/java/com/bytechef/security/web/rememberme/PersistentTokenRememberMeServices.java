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

package com.bytechef.security.web.rememberme;

import com.bytechef.commons.util.RandomUtils;
import com.bytechef.platform.security.exception.UserNotActivatedException;
import com.bytechef.platform.security.web.authentication.TenantWebAuthenticationDetails;
import com.bytechef.platform.security.web.config.TwoFactorAuthenticationCustomizer;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.service.PersistentTokenService;
import com.bytechef.platform.user.service.UserService;
import com.bytechef.security.config.RememberMeKey;
import com.bytechef.security.web.authentication.LoginUserDetailsLoader;
import com.bytechef.security.web.authentication.TenantUser;
import com.bytechef.security.web.authentication.TwoFactorSuccessHandler;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.constant.TenantConstants;
import com.bytechef.tenant.exception.InactiveTenantException;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.rememberme.AbstractRememberMeServices;
import org.springframework.security.web.authentication.rememberme.CookieTheftException;
import org.springframework.security.web.authentication.rememberme.InvalidCookieException;
import org.springframework.security.web.authentication.rememberme.RememberMeAuthenticationException;
import org.springframework.stereotype.Service;

/**
 * Custom implementation of Spring Security's RememberMeServices.
 * <p>
 * Persistent tokens are used by Spring Security to automatically log in users.
 * <p>
 * This is a specific implementation of Spring Security's remember-me authentication, but it is much more powerful than
 * the standard implementations:
 * <ul>
 * <li>It allows a user to see the list of his currently opened sessions, and invalidate them</li>
 * <li>It stores more information, such as the IP address and the user agent, for audit purposes</li>
 * <li>When a user logs out, only his current session is invalidated, and not all of his sessions</li>
 * </ul>
 * <p>
 * Please note that it allows the use of the same token for 5 seconds, and this value stored in a specific cache during
 * that period. This is to allow concurrent requests from the same user: otherwise, two requests being sent at the same
 * time could invalidate each other's token.
 * <p>
 * This is inspired by:
 * <ul>
 * <li><a href="https://github.com/blog/1661-modeling-your-app-s-user-session">GitHub's "Modeling your App's User
 * Session"</a></li>
 * </ul>
 * <p>
 * The main algorithm comes from Spring Security's {@code PersistentTokenBasedRememberMeServices}, but this class
 * couldn't be cleanly extended.
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnProperty(name = "bytechef.security.login.enabled", havingValue = "true", matchIfMissing = true)
public class PersistentTokenRememberMeServices extends AbstractRememberMeServices
    implements TwoFactorSuccessHandler, ApplicationContextAware {

    private static final Logger log = LoggerFactory.getLogger(PersistentTokenRememberMeServices.class);

    private static final String AUTO_LOGIN_TENANT_ID_ATTRIBUTE =
        PersistentTokenRememberMeServices.class.getName() + ".AUTO_LOGIN_TENANT_ID";
    private static final String ISSUED_TOKEN_ATTRIBUTE =
        PersistentTokenRememberMeServices.class.getName() + ".ISSUED_TOKEN";
    private static final ReentrantLock LOCK = new ReentrantLock();
    private static final String REMEMBER_ME_PENDING_ATTRIBUTE =
        PersistentTokenRememberMeServices.class.getName() + ".REMEMBER_ME_PENDING";
    // Token is valid for one month
    private static final int TOKEN_VALIDITY_DAYS = PersistentToken.VALIDITY_DAYS;
    private static final int TOKEN_VALIDITY_SECONDS = 60 * 60 * 24 * TOKEN_VALIDITY_DAYS;
    private static final long UPGRADED_TOKEN_VALIDITY_MILLIS = 5000L;

    private ApplicationContext applicationContext;
    private UserService userService;
    private final PersistentTokenCache<UpgradedRememberMeToken> upgradedTokenCache;
    private final PersistentTokenService persistentTokenService;
    private final TenantService tenantService;
    private final ObjectProvider<TwoFactorAuthenticationCustomizer> twoFactorAuthenticationCustomizerProvider;

    @SuppressFBWarnings("EI")
    public PersistentTokenRememberMeServices(
        RememberMeKey rememberMeKey, UserDetailsService userDetailsService,
        PersistentTokenService persistentTokenService, TenantService tenantService,
        ObjectProvider<TwoFactorAuthenticationCustomizer> twoFactorAuthenticationCustomizerProvider) {

        super(rememberMeKey.getKey(), userDetailsService);

        this.persistentTokenService = persistentTokenService;
        this.tenantService = tenantService;
        this.twoFactorAuthenticationCustomizerProvider = twoFactorAuthenticationCustomizerProvider;
        this.upgradedTokenCache = new PersistentTokenCache<>(UPGRADED_TOKEN_VALIDITY_MILLIS);
    }

    @Override
    protected UserDetails processAutoLoginCookie(
        String[] cookieTokens, HttpServletRequest request, HttpServletResponse response) {

        try {
            LOCK.lock(); // prevent 2 authentication requests from the same user in parallel

            String login = null;
            String tenantId = cookieTokens[2];
            UpgradedRememberMeToken upgradedToken = upgradedTokenCache.get(getUpgradedTokenCacheKey(cookieTokens));

            if (upgradedToken != null) {
                login = upgradedToken.getUserLoginIfValid(cookieTokens);

                log.debug("Detected previously upgraded login token for user '{}'", login);
            }

            if (login == null) {
                PersistentToken token = getPersistentToken(cookieTokens);

                User user;

                if (tenantService.isMultiTenantEnabled()) {
                    user = TenantContext.callWithTenantId(tenantId, () -> getUserService().getUser(token.getUserId()));
                } else {
                    user = getUserService().getUser(token.getUserId());
                }

                login = user.getLogin();

                if (!user.isActivated()) {
                    deletePersistentToken(token, tenantId);

                    throw new RememberMeAuthenticationException("Remember-me login of a user that is not activated");
                }

                if (!token.isTwoFactorVerified() && isTwoFactorRequired(user)) {
                    deletePersistentToken(token, tenantId);

                    throw new RememberMeAuthenticationException(
                        "Remember-me login was issued without the two-factor code");
                }

                // Token also matches, so login is valid. Update the token value, keeping the *same* series number.
                log.debug("Refreshing persistent login token for user '{}', series '{}'", login, token.getSeries());

                token.setTokenDate(LocalDate.now());
                token.setTokenValue(RandomUtils.generateRandomAlphanumericString());
                token.setIpAddress(request.getRemoteAddr());
                token.setUserAgent(request.getHeader("User-Agent"));

                boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();
                boolean refreshed;

                try {
                    if (multiTenantEnabled) {
                        refreshed = TenantContext.callWithTenantId(
                            tenantId, () -> persistentTokenService.refresh(token));
                    } else {
                        refreshed = persistentTokenService.refresh(token);
                    }
                } catch (DataAccessException e) {
                    throw new RememberMeAuthenticationException("Autologin failed due to data access problem", e);
                }

                if (!refreshed) {
                    throw new RememberMeAuthenticationException(
                        "Remember-me login was removed while it was refreshed");
                }

                addCookie(
                    token, multiTenantEnabled ? tenantId : TenantContext.getCurrentTenantId(), request, response);

                upgradedTokenCache.put(
                    getUpgradedTokenCacheKey(cookieTokens), new UpgradedRememberMeToken(cookieTokens, login));

                String[] refreshedCookieTokens = {
                    token.getSeries(), token.getTokenValue(), tenantId
                };

                upgradedTokenCache.put(
                    getUpgradedTokenCacheKey(refreshedCookieTokens),
                    new UpgradedRememberMeToken(refreshedCookieTokens, login));
            }

            HttpSession session = request.getSession();

            session.setAttribute(TenantConstants.CURRENT_TENANT_ID, tenantId);

            request.setAttribute(AUTO_LOGIN_TENANT_ID_ATTRIBUTE, tenantId);

            return loadUserDetails(tenantId, login);
        } finally {
            LOCK.unlock();
        }
    }

    @Override
    protected Authentication createSuccessfulAuthentication(HttpServletRequest request, UserDetails user) {
        Authentication authentication = super.createSuccessfulAuthentication(request, user);

        if (authentication instanceof AbstractAuthenticationToken abstractAuthenticationToken &&
            request.getAttribute(AUTO_LOGIN_TENANT_ID_ATTRIBUTE) instanceof String tenantId) {

            abstractAuthenticationToken.setDetails(new TenantWebAuthenticationDetails(request, tenantId));
        }

        return authentication;
    }

    @Override
    public void loginSuccess(
        HttpServletRequest request, HttpServletResponse response, Authentication successfulAuthentication) {

        clearPendingRememberMe(request);

        super.loginSuccess(request, response, successfulAuthentication);
    }

    @Override
    public void onTwoFactorSuccess(
        HttpServletRequest request, HttpServletResponse response, Authentication successfulAuthentication) {

        if (clearPendingRememberMe(request)) {
            createPersistentLogin(request, response, successfulAuthentication, true);
        }
    }

    @Override
    protected void onLoginSuccess(
        HttpServletRequest request, HttpServletResponse response, Authentication successfulAuthentication) {

        createPersistentLogin(request, response, successfulAuthentication, false);
    }

    private UserDetails loadUserDetails(String tenantId, String login) {
        UserDetailsService userDetailsService = getUserDetailsService();

        try {
            if (userDetailsService instanceof LoginUserDetailsLoader loginUserDetailsLoader) {
                return loginUserDetailsLoader.loadUserByLogin(tenantId, login);
            }

            return userDetailsService.loadUserByUsername(login);
        } catch (UserNotActivatedException userNotActivatedException) {
            throw new RememberMeAuthenticationException(
                "Remember-me login of a user who is not activated", userNotActivatedException);
        }
    }

    private static boolean clearPendingRememberMe(HttpServletRequest request) {
        HttpSession session = request.getSession(false);

        if (session == null || session.getAttribute(REMEMBER_ME_PENDING_ATTRIBUTE) == null) {
            return false;
        }

        session.removeAttribute(REMEMBER_ME_PENDING_ATTRIBUTE);

        return true;
    }

    private void createPersistentLogin(
        HttpServletRequest request, HttpServletResponse response, Authentication successfulAuthentication,
        boolean twoFactorVerified) {

        String login = successfulAuthentication.getName();

        log.debug("Creating new persistent login for user {}", login);

        boolean multiTenantEnabled = tenantService.isMultiTenantEnabled();

        String tenantId = multiTenantEnabled
            ? fetchAuthenticatedTenantId(request, successfulAuthentication, login).orElse(null) : null;

        if (multiTenantEnabled && tenantId == null) {
            log.warn("Skipping the persistent login for user {}: its tenant could not be determined", login);

            return;
        }

        Optional<User> optionalUser;

        if (multiTenantEnabled) {
            optionalUser = TenantContext.callWithTenantId(tenantId, () -> fetchStoredUser(login));
        } else {
            optionalUser = fetchStoredUser(login);
        }

        User user = optionalUser.orElseThrow(
            () -> new UsernameNotFoundException("User " + login + " was not found in the database"));

        if (!twoFactorVerified && isTwoFactorRequired(user)) {
            HttpSession session = request.getSession();

            session.setAttribute(REMEMBER_ME_PENDING_ATTRIBUTE, Boolean.TRUE);

            return;
        }

        PersistentToken token = new PersistentToken();

        token.setNew(true);
        token.setSeries(RandomUtils.generateRandomAlphanumericString());
        token.setUser(user);
        token.setTokenValue(RandomUtils.generateRandomAlphanumericString());
        token.setTokenDate(LocalDate.now());
        token.setIpAddress(request.getRemoteAddr());
        token.setTwoFactorVerified(twoFactorVerified);
        token.setUserAgent(request.getHeader("User-Agent"));

        try {
            if (multiTenantEnabled) {
                TenantContext.runWithTenantId(tenantId, () -> {
                    persistentTokenService.save(token);

                    addCookie(token, TenantContext.getCurrentTenantId(), request, response);

                    request.setAttribute(
                        ISSUED_TOKEN_ATTRIBUTE, new IssuedToken(token.getSeries(), TenantContext.getCurrentTenantId()));
                });
            } else {
                persistentTokenService.save(token);

                addCookie(token, TenantContext.getCurrentTenantId(), request, response);

                request.setAttribute(
                    ISSUED_TOKEN_ATTRIBUTE, new IssuedToken(token.getSeries(), TenantContext.getCurrentTenantId()));
            }
        } catch (DataAccessException e) {
            log.error("Failed to save persistent token ", e);
        }
    }

    @Override
    protected void onLoginFail(HttpServletRequest request, HttpServletResponse response) {
        if (!(request.getAttribute(ISSUED_TOKEN_ATTRIBUTE) instanceof IssuedToken issuedToken)) {
            return;
        }

        request.removeAttribute(ISSUED_TOKEN_ATTRIBUTE);

        if (tenantService.isMultiTenantEnabled()) {
            TenantContext.runWithTenantId(
                issuedToken.tenantId(), () -> persistentTokenService.delete(issuedToken.series()));
        } else {
            persistentTokenService.delete(issuedToken.series());
        }
    }

    /**
     * When logout occurs, only invalidate the current token, and not all user sessions.
     * <p>
     * The standard Spring Security implementations are too basic: they invalidate all tokens for the current user, so
     * when he logs out from one browser, all his other sessions are destroyed.
     *
     * @param request        the request.
     * @param response       the response.
     * @param authentication the authentication.
     */
    @Override
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        String rememberMeCookie = extractRememberMeCookie(request);

        if (rememberMeCookie != null && !rememberMeCookie.isEmpty()) {
            try {
                String[] cookieTokens = decodeCookie(rememberMeCookie);

                String tenantId = cookieTokens[2];
                PersistentToken token = getPersistentToken(cookieTokens);

                if (tenantService.isMultiTenantEnabled()) {
                    TenantContext.runWithTenantId(tenantId, () -> persistentTokenService.delete(token.getSeries()));
                } else {
                    persistentTokenService.delete(token.getSeries());
                }
            } catch (InvalidCookieException ice) {
                log.info("Invalid cookie, no persistent token could be deleted", ice);
            } catch (RememberMeAuthenticationException rmae) {
                log.debug("No persistent token found, so no token could be deleted", rmae);
            }
        }

        super.logout(request, response, authentication);
    }

    /**
     * Validate the token and return it.
     */
    private PersistentToken getPersistentToken(String[] cookieTokens) {
        if (cookieTokens.length != 3) {
            throw new InvalidCookieException(
                "Cookie token did not contain " + 3 + " tokens, but contained '" + Arrays.asList(cookieTokens) + "'");
        }

        String presentedSeries = cookieTokens[0];
        String presentedToken = cookieTokens[1];
        String tenantId = cookieTokens[2];

        Optional<PersistentToken> optionalToken;

        if (tenantService.isMultiTenantEnabled()) {
            try {
                optionalToken = TenantContext.callWithTenantId(
                    tenantId, () -> persistentTokenService.fetchPersistentToken(presentedSeries));
            } catch (RuntimeException exception) {
                if (InactiveTenantException.isCauseOf(exception)) {
                    // Makes Spring Security clear the cookie, which would otherwise fail every request of this browser.

                    throw new RememberMeAuthenticationException("The tenant of the token is inactive", exception);
                }

                throw exception;
            }
        } else {
            optionalToken = persistentTokenService.fetchPersistentToken(presentedSeries);
        }

        if (optionalToken.isEmpty()) {
            // No series match, so we can't authenticate using this cookie
            throw new RememberMeAuthenticationException("No persistent token found for series id: " + presentedSeries);
        }

        PersistentToken token = optionalToken.orElseThrow();

        if (!presentedToken.equals(token.getTokenValue())) {
            // Token doesn't match series value. Delete this session and throw an exception.
            if (tenantService.isMultiTenantEnabled()) {
                TenantContext.runWithTenantId(tenantId, () -> persistentTokenService.delete(token.getSeries()));
            } else {
                persistentTokenService.delete(token.getSeries());
            }

            throw new CookieTheftException(
                "Invalid remember-me token (Series/token) mismatch. Implies previous cookie theft attack.");
        }

        LocalDate tokenDate = token.getTokenDate()
            .plusDays(TOKEN_VALIDITY_DAYS);

        if (tokenDate.isBefore(LocalDate.now())) {
            if (tenantService.isMultiTenantEnabled()) {
                TenantContext.runWithTenantId(tenantId, () -> persistentTokenService.delete(token.getSeries()));
            } else {
                persistentTokenService.delete(token.getSeries());
            }

            throw new RememberMeAuthenticationException("Remember-me login has expired");
        }

        return token;
    }

    private static String getUpgradedTokenCacheKey(String[] cookieTokens) {
        if (cookieTokens.length < 2) {
            return cookieTokens[0];
        }

        return cookieTokens[0] + ":" + cookieTokens[1];
    }

    private void deletePersistentToken(PersistentToken token, String tenantId) {
        if (tenantService.isMultiTenantEnabled()) {
            TenantContext.runWithTenantId(tenantId, () -> persistentTokenService.delete(token.getSeries()));
        } else {
            persistentTokenService.delete(token.getSeries());
        }
    }

    private Optional<User> fetchStoredUser(String login) {
        return getUserService().fetchUserByLogin(login)
            .flatMap(cachedUser -> getUserService().fetchUser(Objects.requireNonNull(cachedUser.getId())));
    }

    private void addCookie(
        PersistentToken token, String tenantId, HttpServletRequest request, HttpServletResponse response) {

        setCookie(
            new String[] {
                token.getSeries(), token.getTokenValue(), tenantId
            },
            TOKEN_VALIDITY_SECONDS, request, response);
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }

    private UserService getUserService() {
        if (userService == null) {
            userService = applicationContext.getBean(UserService.class);
        }

        return userService;
    }

    private boolean isTwoFactorRequired(User user) {
        return user.isTotpEnabled() && twoFactorAuthenticationCustomizerProvider.getIfAvailable() != null;
    }

    private Optional<String> fetchAuthenticatedTenantId(
        HttpServletRequest request, Authentication authentication, String login) {

        if (authentication.getPrincipal() instanceof TenantUser tenantUser) {
            return Optional.of(tenantUser.getTenantId());
        }

        HttpSession session = request.getSession(false);

        if (session != null && session.getAttribute(TenantConstants.CURRENT_TENANT_ID) instanceof String tenantId) {
            return Optional.of(tenantId);
        }

        List<String> tenantIds = tenantService.getTenantIdsByUserLogin(login);

        if (tenantIds.size() == 1) {
            return Optional.of(tenantIds.getFirst());
        }

        return Optional.empty();
    }

    private record IssuedToken(String series, String tenantId) {
    }

    private record UpgradedRememberMeToken(String[] upgradedToken, String userLogin) implements Serializable {

        String getUserLoginIfValid(String[] currentToken) {
            if (Arrays.equals(currentToken, this.upgradedToken)) {
                return this.userLogin;
            }

            return null;
        }
    }
}
