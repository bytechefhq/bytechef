/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.service;

import com.bytechef.ee.tenant.repository.TenantRepository;
import com.bytechef.ee.tenant.util.TenantUtils;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.constant.Tenancy;
import com.bytechef.tenant.domain.Tenant;
import com.bytechef.tenant.event.TenantSchemaCreatedEvent;
import com.bytechef.tenant.service.TenantService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.text.DecimalFormat;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import javax.sql.DataSource;
import liquibase.integration.spring.MultiTenantSpringLiquibase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.liquibase.autoconfigure.LiquibaseProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.ResourceLoaderAware;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 * @author Igor Beslic
 */
@Service
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class MultiTenantService implements TenantService, ResourceLoaderAware {

    private static final Logger log = LoggerFactory.getLogger(MultiTenantService.class);

    private static final ReentrantLock LOCK = new ReentrantLock();

    private final DataSource dataSource;
    private final ApplicationEventPublisher eventPublisher;
    private final LiquibaseProperties liquibaseProperties;
    private final TenantRepository tenantRepository;

    private ResourceLoader resourceLoader;

    @SuppressFBWarnings("EI")
    public MultiTenantService(
        DataSource dataSource, ApplicationEventPublisher eventPublisher, LiquibaseProperties liquibaseProperties,
        TenantRepository tenantRepository) {

        this.dataSource = dataSource;
        this.eventPublisher = eventPublisher;
        this.liquibaseProperties = liquibaseProperties;
        this.tenantRepository = tenantRepository;
    }

    @Override
    public String createTenant() {
        try {
            LOCK.lock();

            String tenantId = tenantRepository.findMaxTenantId();

            DecimalFormat decimalFormat = new DecimalFormat("000000");

            tenantId = decimalFormat.format(Integer.parseInt(tenantId) + 1);

            tenantRepository.createTenant(tenantId);

            try {
                loadChangelog(Collections.singletonList(tenantId), Tenancy.MULTITENANT);

                eventPublisher.publishEvent(new TenantSchemaCreatedEvent(tenantId));
            } catch (RuntimeException exception) {
                dropIncompleteTenant(tenantId, exception);

                throw exception;
            }

            log.info("Tenant created: {}", tenantId);

            return tenantId;
        } finally {
            LOCK.unlock();
        }
    }

    public void createTenant(String tenantId) {
        tenantRepository.createTenant(tenantId);
    }

    @Override
    public void deleteTenant(String tenantId) {
        tenantRepository.deleteTenant(tenantId);

        log.info("Tenant deleted: {}", tenantId);
    }

    @Override
    @Transactional(readOnly = true)
    public String getTenantIdByUserActivationKey(String key) {
        return tenantRepository.findTenantIdByUserActivationKey(key);
    }

    @Transactional(readOnly = true)
    public String getTenantIdByOrganizationName(String organizationName) {
        return tenantRepository.findTenantIdByOrganizationName(organizationName);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIdsBySimilarUserEmail(String email) {
        return tenantRepository.findTenantIdsBySimilarUserEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIdsByUserEmail(String email) {
        return tenantRepository.findTenantIdsByUserEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIdsByUserIdentityIncludingPendingDeletion(String identity) {
        return tenantRepository.findTenantIdsByUserIdentityIncludingPendingDeletion(identity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIdsByUserLogin(String login) {
        return tenantRepository.findTenantIdsByUserLogin(login);
    }

    @Override
    @Transactional(readOnly = true)
    public String getTenantIdByUserResetKey(String key) {
        return tenantRepository.findTenantIdByUserResetKey(key);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIds() {
        return tenantRepository.findTenantIds();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getTenantIdsIncludingPendingDeletion() {
        return tenantRepository.findTenantIdsIncludingPendingDeletion();
    }

    @Transactional(readOnly = true)
    public List<Tenant> getTenants() {
        return tenantRepository.findTenants();
    }

    @Override
    public boolean isMultiTenantEnabled() {
        return true;
    }

    @Override
    public void loadChangelog(List<String> tenantIds, Tenancy tenancy) {
        for (String tenantId : tenantIds) {
            TenantContext.runWithTenantId(
                tenantId, () -> TenantAccessGuard.runAsMaintenance(() -> loadChangelog(tenantId, tenancy)));

            log.info("Completed tenant id {} change log", tenantId);
        }
    }

    void loadChangelog(String tenantId, Tenancy tenancy) throws Exception {
        MultiTenantSpringLiquibase multiTenantSpringLiquibase = new MultiTenantSpringLiquibase();

        multiTenantSpringLiquibase.setContexts(getRuntimeContext(tenancy));
        multiTenantSpringLiquibase.setDataSource(dataSource);
        multiTenantSpringLiquibase.setResourceLoader(resourceLoader);
        multiTenantSpringLiquibase.setSchemas(List.of(TenantUtils.getDatabaseSchema(tenantId)));
        multiTenantSpringLiquibase.setChangeLog("classpath:config/liquibase/master.xml");
        multiTenantSpringLiquibase.setDefaultSchema(liquibaseProperties.getDefaultSchema());
        multiTenantSpringLiquibase.setDropFirst(liquibaseProperties.isDropFirst());
        multiTenantSpringLiquibase.setParameters(liquibaseProperties.getParameters());

        multiTenantSpringLiquibase.afterPropertiesSet();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUserIdentity(String identity) {
        tenantRepository.lockUserIdentity(identity);
    }

    @Override
    public void setResourceLoader(ResourceLoader resourceLoader) {
        this.resourceLoader = resourceLoader;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean tenantIdsByUserEmailExist(String email) {
        List<String> tenantIds = tenantRepository.findTenantIdsBySimilarUserEmail(email);

        return !tenantIds.isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean tenantIdsByUserLoginExist(String email) {
        List<String> tenantIds = tenantRepository.findTenantIdsBySimilarUserLogin(email);

        return !tenantIds.isEmpty();
    }

    private void dropIncompleteTenant(String tenantId, RuntimeException cause) {
        try {
            tenantRepository.deleteTenant(tenantId);
        } catch (RuntimeException exception) {
            cause.addSuppressed(exception);

            log.error("Failed to drop incomplete tenant schema: {}", tenantId, exception);
        }
    }

    private String getRuntimeContext(Tenancy tenancy) {
        if (Objects.nonNull(tenancy)) {
            return tenancy.name()
                .toLowerCase(Locale.ROOT);
        }

        if (Objects.nonNull(liquibaseProperties.getContexts())) {
            return String.join(",", liquibaseProperties.getContexts());
        }

        return null;
    }
}
