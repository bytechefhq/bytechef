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

package com.bytechef.tenant.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author Ivica Cardic
 */
public final class TenantBucketNameUtils {

    private static final int BUCKET_NAME_HASH_LENGTH = 16;
    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");
    private static final Pattern INVALID_BUCKET_NAME_CHARACTERS = Pattern.compile("[^a-z0-9-]+");
    private static final int MAX_BUCKET_NAME_LENGTH = 63;
    private static final Pattern VALID_BUCKET_NAME = Pattern.compile("^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$");

    private TenantBucketNameUtils() {
    }

    /**
     * Returns the name of the bucket that holds the tenant's data. A name that S3 would refuse is shortened and
     * cleaned, and gets a hash of the original name so that two tenants never share a bucket.
     */
    public static String toBucketName(String bucketPrefix, String tenantId) {
        String bucketName = bucketPrefix + "-" + tenantId;

        Matcher validBucketNameMatcher = VALID_BUCKET_NAME.matcher(bucketName);

        if (validBucketNameMatcher.matches()) {
            return bucketName;
        }

        String hash = HexFormat.of()
            .formatHex(sha256(bucketName))
            .substring(0, BUCKET_NAME_HASH_LENGTH);

        String sanitizedBucketName = INVALID_BUCKET_NAME_CHARACTERS.matcher(bucketName.toLowerCase(Locale.ROOT))
            .replaceAll("-");

        int maxBaseLength = MAX_BUCKET_NAME_LENGTH - BUCKET_NAME_HASH_LENGTH - 1;

        if (sanitizedBucketName.length() > maxBaseLength) {
            sanitizedBucketName = sanitizedBucketName.substring(0, maxBaseLength);
        }

        sanitizedBucketName = EDGE_HYPHENS.matcher(sanitizedBucketName)
            .replaceAll("");

        return sanitizedBucketName.isEmpty() ? hash : sanitizedBucketName + "-" + hash;
    }

    private static byte[] sha256(String value) {
        try {
            MessageDigest messageDigest = MessageDigest.getInstance("SHA-256");

            return messageDigest.digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException noSuchAlgorithmException) {
            throw new IllegalStateException("SHA-256 is not available", noSuchAlgorithmException);
        }
    }
}
