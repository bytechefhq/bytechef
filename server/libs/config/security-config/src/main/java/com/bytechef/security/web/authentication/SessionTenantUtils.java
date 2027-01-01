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

import com.bytechef.platform.security.web.authentication.TenantPrincipal;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.TenantIdValidator;
import com.bytechef.tenant.constant.TenantConstants;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;

/**
 * @author Ivica Cardic
 */
public final class SessionTenantUtils {

    private SessionTenantUtils() {
    }

    public static String getTenantId(HttpServletRequest request, Authentication authentication) {
        if (authentication.getPrincipal() instanceof TenantPrincipal tenantPrincipal) {
            return tenantPrincipal.getTenantId();
        }

        HttpSession session = request.getSession(false);

        if (session != null && session.getAttribute(TenantConstants.CURRENT_TENANT_ID) instanceof String tenantId &&
            TenantIdValidator.isValid(tenantId)) {

            return tenantId;
        }

        return TenantContext.getCurrentTenantId();
    }
}
