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

package com.bytechef.platform.data.table.file.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.testcontainers.containers.localstack.LocalStackContainer.Service.S3;

import com.bytechef.ee.file.storage.aws.service.AwsFileStorageServiceImpl;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.tenant.TenantContext;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import io.awspring.cloud.s3.S3Template;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.regions.providers.AwsRegionProvider;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.S3Object;

/**
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest
@Testcontainers
class DataTableFileStorageIntTest {

    private static final String BUCKET_NAME = String.valueOf(UUID.randomUUID());
    private static final byte[] CONTENT = "content".getBytes(StandardCharsets.UTF_8);
    private static final String DIRECTORY = "data_table_files";
    private static final String FILENAME = "3f0c1a52.png";
    private static final String FIRST_TENANT_ID = "000001";
    private static final String SECOND_TENANT_ID = "000002";

    @Container
    private static final LocalStackContainer localStack = new LocalStackContainer(
        DockerImageName.parse("localstack/localstack:3.0"));

    @Autowired
    private S3Client s3Client;

    @Autowired
    private S3Template s3Template;

    private AwsFileStorageServiceImpl awsFileStorageService;

    private DataTableFileStorage dataTableFileStorage;

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.aws.region.static", localStack::getRegion);
        registry.add("spring.cloud.aws.credentials.access-key", localStack::getAccessKey);
        registry.add("spring.cloud.aws.credentials.secret-key", localStack::getSecretKey);
        registry.add("spring.cloud.aws.s3.endpoint", () -> String.valueOf(localStack.getEndpointOverride(S3)));
    }

    @BeforeAll
    static void beforeAll() throws IOException, InterruptedException {
        localStack.execInContainer("awslocal", "s3", "mb", "s3://" + BUCKET_NAME);
    }

    @BeforeEach
    void beforeEach() {
        awsFileStorageService = new AwsFileStorageServiceImpl(s3Client, s3Template, BUCKET_NAME);

        dataTableFileStorage = new DataTableFileStorageImpl(awsFileStorageService);
    }

    @AfterEach
    void afterEach() {
        for (String key : getKeys()) {
            s3Client.deleteObject(builder -> builder.bucket(BUCKET_NAME)
                .key(key));
        }
    }

    @Test
    void testStoreFileKeepsTheGivenName() {
        FileEntry fileEntry = dataTableFileStorage.storeFile(FILENAME, CONTENT);

        assertThat(fileEntry.getName()).isEqualTo(FILENAME);
        assertThat(getKeys())
            .singleElement()
            .asString()
            .endsWith(DIRECTORY + "/" + FILENAME);
        assertThat(awsFileStorageService.readFileToBytes(DIRECTORY, fileEntry)).isEqualTo(CONTENT);
    }

    @Test
    void testDeleteFileRemovesOnlyTheNamedFile() {
        dataTableFileStorage.storeFile(FILENAME, CONTENT);
        dataTableFileStorage.storeFile(FILENAME + ".png", CONTENT);

        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isTrue();

        assertThat(getKeys())
            .singleElement()
            .asString()
            .endsWith(DIRECTORY + "/" + FILENAME + ".png");
    }

    @Test
    void testDeleteFileOfAMissingFileReportsIt() {
        assertThat(dataTableFileStorage.deleteFile(FILENAME)).isFalse();
    }

    @Test
    void testReadFileReturnsTheStoredContent() {
        FileEntry fileEntry = dataTableFileStorage.storeFile(FILENAME, CONTENT);

        dataTableFileStorage.storeFile("other.png", new byte[] {
            1
        });

        assertThat(dataTableFileStorage.readFile(fileEntry.getName(), fileEntry.getUrl())).isEqualTo(CONTENT);
    }

    @Test
    void testTenantsWithTheSameFilenameKeepTheirOwnFile() {
        byte[] secondContent = "second content".getBytes(StandardCharsets.UTF_8);

        TenantContext.runWithTenantId(
            FIRST_TENANT_ID, () -> dataTableFileStorage.storeFile(FILENAME, CONTENT));

        FileEntry secondFileEntry = TenantContext.callWithTenantId(
            SECOND_TENANT_ID, () -> dataTableFileStorage.storeFile(FILENAME, secondContent));

        assertThat(getKeys()).containsExactlyInAnyOrder(
            FIRST_TENANT_ID + "/" + DIRECTORY + "/" + FILENAME, SECOND_TENANT_ID + "/" + DIRECTORY + "/" + FILENAME);

        TenantContext.runWithTenantId(FIRST_TENANT_ID, () -> dataTableFileStorage.deleteFile(FILENAME));

        assertThat(getKeys()).containsExactly(SECOND_TENANT_ID + "/" + DIRECTORY + "/" + FILENAME);
        assertThat(awsFileStorageService.readFileToBytes(DIRECTORY, secondFileEntry)).isEqualTo(secondContent);
    }

    private List<String> getKeys() {
        ListObjectsV2Request listObjectsV2Request = ListObjectsV2Request.builder()
            .bucket(BUCKET_NAME)
            .build();

        return s3Client.listObjectsV2Paginator(listObjectsV2Request)
            .contents()
            .stream()
            .map(S3Object::key)
            .toList();
    }

    @Configuration
    @ImportAutoConfiguration({
        io.awspring.cloud.autoconfigure.core.AwsAutoConfiguration.class,
        io.awspring.cloud.autoconfigure.core.CredentialsProviderAutoConfiguration.class,
        io.awspring.cloud.autoconfigure.core.RegionProviderAutoConfiguration.class,
        io.awspring.cloud.autoconfigure.s3.S3AutoConfiguration.class
    })
    static class DataTableFileStorageIntTestConfiguration {

        @Bean
        AwsCredentialsProvider awsCredentialsProvider() {
            return () -> AwsBasicCredentials.create(localStack.getAccessKey(), localStack.getSecretKey());
        }

        @Bean
        AwsRegionProvider awsRegionProvider() {
            return () -> Region.US_EAST_1;
        }
    }
}
