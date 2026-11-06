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

package com.bytechef.automation.assetfile.util;

import com.bytechef.commons.util.EncodingUtils;
import com.bytechef.tenant.domain.TenantKey;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public final class AssetFilePublicLinkTokenUtils {

    private static final Pattern TENANT_ID_PATTERN = Pattern.compile("[A-Za-z0-9_]+");

    private AssetFilePublicLinkTokenUtils() {
    }

    public static String generateToken() {
        TenantKey tenantKey = TenantKey.of();

        return EncodingUtils.urlEncodeBase64ToString(EncodingUtils.base64Decode(tenantKey.getKey()));
    }

    public static Optional<String> fetchTenantId(String token) {
        TenantKey tenantKey;

        try {
            tenantKey = TenantKey.parse(
                EncodingUtils.base64EncodeToString(EncodingUtils.urlDecodeBase64FromString(token)));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }

        String key = tenantKey.getKey();
        Matcher matcher = TENANT_ID_PATTERN.matcher(tenantKey.getTenantId());

        if (!key.contains(":") || !matcher.matches()) {
            return Optional.empty();
        }

        return Optional.of(tenantKey.getTenantId());
    }
}
