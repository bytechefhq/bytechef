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

package com.bytechef.platform.user.web.rest;

import com.bytechef.atlas.coordinator.annotation.ConditionalOnCoordinator;
import com.bytechef.platform.user.domain.PersistentToken;
import com.bytechef.platform.user.domain.User;
import com.bytechef.platform.user.dto.AdminUserDTO;
import com.bytechef.platform.user.dto.LinkedAccountDTO;
import com.bytechef.platform.user.dto.MfaSetupDTO;
import com.bytechef.platform.user.dto.PasswordChangeDTO;
import com.bytechef.platform.user.facade.UserAccountFacade;
import com.bytechef.platform.user.facade.UserMfaFacade;
import com.bytechef.platform.user.facade.UserPasswordFacade;
import com.bytechef.platform.user.facade.UserRegistrationFacade;
import com.bytechef.platform.user.web.rest.vm.KeyAndPasswordVM;
import com.bytechef.platform.user.web.rest.vm.ManagedUserVM;
import com.bytechef.security.web.authentication.SessionLoginUpdater;
import com.bytechef.security.web.oauth2.SocialAccountLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for managing the current user's account.
 *
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("/api")
@ConditionalOnCoordinator
public class AccountController {

    private static final Logger log = LoggerFactory.getLogger(AccountController.class);

    private final UserAccountFacade userAccountFacade;
    private final UserMfaFacade userMfaFacade;
    private final UserPasswordFacade userPasswordFacade;
    private final UserRegistrationFacade userRegistrationFacade;

    @SuppressFBWarnings("EI")
    public AccountController(
        UserAccountFacade userAccountFacade, UserMfaFacade userMfaFacade,
        UserPasswordFacade userPasswordFacade, UserRegistrationFacade userRegistrationFacade) {

        this.userAccountFacade = userAccountFacade;
        this.userMfaFacade = userMfaFacade;
        this.userPasswordFacade = userPasswordFacade;
        this.userRegistrationFacade = userRegistrationFacade;
    }

    /**
     * {@code POST  /register} : register the user.
     *
     * @param managedUserVM the managed user View Model.
     * @throws InvalidPasswordException  {@code 400 (Bad Request)} if the password is incorrect.
     * @throws InvalidEmailException     {@code 400 (Bad Request)} if the email is invalid or its domain is rejected by
     *                                   the sign-up webhook.
     * @throws EmailAlreadyUsedException {@code 400 (Bad Request)} if the email is already used.
     * @throws LoginAlreadyUsedException {@code 400 (Bad Request)} if the login is already used.
     */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void registerAccount(@Valid @RequestBody ManagedUserVM managedUserVM) {
        userRegistrationFacade.registerUser(managedUserVM, managedUserVM.getPassword());
    }

    @PostMapping("/send-activation-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void sendActivationEmail(@RequestBody String email) {
        userRegistrationFacade.sendActivationEmail(email);
    }

    /**
     * {@code POST  /account/accept-invitation} : set the password of an invited user and activate the account.
     *
     * @param keyAndPassword the activation key from the invitation email and the new password.
     * @throws InvalidPasswordException {@code 400 (Bad Request)} if the password is incorrect.
     * @throws AccountResourceException {@code 500 (Internal Server Error)} if no pending invitation holds the key.
     */
    @PostMapping("/account/accept-invitation")
    public void acceptInvitation(@RequestBody KeyAndPasswordVM keyAndPassword) {
        userRegistrationFacade.acceptInvitation(keyAndPassword.getKey(), keyAndPassword.getNewPassword());
    }

    /**
     * {@code GET  /activate} : activate the registered user.
     *
     * @param key the activation key.
     * @throws AccountResourceException {@code 500 (Internal Server Error)} if the user couldn't be activated.
     */
    @GetMapping("/activate")
    public void activateAccount(@RequestParam(value = "key") String key) {
        userRegistrationFacade.activateRegistration(key);
    }

    /**
     * {@code GET  /authenticate} : check if the user is authenticated, and return its login.
     *
     * @param request the HTTP request.
     * @return the login if the user is authenticated.
     */
    @GetMapping("/authenticate")
    public String isAuthenticated(HttpServletRequest request) {
        log.debug("REST request to check if the current user is authenticated");

        return request.getRemoteUser();
    }

    /**
     * {@code GET  /account} : get the current user.
     *
     * @return the current user.
     * @throws AccountResourceException {@code 500 (Internal Server Error)} if the user couldn't be returned.
     */
    @GetMapping("/account")
    public AdminUserDTO getAccount() {
        return userAccountFacade.getAccount();
    }

    /**
     * {@code GET /account/linked-accounts} : get the current user's linked provider information.
     */
    @GetMapping("/account/linked-accounts")
    public LinkedAccountDTO getLinkedAccounts() {
        return userAccountFacade.getLinkedAccount();
    }

    /**
     * {@code DELETE /account/linked-accounts/{provider}} : unlink the current user from the specified provider.
     */
    @DeleteMapping("/account/linked-accounts/{provider}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlinkProvider(@PathVariable String provider) {
        userAccountFacade.unlinkProvider(provider);
    }

    @PostMapping("/account/linked-accounts/{provider}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void permitProviderLink(@PathVariable String provider, HttpServletRequest request) {
        SocialAccountLink.permit(request, provider);
    }

    @PostMapping("/account/email-change/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmailChange(
        @RequestBody EmailChangeConfirmRequest emailChangeConfirmRequest, HttpServletRequest request,
        HttpServletResponse response) {

        User user = userAccountFacade.confirmEmailChange(emailChangeConfirmRequest.key());

        SessionLoginUpdater.updateLogin(request, response, user.getLogin());
    }

    @PostMapping("/account/email-change/resend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resendEmailChange() {
        userAccountFacade.resendEmailChange();
    }

    @DeleteMapping("/account/email-change")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelEmailChange() {
        userAccountFacade.cancelEmailChange();
    }

    @PostMapping("/account/mfa/setup")
    public MfaSetupDTO setupMfa() {
        return userMfaFacade.setupMfa();
    }

    @PostMapping("/account/mfa/enable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enableMfa(@RequestBody MfaVerifyRequest mfaVerifyRequest) {
        userMfaFacade.enableMfa(mfaVerifyRequest.code());
    }

    @PostMapping("/account/mfa/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disableMfa(@RequestBody MfaDisableRequest mfaDisableRequest) {
        userMfaFacade.disableMfa(mfaDisableRequest.code(), mfaDisableRequest.password());
    }

    @GetMapping("/account/mfa/status")
    public MfaStatusResponse getMfaStatus() {
        return new MfaStatusResponse(userMfaFacade.isMfaEnabled());
    }

    /**
     * {@code POST  /account} : update the current user information.
     *
     * @param userDTO the current user information.
     * @throws EmailAlreadyUsedException {@code 400 (Bad Request)} if the email is already used.
     * @throws AccountResourceException  {@code 500 (Internal Server Error)} if the user login wasn't found.
     */
    @PostMapping("/account")
    public void saveAccount(
        @Valid @RequestBody AdminUserDTO userDTO, HttpServletRequest request, HttpServletResponse response) {

        User user = userAccountFacade.updateAccount(userDTO);

        SessionLoginUpdater.updateLogin(request, response, user.getLogin());
    }

    /**
     * {@code POST  /account/change-password} : changes the current user's password.
     *
     * @param passwordChangeDto current and new password.
     * @throws InvalidPasswordException {@code 400 (Bad Request)} if the new password is incorrect.
     */
    @PostMapping(path = "/account/change-password")
    public void changePassword(@RequestBody PasswordChangeDTO passwordChangeDto) {
        userPasswordFacade.changePassword(
            passwordChangeDto.getCurrentPassword(), passwordChangeDto.getNewPassword());
    }

    /**
     * {@code GET  /account/sessions} : get the current open sessions.
     *
     * @return the current open sessions.
     * @throws AccountResourceException {@code 500 (Internal Server Error)} if the current open sessions couldn't be
     *                                  retrieved.
     */
    @GetMapping("/account/sessions")
    public List<PersistentToken> getCurrentSessions() {
        return userAccountFacade.getSessions();
    }

    /**
     * {@code DELETE /account/sessions/{series}} : invalidate an existing session.
     *
     * - You can only delete your own sessions, not any other user's session - If you delete one of your existing
     * sessions, and that you are currently logged in on that session, you will still be able to use that session, until
     * you quit your browser: it does not work in real time (there is no API for that), it only removes the "remember
     * me" cookie - This is also true if you invalidate your current session: you will still be able to use it until you
     * close your browser or that the session times out. But automatic login (the "remember me" cookie) will not work
     * anymore. There is an API to invalidate the current session, but there is no API to check which session uses which
     * cookie.
     *
     * @param series the series of an existing session.
     * @throws IllegalArgumentException if the series couldn't be URL decoded.
     */
    @DeleteMapping("/account/sessions/{series}")
    public void invalidateSession(@PathVariable("series") String series) {
        userAccountFacade.invalidateSession(URLDecoder.decode(series, StandardCharsets.UTF_8));
    }

    /**
     * {@code POST   /account/reset-password/init} : Send an email to reset the password of the user.
     *
     * @param email the mail of the user.
     */
    @PostMapping(path = "/account/reset-password/init")
    public void requestPasswordReset(@RequestBody String email) {
        userPasswordFacade.requestPasswordReset(email);
    }

    /**
     * {@code POST   /account/reset-password/finish} : Finish to reset the password of the user.
     *
     * @param keyAndPassword the generated key and the new password.
     * @throws InvalidPasswordException {@code 400 (Bad Request)} if the password is incorrect.
     * @throws AccountResourceException {@code 500 (Internal Server Error)} if the password could not be reset.
     */
    @PostMapping(path = "/account/reset-password/finish")
    public void finishPasswordReset(@RequestBody KeyAndPasswordVM keyAndPassword) {
        userPasswordFacade.completePasswordReset(keyAndPassword.getKey(), keyAndPassword.getNewPassword());
    }

    record EmailChangeConfirmRequest(String key) {
    }

    record MfaDisableRequest(String code, String password) {
    }

    record MfaStatusResponse(boolean totpEnabled) {
    }

    record MfaVerifyRequest(String code) {
    }
}
