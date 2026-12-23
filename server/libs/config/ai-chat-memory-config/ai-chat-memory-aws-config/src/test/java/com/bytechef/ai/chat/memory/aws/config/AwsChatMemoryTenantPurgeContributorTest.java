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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectsResponse;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Response;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Error;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.paginators.ListObjectsV2Iterable;

/**
 * @author Ivica Cardic
 */
class AwsChatMemoryTenantPurgeContributorTest {

    private final S3Client s3Client = mock(S3Client.class);
    private final AwsChatMemoryTenantPurgeContributor awsChatMemoryTenantPurgeContributor =
        new AwsChatMemoryTenantPurgeContributor(s3Client, "memory", "session");

    @BeforeEach
    void beforeEach() {
        when(s3Client.listObjectsV2Paginator(any(ListObjectsV2Request.class))).thenAnswer(
            invocation -> new ListObjectsV2Iterable(s3Client, invocation.getArgument(0)));
        when(s3Client.deleteObjects(any(DeleteObjectsRequest.class))).thenReturn(
            DeleteObjectsResponse.builder()
                .build());
    }

    @Test
    void testPurgeEmptiesAndDeletesBothBuckets() {
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class))).thenAnswer(invocation -> {
            ListObjectsV2Request listObjectsV2Request = invocation.getArgument(0);

            boolean firstPage = listObjectsV2Request.continuationToken() == null;

            return ListObjectsV2Response.builder()
                .contents(
                    S3Object.builder()
                        .key(firstPage ? "first" : "second")
                        .build())
                .isTruncated(firstPage)
                .nextContinuationToken(firstPage ? "next" : null)
                .build();
        });

        awsChatMemoryTenantPurgeContributor.purge("000001");

        verify(s3Client, times(4)).deleteObjects(any(DeleteObjectsRequest.class));

        assertThat(getDeletedBuckets()).containsExactly("memory-000001", "session-000001");
    }

    @Test
    void testPurgeSkipsABucketThatDoesNotExist() {
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class)))
            .thenThrow(
                NoSuchBucketException.builder()
                    .build())
            .thenReturn(
                ListObjectsV2Response.builder()
                    .build());

        awsChatMemoryTenantPurgeContributor.purge("000001");

        assertThat(getDeletedBuckets()).containsExactly("session-000001");
    }

    @Test
    void testPurgeFailsWhenS3KeepsAnObject() {
        when(s3Client.listObjectsV2(any(ListObjectsV2Request.class))).thenReturn(
            ListObjectsV2Response.builder()
                .contents(
                    S3Object.builder()
                        .key("first")
                        .build())
                .build());
        when(s3Client.deleteObjects(any(DeleteObjectsRequest.class))).thenReturn(
            DeleteObjectsResponse.builder()
                .errors(
                    S3Error.builder()
                        .code("AccessDenied")
                        .build())
                .build());

        assertThatThrownBy(() -> awsChatMemoryTenantPurgeContributor.purge("000001"))
            .hasMessageContaining("AccessDenied");

        verify(s3Client, never()).deleteBucket(any(DeleteBucketRequest.class));
    }

    private List<String> getDeletedBuckets() {
        ArgumentCaptor<DeleteBucketRequest> argumentCaptor = ArgumentCaptor.forClass(DeleteBucketRequest.class);

        verify(s3Client, atLeastOnce()).deleteBucket(argumentCaptor.capture());

        return argumentCaptor.getAllValues()
            .stream()
            .map(DeleteBucketRequest::bucket)
            .toList();
    }
}
