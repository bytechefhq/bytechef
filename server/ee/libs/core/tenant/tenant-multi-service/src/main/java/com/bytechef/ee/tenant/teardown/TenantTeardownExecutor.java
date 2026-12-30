/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.tenant.teardown;

import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.security.util.SecurityUtils;
import com.bytechef.tenant.TenantContext;
import com.bytechef.tenant.access.TenantAccessGuard;
import com.bytechef.tenant.annotation.ConditionalOnMultiTenant;
import com.bytechef.tenant.teardown.TenantPurgeContributor;
import com.bytechef.tenant.teardown.TenantTeardownContributor;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs the {@link TenantTeardownContributor}s and the {@link TenantPurgeContributor}s for one tenant, as the system
 * user and without access to the {@code public} schema.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
@ConditionalOnMultiTenant
public class TenantTeardownExecutor {

    private static final Logger log = LoggerFactory.getLogger(TenantTeardownExecutor.class);

    private final List<TenantPurgeContributor> tenantPurgeContributors;
    private final List<TenantTeardownContributor> tenantTeardownContributors;

    @SuppressFBWarnings("EI")
    public TenantTeardownExecutor(
        List<TenantPurgeContributor> tenantPurgeContributors,
        List<TenantTeardownContributor> tenantTeardownContributors) {

        this.tenantPurgeContributors = tenantPurgeContributors;
        this.tenantTeardownContributors = tenantTeardownContributors;
    }

    /**
     * Runs all purge contributors, also when one fails.
     *
     * @return one line for each contributor that failed
     */
    public List<String> purge(String tenantId) {
        List<String> failures = new ArrayList<>();

        runForTenant(tenantId, () -> {
            for (TenantPurgeContributor tenantPurgeContributor : tenantPurgeContributors) {
                try {
                    tenantPurgeContributor.purge(tenantId);
                } catch (RuntimeException runtimeException) {
                    failures.add(toFailure(tenantPurgeContributor, tenantId, runtimeException));
                }
            }
        });

        return failures;
    }

    /**
     * Runs all teardown contributors, also when one fails.
     */
    public TenantTeardownResult tearDown(String tenantId) {
        List<String> failures = new ArrayList<>();
        List<String> purgeBlockingFailures = new ArrayList<>();

        runForTenant(tenantId, () -> {
            for (TenantTeardownContributor tenantTeardownContributor : tenantTeardownContributors) {
                List<String> contributorFailures;

                try {
                    contributorFailures = tenantTeardownContributor.tearDown();
                } catch (RuntimeException runtimeException) {
                    contributorFailures = List.of(toFailure(tenantTeardownContributor, tenantId, runtimeException));
                }

                failures.addAll(contributorFailures);

                if (tenantTeardownContributor.isRequiredForPurge()) {
                    purgeBlockingFailures.addAll(contributorFailures);
                }
            }
        });

        return new TenantTeardownResult(failures, purgeBlockingFailures);
    }

    private static void runForTenant(String tenantId, Runnable runnable) {
        try {
            TenantAccessGuard.runAsTeardown(
                () -> TenantContext.runWithTenantId(tenantId, () -> SecurityUtils.runAsSystem(() -> {
                    runnable.run();

                    return null;
                })));
        } catch (RuntimeException runtimeException) {
            throw runtimeException;
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static String toFailure(Object contributor, String tenantId, RuntimeException runtimeException) {
        Class<?> contributorClass = contributor.getClass();

        log.error("{} failed for tenant {}", contributorClass.getSimpleName(), tenantId, runtimeException);

        return contributorClass.getSimpleName() + ": " + runtimeException.getMessage();
    }

    /**
     * @param failures              one line for each thing that could not be stopped
     * @param purgeBlockingFailures those of the {@code failures} that forbid to delete the tenant's data
     */
    public record TenantTeardownResult(List<String> failures, List<String> purgeBlockingFailures) {

        public TenantTeardownResult {
            failures = List.copyOf(failures);
            purgeBlockingFailures = List.copyOf(purgeBlockingFailures);
        }
    }
}
