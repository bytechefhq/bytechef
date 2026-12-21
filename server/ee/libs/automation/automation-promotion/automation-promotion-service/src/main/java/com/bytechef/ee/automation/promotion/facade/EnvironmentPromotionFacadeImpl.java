/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.facade;

import com.bytechef.ee.automation.promotion.audit.EnvironmentPromotionAuditEvents;
import com.bytechef.ee.automation.promotion.audit.EnvironmentPromotionAuditMapper;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionLinkCandidate;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class EnvironmentPromotionFacadeImpl implements EnvironmentPromotionFacade {

    private static final String DATA_TABLE_RESOURCE_TYPE = "DATA_TABLE";
    private static final String KNOWLEDGE_BASE_RESOURCE_TYPE = "KNOWLEDGE_BASE";

    private static final Logger log = LoggerFactory.getLogger(EnvironmentPromotionFacadeImpl.class);

    private final Map<String, EnvironmentPromotionContributor> contributors;
    private final EnvironmentService environmentService;
    private final @Nullable MeterRegistry meterRegistry;

    @SuppressFBWarnings({
        "CT_CONSTRUCTOR_THROW", "EI"
    })
    public EnvironmentPromotionFacadeImpl(
        EnvironmentService environmentService, List<EnvironmentPromotionContributor> contributors,
        ObjectProvider<MeterRegistry> meterRegistryProvider) {

        this.contributors = contributorsByResourceType(contributors);
        this.environmentService = environmentService;
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
    }

    @Override
    public EnvironmentPromotionPreview preview(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId) {

        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        EnvironmentPromotionPreview rootPreview = contributor.preview(sourceId, sourceEnvironment, targetEnvironment);
        List<PromotionDependency> dependencies = contributor.dependencies(
            sourceId, sourceEnvironment, targetEnvironment);

        if (dependencies.isEmpty()) {
            return rootPreview;
        }

        List<PromotionDependency> promotableDependencies = promotableDependencies(dependencies);
        List<String> extraWarnings = new ArrayList<>(skippedDependencyWarnings(dependencies));
        List<DependencyPreview> dependencyPreviews = new ArrayList<>();

        for (PromotionDependency dependency : promotableDependencies) {
            EnvironmentPromotionContributor dependencyContributor = contributor(dependency.resourceType());

            try {
                dependencyPreviews.add(
                    new DependencyPreview(
                        dependency,
                        dependencyContributor.preview(dependency.sourceId(), sourceEnvironment, targetEnvironment)));
            } catch (AccessDeniedException accessDeniedException) {
                extraWarnings.add(
                    "You cannot promote %s \"%s\"; the promotion will fail.".formatted(
                        resourceLabel(dependency.resourceType()), dependency.name()));

                addMissingInTargetWarning(extraWarnings, dependency);
            } catch (ConfigurationException configurationException) {
                extraWarnings.add(
                    "%s cannot be promoted: %s".formatted(
                        dependencyTitle(dependency), configurationException.getMessage()));

                addMissingInTargetWarning(extraWarnings, dependency);
            }
        }

        return mergedPreview(rootPreview, dependencyPreviews, extraWarnings);
    }

    @Override
    @Audited(
        event = EnvironmentPromotionAuditEvents.ENVIRONMENT_PROMOTED, mapper = EnvironmentPromotionAuditMapper.class,
        data = {
            @AuditData(key = "resourceType", value = "#resourceType"),
            @AuditData(key = "sourceId", value = "#sourceId"),
            @AuditData(key = "sourceEnvironmentId", value = "#sourceEnvironmentId"),
            @AuditData(key = "targetEnvironmentId", value = "#targetEnvironmentId"),
            @AuditData(key = "targetId", value = "#result?.targetId"),
            @AuditData(key = "created", value = "#result?.created")
        })
    public EnvironmentPromotionResult promote(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        try {
            EnvironmentPromotionResult result = contributor.promote(
                sourceId, sourceEnvironment, targetEnvironment, connectionMappings,
                expectedDestructiveChangesHash);

            record(resourceType, result.created() ? "created" : "updated");

            List<Long> unresolvedConnectionIds = result.unresolvedConnectionIds();

            log.info(
                "Promoted {} id={} from {} to {} (targetId={}, created={}, unresolvedConnections={})", resourceType,
                sourceId, sourceEnvironment, targetEnvironment, result.targetId(), result.created(),
                unresolvedConnectionIds.size());

            return result;
        } catch (RuntimeException runtimeException) {
            record(resourceType, "failed");

            log.warn(
                "Promoting {} id={} from {} to {} failed", resourceType, sourceId, sourceEnvironment, targetEnvironment,
                runtimeException);

            throw runtimeException;
        }
    }

    @Override
    public List<PromotionLinkCandidate> linkCandidates(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId) {

        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        return contributor.linkCandidates(sourceId, sourceEnvironment, targetEnvironment);
    }

    @Override
    @Audited(
        event = EnvironmentPromotionAuditEvents.ENVIRONMENT_PROMOTION_TARGET_LINKED,
        mapper = EnvironmentPromotionAuditMapper.class,
        data = {
            @AuditData(key = "resourceType", value = "#resourceType"),
            @AuditData(key = "sourceId", value = "#sourceId"),
            @AuditData(key = "sourceEnvironmentId", value = "#sourceEnvironmentId"),
            @AuditData(key = "targetId", value = "#targetId")
        })
    public void link(String resourceType, long sourceId, long sourceEnvironmentId, long targetId) {
        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);

        contributor.link(sourceId, sourceEnvironment, targetId);

        log.info("Linked {} id={} in {} to target id={}", resourceType, sourceId, sourceEnvironment, targetId);
    }

    private static void addMissingInTargetWarning(List<String> warnings, PromotionDependency dependency) {
        String missingInTargetWarning = dependency.missingInTargetWarning();

        if (missingInTargetWarning != null) {
            warnings.add(missingInTargetWarning);
        }
    }

    private static String dependencyTitle(PromotionDependency dependency) {
        String resourceLabel = resourceLabel(dependency.resourceType());

        return Character.toUpperCase(resourceLabel.charAt(0)) + resourceLabel.substring(1) + " \""
            + dependency.name() + "\"";
    }

    private static int dependencyOrder(PromotionDependency dependency) {
        return switch (dependency.resourceType()) {
            case DATA_TABLE_RESOURCE_TYPE -> 0;
            case KNOWLEDGE_BASE_RESOURCE_TYPE -> 1;
            default -> 2;
        };
    }

    private static EnvironmentPromotionPreview mergedPreview(
        EnvironmentPromotionPreview rootPreview, List<DependencyPreview> dependencyPreviews,
        List<String> extraWarnings) {

        Set<PromotionChange> changes = new LinkedHashSet<>(rootPreview.changes());
        Set<String> warnings = new LinkedHashSet<>(rootPreview.warnings());

        for (DependencyPreview dependencyPreview : dependencyPreviews) {
            EnvironmentPromotionPreview preview = dependencyPreview.preview();
            String dependencyTitle = dependencyTitle(dependencyPreview.dependency());

            changes.addAll(preview.changes());

            for (String warning : preview.warnings()) {
                warnings.add(dependencyTitle + ": " + warning);
            }
        }

        warnings.addAll(extraWarnings);

        List<PromotionChange> mergedChanges = List.copyOf(changes);

        return new EnvironmentPromotionPreview(
            rootPreview.resourceType(), rootPreview.sourceId(), rootPreview.sourceEnvironment(),
            rootPreview.targetEnvironment(), rootPreview.existingTargetId(), rootPreview.existingTargetName(),
            rootPreview.connections(), List.copyOf(warnings), mergedChanges,
            PromotionChangeHashes.destructiveChangesHash(mergedChanges));
    }

    private static String resourceLabel(String resourceType) {
        String lowerCaseResourceType = resourceType.toLowerCase(Locale.ROOT);

        return lowerCaseResourceType.replace('_', ' ');
    }

    private List<PromotionDependency> promotableDependencies(List<PromotionDependency> dependencies) {
        return dependencies.stream()
            .filter(dependency -> contributors.containsKey(dependency.resourceType()))
            .sorted(Comparator.comparingInt(EnvironmentPromotionFacadeImpl::dependencyOrder))
            .toList();
    }

    private List<String> skippedDependencyWarnings(List<PromotionDependency> dependencies) {
        List<String> warnings = new ArrayList<>();

        for (PromotionDependency dependency : dependencies) {
            if (!contributors.containsKey(dependency.resourceType())) {
                addMissingInTargetWarning(warnings, dependency);
            }
        }

        return warnings;
    }

    private static Map<String, EnvironmentPromotionContributor> contributorsByResourceType(
        List<EnvironmentPromotionContributor> contributors) {

        Map<String, EnvironmentPromotionContributor> contributorsByResourceType = new HashMap<>();

        for (EnvironmentPromotionContributor contributor : contributors) {
            String resourceType = contributor.getResourceType();

            EnvironmentPromotionContributor registeredContributor =
                contributorsByResourceType.putIfAbsent(resourceType, contributor);

            if (registeredContributor != null) {
                Class<?> registeredContributorClass = registeredContributor.getClass();
                Class<?> contributorClass = contributor.getClass();

                throw new IllegalStateException(
                    "Promotion contributors %s and %s both register resource type %s".formatted(
                        registeredContributorClass.getName(), contributorClass.getName(), resourceType));
            }
        }

        return Map.copyOf(contributorsByResourceType);
    }

    private static void checkDifferentEnvironments(Environment sourceEnvironment, Environment targetEnvironment) {
        if (sourceEnvironment == targetEnvironment) {
            throw new ConfigurationException(
                "Source and target environment are both %s".formatted(targetEnvironment),
                EnvironmentPromotionErrorType.SAME_ENVIRONMENT);
        }
    }

    private EnvironmentPromotionContributor contributor(String resourceType) {
        EnvironmentPromotionContributor contributor = contributors.get(resourceType);

        if (contributor == null) {
            throw new ConfigurationException(
                "No promotion contributor registered for resource type %s".formatted(resourceType),
                EnvironmentPromotionErrorType.UNSUPPORTED_RESOURCE_TYPE);
        }

        return contributor;
    }

    private Environment availableEnvironment(long environmentId) {
        Environment environment;

        try {
            environment = environmentService.getEnvironment(environmentId);
        } catch (IllegalArgumentException illegalArgumentException) {
            throw new ConfigurationException(
                "Environment id %d is not available".formatted(environmentId),
                EnvironmentPromotionErrorType.ENVIRONMENT_NOT_AVAILABLE);
        }

        List<Environment> availableEnvironments = environmentService.getEnvironments();

        if (!availableEnvironments.contains(environment)) {
            throw new ConfigurationException(
                "Environment %s is not available".formatted(environment),
                EnvironmentPromotionErrorType.ENVIRONMENT_NOT_AVAILABLE);
        }

        return environment;
    }

    private void record(String resourceType, String outcome) {
        if (meterRegistry == null) {
            return;
        }

        Counter counter = meterRegistry.counter(
            "bytechef_environment_promotion", "resource", resourceType.toLowerCase(Locale.ROOT), "outcome", outcome);

        counter.increment();
    }

    private record DependencyPreview(PromotionDependency dependency, EnvironmentPromotionPreview preview) {
    }
}
