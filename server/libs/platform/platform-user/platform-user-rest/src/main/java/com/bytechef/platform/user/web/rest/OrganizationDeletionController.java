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
import com.bytechef.platform.user.facade.OrganizationDeletionFacade;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.rememberme.AbstractRememberMeServices;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author Ivica Cardic
 */
@RestController
@RequestMapping("/api/account/organization")
@ConditionalOnCoordinator
public class OrganizationDeletionController {

    private final OrganizationDeletionFacade organizationDeletionFacade;

    @SuppressFBWarnings("EI")
    public OrganizationDeletionController(OrganizationDeletionFacade organizationDeletionFacade) {
        this.organizationDeletionFacade = organizationDeletionFacade;
    }

    /**
     * {@code POST  /account/organization/delete} : request the deletion of the organization of the current user and
     * sign the user out.
     */
    @PostMapping("/delete")
    public OrganizationDeletionResponse requestDeletion(
        @RequestBody OrganizationDeletionRequest organizationDeletionRequest, HttpServletRequest httpServletRequest,
        HttpServletResponse httpServletResponse) {

        Instant purgeAfter = organizationDeletionFacade.requestDeletion(
            organizationDeletionRequest.confirmation(), organizationDeletionRequest.password());

        signOut(httpServletRequest, httpServletResponse);

        return new OrganizationDeletionResponse(purgeAfter);
    }

    /**
     * Clears the remember-me cookie instead of using the remember-me services, which delete the token of the user from
     * the database: the tenant is refused there already.
     */
    private static void signOut(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse) {
        SecurityContextLogoutHandler securityContextLogoutHandler = new SecurityContextLogoutHandler();

        securityContextLogoutHandler.logout(httpServletRequest, httpServletResponse, null);

        CookieClearingLogoutHandler cookieClearingLogoutHandler = new CookieClearingLogoutHandler(
            AbstractRememberMeServices.SPRING_SECURITY_REMEMBER_ME_COOKIE_KEY);

        cookieClearingLogoutHandler.logout(httpServletRequest, httpServletResponse, null);
    }

    public record OrganizationDeletionRequest(@Nullable String confirmation, @Nullable String password) {

        @Override
        public String toString() {
            return "OrganizationDeletionRequest{confirmation='" + confirmation + "'}";
        }
    }

    public record OrganizationDeletionResponse(Instant purgeAfter) {
    }
}
