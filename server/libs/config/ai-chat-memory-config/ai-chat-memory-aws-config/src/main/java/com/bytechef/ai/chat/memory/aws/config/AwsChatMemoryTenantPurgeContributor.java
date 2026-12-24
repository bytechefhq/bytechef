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

package com.bytechef.ai.chat.memory.aws.config;

import com.bytechef.tenant.teardown.TenantPurgeContributor;
import com.bytechef.tenant.util.TenantBucketNameUtils;
import com.bytechef.tenant.util.TenantIdUtils;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;

/**
 * Deletes the two buckets a tenant has: the one of {@link TenantRoutingS3ChatMemoryRepository}, and the one in which
 * the built-in chat memory component keeps its sessions.
 *
 * @author Ivica Cardic
 */
class AwsChatMemoryTenantPurgeContributor implements TenantPurgeContributor {

    private static final Logger log = LoggerFactory.getLogger(AwsChatMemoryTenantPurgeContributor.class);

    private final String bucketPrefix;
    private final S3Client s3Client;
    private final @Nullable String sessionBucketPrefix;

    AwsChatMemoryTenantPurgeContributor(
        S3Client s3Client, String bucketPrefix, @Nullable String sessionBucketPrefix) {

        this.bucketPrefix = bucketPrefix;
        this.s3Client = s3Client;
        this.sessionBucketPrefix = sessionBucketPrefix;
    }

    @Override
    public void purge(String tenantId) {
        TenantIdUtils.requireDeletable(tenantId);

        deleteBucket(TenantRoutingS3ChatMemoryRepository.toBucketName(bucketPrefix, tenantId));

        if (StringUtils.isNotBlank(sessionBucketPrefix)) {
            deleteBucket(TenantBucketNameUtils.toBucketName(sessionBucketPrefix, tenantId));
        }
    }

    private void deleteBucket(String bucketName) {
        try {
            deleteObjects(bucketName);

            s3Client.deleteBucket(
                DeleteBucketRequest.builder()
                    .bucket(bucketName)
                    .build());
        } catch (NoSuchBucketException noSuchBucketException) {
            log.debug("S3 bucket {} does not exist", bucketName, noSuchBucketException);
        }
    }

    private void deleteObjects(String bucketName) {
        ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
            .bucket(bucketName)
            .build();

        for (ListObjectsV2Response listObjectsV2Response : s3Client.listObjectsV2Paginator(listObjectsV2Request)) {
            List<ObjectIdentifier> objectIdentifiers = listObjectsV2Response.contents()
                .stream()
                .map(s3Object -> ObjectIdentifier.builder()
                    .key(s3Object.key())
                    .build())
                .toList();

            if (objectIdentifiers.isEmpty()) {
                continue;
            }

            DeleteObjectsResponse deleteObjectsResponse = s3Client.deleteObjects(
                DeleteObjectsRequest.builder()
                    .bucket(bucketName)
                    .delete(
                        Delete.builder()
                            .objects(objectIdentifiers)
                            .quiet(true)
                            .build())
                    .build());

            // S3 answers with success even when it could not delete some of the objects.
            if (deleteObjectsResponse.hasErrors()) {
                throw new IllegalStateException(
                    "Cannot empty S3 bucket " + bucketName + ": " + deleteObjectsResponse.errors());
            }
        }
    }
}
