/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bytechef.automation.configuration.callback.ProjectCallback;
import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.commons.data.jdbc.converter.FileEntryToStringConverter;
import com.bytechef.commons.data.jdbc.converter.MapWrapperToStringConverter;
import com.bytechef.commons.data.jdbc.converter.StringToFileEntryConverter;
import com.bytechef.commons.data.jdbc.converter.StringToMapWrapperConverter;
import com.bytechef.ee.automation.configuration.config.EmbeddedOwnerContributorsTestConfiguration;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorage;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorageImpl;
import com.bytechef.ee.automation.configuration.repository.OrganizationTemplateRepository;
import com.bytechef.file.storage.filesystem.service.FilesystemFileStorageService;
import com.bytechef.liquibase.config.LiquibaseConfiguration;
import com.bytechef.test.config.jdbc.AbstractIntTestJdbcConfiguration;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import com.bytechef.test.extension.ObjectMapperSetupExtension;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jdbc.repository.config.EnableJdbcAuditing;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@ExtendWith(ObjectMapperSetupExtension.class)
@SpringBootTest(classes = OrganizationTemplateServiceIntTest.Config.class, properties = "bytechef.edition=ee")
@Import(PostgreSQLContainerConfiguration.class)
class OrganizationTemplateServiceIntTest {

    @TempDir
    private static Path tempDirPath;

    @Autowired
    private OrganizationTemplateRepository organizationTemplateRepository;

    @Autowired
    private OrganizationTemplateService organizationTemplateService;

    @Autowired
    private PlatformTransactionManager platformTransactionManager;

    private TransactionTemplate transactionTemplate;

    @BeforeEach
    void beforeEach() {
        organizationTemplateRepository.deleteAll();

        for (Path filePath : getFilePaths()) {
            delete(filePath);
        }

        transactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    @Test
    void testRolledBackCreateLeavesNoFile() {
        transactionTemplate.executeWithoutResult(transactionStatus -> {
            organizationTemplateService.create(createOrganizationTemplate(), toBytes("first"));

            assertThat(getFilePaths()).hasSize(1);

            transactionStatus.setRollbackOnly();
        });

        assertThat(getFilePaths()).isEmpty();
        assertThat(organizationTemplateRepository.findAll()).isEmpty();
    }

    @Test
    void testFailedRowSaveLeavesNoNewFile() {
        OrganizationTemplate organizationTemplate = organizationTemplateService.create(
            createOrganizationTemplate(), toBytes("first"));

        OrganizationTemplate duplicateOrganizationTemplate = createOrganizationTemplate();

        duplicateOrganizationTemplate.setUuid(organizationTemplate.getUuid());

        assertThatThrownBy(
            () -> organizationTemplateService.create(duplicateOrganizationTemplate, toBytes("second")))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThat(getFileContents()).containsExactly("first");
    }

    @Test
    void testCommittedReplaceLeavesOnlyNewFile() {
        OrganizationTemplate organizationTemplate = organizationTemplateService.create(
            createOrganizationTemplate(), toBytes("first"));

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            organizationTemplateService.replaceSnapshot(
                organizationTemplate.getId(), toBytes("second"), 2, List.of("slack"), 1);

            assertThat(getFileContents()).containsExactlyInAnyOrder("first", "second");
        });

        assertThat(getFileContents()).containsExactly("second");
        assertThat(getStoredTemplateContent(organizationTemplate.getUuid())).isEqualTo("second");
    }

    @Test
    void testRolledBackReplaceLeavesOnlyOldFile() {
        OrganizationTemplate organizationTemplate = organizationTemplateService.create(
            createOrganizationTemplate(), toBytes("first"));

        transactionTemplate.executeWithoutResult(transactionStatus -> {
            organizationTemplateService.replaceSnapshot(
                organizationTemplate.getId(), toBytes("second"), 2, List.of("slack"), 1);

            transactionStatus.setRollbackOnly();
        });

        assertThat(getFileContents()).containsExactly("first");
        assertThat(getStoredTemplateContent(organizationTemplate.getUuid())).isEqualTo("first");
    }

    @Test
    void testDeleteRemovesRowAndFile() {
        OrganizationTemplate organizationTemplate = organizationTemplateService.create(
            createOrganizationTemplate(), toBytes("first"));

        organizationTemplateService.delete(organizationTemplate.getId());

        assertThat(getFilePaths()).isEmpty();
        assertThat(organizationTemplateRepository.findAll()).isEmpty();
    }

    private String getStoredTemplateContent(UUID uuid) {
        OrganizationTemplate organizationTemplate = organizationTemplateService.getOrganizationTemplate(uuid);

        return new String(organizationTemplateService.getTemplateData(organizationTemplate), StandardCharsets.UTF_8);
    }

    private static OrganizationTemplate createOrganizationTemplate() {
        return OrganizationTemplate.builder()
            .type(TemplateType.PROJECT)
            .name("Lead routing")
            .description("Routes leads")
            .sourceProjectVersion(1)
            .workflowCount(1)
            .build();
    }

    private static void delete(Path filePath) {
        try {
            Files.delete(filePath);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static List<String> getFileContents() {
        return getFilePaths()
            .stream()
            .map(OrganizationTemplateServiceIntTest::readString)
            .toList();
    }

    private static List<Path> getFilePaths() {
        try (Stream<Path> paths = Files.walk(tempDirPath)) {
            return paths.filter(Files::isRegularFile)
                .toList();
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static String readString(Path filePath) {
        try {
            return Files.readString(filePath);
        } catch (IOException ioException) {
            throw new UncheckedIOException(ioException);
        }
    }

    private static byte[] toBytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    @EnableAutoConfiguration
    @Import({
        EmbeddedOwnerContributorsTestConfiguration.class, LiquibaseConfiguration.class,
        OrganizationTemplateServiceImpl.class, ProjectCallback.class,
        OrganizationTemplateServiceIntTest.Config.OrganizationTemplateServiceIntTestJdbcConfiguration.class
    })
    @SpringBootConfiguration
    static class Config {

        @Bean
        OrganizationTemplateFileStorage organizationTemplateFileStorage() {
            return new OrganizationTemplateFileStorageImpl(new FilesystemFileStorageService(tempDirPath.toString()));
        }

        @EnableJdbcAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
        static class OrganizationTemplateServiceIntTestJdbcConfiguration extends AbstractIntTestJdbcConfiguration {

            private final ObjectMapper objectMapper;

            @SuppressFBWarnings("EI2")
            OrganizationTemplateServiceIntTestJdbcConfiguration(ObjectMapper objectMapper) {
                this.objectMapper = objectMapper;
            }

            @Override
            protected List<?> userConverters() {
                return List.of(
                    new FileEntryToStringConverter(objectMapper), new MapWrapperToStringConverter(objectMapper),
                    new StringToFileEntryConverter(objectMapper), new StringToMapWrapperConverter(objectMapper));
            }
        }
    }
}
