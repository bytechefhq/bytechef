/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.service;

import com.bytechef.automation.configuration.domain.TemplateType;
import com.bytechef.automation.configuration.exception.ProjectErrorType;
import com.bytechef.ee.automation.configuration.domain.OrganizationTemplate;
import com.bytechef.ee.automation.configuration.exception.OrganizationTemplateErrorType;
import com.bytechef.ee.automation.configuration.file.storage.OrganizationTemplateFileStorage;
import com.bytechef.ee.automation.configuration.repository.OrganizationTemplateRepository;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.exception.NotFoundException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class OrganizationTemplateServiceImpl implements OrganizationTemplateService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationTemplateServiceImpl.class);

    private static final int MAX_LOG_LENGTH = 200;

    private final OrganizationTemplateFileStorage organizationTemplateFileStorage;
    private final OrganizationTemplateRepository organizationTemplateRepository;

    @SuppressFBWarnings("EI")
    public OrganizationTemplateServiceImpl(
        OrganizationTemplateFileStorage organizationTemplateFileStorage,
        OrganizationTemplateRepository organizationTemplateRepository) {

        this.organizationTemplateFileStorage = organizationTemplateFileStorage;
        this.organizationTemplateRepository = organizationTemplateRepository;
    }

    @Override
    public OrganizationTemplate create(OrganizationTemplate organizationTemplate, byte[] data) {
        if (organizationTemplate.getType() == TemplateType.WORKFLOW &&
            organizationTemplate.getSourceWorkflowUuid() == null) {

            throw new IllegalArgumentException("A workflow organization template requires a source workflow uuid");
        }

        if (organizationTemplate.getUuid() == null) {
            organizationTemplate.setUuid(UUID.randomUUID());
        }

        if (organizationTemplate.getSnapshotDate() == null) {
            organizationTemplate.setSnapshotDate(Instant.now());
        }

        organizationTemplate.setDescription(Objects.requireNonNullElse(organizationTemplate.getDescription(), ""));
        organizationTemplate.setTemplate(storeTemplateFile(organizationTemplate.getUuid(), data));

        return organizationTemplateRepository.save(organizationTemplate);
    }

    @Override
    public void delete(long id) {
        OrganizationTemplate organizationTemplate = getOrganizationTemplate(id);

        organizationTemplateRepository.delete(organizationTemplate);

        deleteFileAfterCommit(organizationTemplate.getTemplate());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OrganizationTemplate> fetchBySource(
        TemplateType type, long sourceProjectId, @Nullable UUID sourceWorkflowUuid) {

        if (type == TemplateType.PROJECT) {
            return organizationTemplateRepository.findByTypeAndSourceProjectId(type.name(), sourceProjectId);
        }

        if (sourceWorkflowUuid == null) {
            throw new IllegalArgumentException("A workflow organization template requires a source workflow uuid");
        }

        return organizationTemplateRepository.findByTypeAndSourceProjectIdAndSourceWorkflowUuid(
            type.name(), sourceProjectId, sourceWorkflowUuid);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OrganizationTemplate> fetchOrganizationTemplate(UUID uuid) {
        return organizationTemplateRepository.findByUuid(uuid);
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationTemplate getOrganizationTemplate(UUID uuid) {
        return organizationTemplateRepository.findByUuid(uuid)
            .orElseThrow(() -> new NotFoundException(
                "Organization template uuid=%s not found".formatted(uuid),
                ProjectErrorType.ORGANIZATION_TEMPLATE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public List<OrganizationTemplate> getOrganizationTemplates(TemplateType type) {
        return organizationTemplateRepository.findAllByTypeOrderByName(type.name());
    }

    @Override
    @Transactional(readOnly = true)
    public byte[] getTemplateData(OrganizationTemplate organizationTemplate) {
        try {
            return organizationTemplateFileStorage.readFileToBytes(organizationTemplate.getTemplate());
        } catch (RuntimeException exception) {
            log.error(
                "Failed to read organization template file, uuid={}, error={}", organizationTemplate.getUuid(),
                toLogMessage(exception));

            throw new ConfigurationException(
                "The template content could not be read. Try again. If it keeps failing, ask an organization admin to "
                    +
                    "republish or remove the template.",
                OrganizationTemplateErrorType.TEMPLATE_NOT_READABLE);
        }
    }

    @Override
    public OrganizationTemplate replaceSnapshot(
        long id, byte[] data, int sourceProjectVersion, List<String> componentNames, int workflowCount) {

        OrganizationTemplate organizationTemplate = getOrganizationTemplate(id);

        FileEntry oldFileEntry = organizationTemplate.getTemplate();

        organizationTemplate.setTemplate(storeTemplateFile(organizationTemplate.getUuid(), data));
        organizationTemplate.setSourceProjectVersion(sourceProjectVersion);
        organizationTemplate.setComponentNames(componentNames);
        organizationTemplate.setWorkflowCount(workflowCount);
        organizationTemplate.setSnapshotDate(Instant.now());

        deleteFileAfterCommit(oldFileEntry);

        return organizationTemplateRepository.save(organizationTemplate);
    }

    @Override
    public OrganizationTemplate updateDetails(
        long id, String name, @Nullable String description, @Nullable List<String> categories) {

        OrganizationTemplate organizationTemplate = getOrganizationTemplate(id);

        organizationTemplate.setName(name);
        organizationTemplate.setDescription(Objects.requireNonNullElse(description, ""));
        organizationTemplate.setCategories(categories);

        return organizationTemplateRepository.save(organizationTemplate);
    }

    private void deleteFile(FileEntry fileEntry) {
        try {
            organizationTemplateFileStorage.deleteFile(fileEntry);
        } catch (RuntimeException exception) {
            log.error(
                "Failed to delete organization template file, name={}, url={}, error={}", fileEntry.getName(),
                StringUtils.abbreviate(fileEntry.getUrl(), MAX_LOG_LENGTH), toLogMessage(exception));
        }
    }

    private void deleteFileAfterCommit(FileEntry fileEntry) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                deleteFile(fileEntry);
            }
        });
    }

    private OrganizationTemplate getOrganizationTemplate(long id) {
        return organizationTemplateRepository.findById(id)
            .orElseThrow(() -> new NotFoundException(
                "Organization template id=%s not found".formatted(id),
                ProjectErrorType.ORGANIZATION_TEMPLATE_NOT_FOUND));
    }

    private FileEntry storeTemplateFile(UUID uuid, byte[] data) {
        FileEntry fileEntry = organizationTemplateFileStorage.storeFileContent(
            "organization_template_%s.zip".formatted(uuid), data);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteFile(fileEntry);
                } else if (status == STATUS_UNKNOWN) {
                    log.warn(
                        "Kept the organization template file because the commit outcome is unknown, url={}",
                        StringUtils.abbreviate(fileEntry.getUrl(), MAX_LOG_LENGTH));
                }
            }
        });

        return fileEntry;
    }

    private static String toLogMessage(RuntimeException exception) {
        return StringUtils.abbreviate(exception.toString(), MAX_LOG_LENGTH);
    }
}
