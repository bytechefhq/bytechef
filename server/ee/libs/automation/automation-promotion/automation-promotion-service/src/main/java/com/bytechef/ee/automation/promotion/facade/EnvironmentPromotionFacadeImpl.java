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
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencyResult;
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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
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
@ConditionalOnEEVersion
public class EnvironmentPromotionFacadeImpl implements EnvironmentPromotionFacade {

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

        return previewResource(resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId, Map.of());
    }

    @Override
    public EnvironmentPromotionPreview preview(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<String, String> parameters) {

        return previewResource(resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId, parameters);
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
            @AuditData(key = "created", value = "#result?.created"),
            @AuditData(key = "dependencies", value = "#result?.promotedDependencies")
        })
    @Transactional
    public EnvironmentPromotionResult promote(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

        return promoteResource(
            resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId, connectionMappings,
            expectedDestructiveChangesHash, Map.of());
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
            @AuditData(key = "created", value = "#result?.created"),
            @AuditData(key = "dependencies", value = "#result?.promotedDependencies")
        })
    @Transactional
    public EnvironmentPromotionResult promote(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        return promoteResource(
            resourceType, sourceId, sourceEnvironmentId, targetEnvironmentId, connectionMappings,
            expectedDestructiveChangesHash, parameters);
    }

    @Override
    @Audited(
        event = EnvironmentPromotionAuditEvents.ENVIRONMENT_PROMOTED, mapper = EnvironmentPromotionAuditMapper.class,
        data = {
            @AuditData(key = "sourceEnvironmentId", value = "#sourceEnvironmentId"),
            @AuditData(key = "targetEnvironmentId", value = "#targetEnvironmentId"),
            @AuditData(key = "dependencies", value = "#result?.promotedDependencies")
        })
    @Transactional
    public PromotionDependencyResult promoteDependencies(
        List<PromotionDependency> dependencies, long sourceEnvironmentId, long targetEnvironmentId) {

        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        List<String> skippedWarnings = new ArrayList<>(skippedDependencyWarnings(dependencies));
        List<DependencyPreview> dependencyPreviews = dependencyPreviews(
            promotableDependencies(dependencies), sourceEnvironment, targetEnvironment, skippedWarnings, false);

        DependencyPromotion dependencyPromotion = promoteDependencies(
            dependencyPreviews, sourceEnvironment, targetEnvironment);

        List<String> warnings = new ArrayList<>(dependencyPromotion.warnings());

        warnings.addAll(skippedWarnings);

        List<DependencyResult> dependencyResults = dependencyPromotion.dependencyResults();

        afterCompletion(() -> recordDependencies(dependencyResults), () -> {});

        return new PromotionDependencyResult(dependencyPromotion.promotedDependencies(), warnings);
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

    private List<DependencyPreview> dependencyPreviews(
        List<PromotionDependency> promotableDependencies, Environment sourceEnvironment,
        Environment targetEnvironment, List<String> warnings, boolean tolerateErrors) {

        List<DependencyPreview> dependencyPreviews = new ArrayList<>();

        for (PromotionDependency dependency : promotableDependencies) {
            EnvironmentPromotionContributor dependencyContributor = contributor(dependency.resourceType());

            try {
                dependencyPreviews.add(
                    new DependencyPreview(
                        dependency,
                        dependencyContributor.preview(dependency.sourceId(), sourceEnvironment, targetEnvironment)));
            } catch (AccessDeniedException accessDeniedException) {
                if (dependency.missingInTargetWarning() == null) {
                    warnings.add(
                        "You cannot edit %s \"%s\"; it is left as it is in the target environment.".formatted(
                            resourceLabel(dependency.resourceType()), dependency.name()));

                    continue;
                }

                if (!tolerateErrors) {
                    throw accessDeniedException;
                }

                warnings.add(
                    "You cannot promote %s \"%s\"; the promotion will fail.".formatted(
                        resourceLabel(dependency.resourceType()), dependency.name()));

                addMissingInTargetWarning(warnings, dependency);
            } catch (ConfigurationException configurationException) {
                if (!tolerateErrors) {
                    throw configurationException;
                }

                warnings.add(
                    "%s cannot be promoted: %s".formatted(
                        dependencyTitle(dependency), configurationException.getMessage()));

                addMissingInTargetWarning(warnings, dependency);
            }
        }

        return dependencyPreviews;
    }

    private DependencyPromotion promoteDependencies(
        List<DependencyPreview> dependencyPreviews, Environment sourceEnvironment, Environment targetEnvironment) {

        Set<String> promotedDependencies = new LinkedHashSet<>();
        List<DependencyResult> dependencyResults = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (DependencyPreview dependencyPreview : dependencyPreviews) {
            EnvironmentPromotionPreview preview = dependencyPreview.preview();
            List<PromotionChange> changes = preview.changes();

            if (preview.existingTargetId() != null && changes.isEmpty()) {
                continue;
            }

            PromotionDependency dependency = dependencyPreview.dependency();
            EnvironmentPromotionContributor dependencyContributor = contributor(dependency.resourceType());

            EnvironmentPromotionResult dependencyResult = dependencyContributor.promote(
                dependency.sourceId(), sourceEnvironment, targetEnvironment, Map.of(), null);

            dependencyResults.add(new DependencyResult(dependency, dependencyResult));
            promotedDependencies.add(dependency.resourceType() + ":" + dependency.sourceId());

            String dependencyTitle = dependencyTitle(dependency);

            for (String warning : dependencyResult.warnings()) {
                warnings.add(dependencyTitle + ": " + warning);
            }
        }

        return new DependencyPromotion(List.copyOf(promotedDependencies), warnings, dependencyResults);
    }

    private static void afterCompletion(Runnable committed, Runnable rolledBack) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            committed.run();

            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    committed.run();
                } else {
                    rolledBack.run();
                }
            }
        });
    }

    /**
     * Returns the dependency previews whose changes another kept preview already lists, such as a linked data table
     * that the table linking to it pulls in. Their warnings repeat that preview's, so they are left out. Larger
     * previews are kept first, so of two tables that link to each other only the first is kept.
     */
    private static Set<DependencyPreview> coveredDependencyPreviews(List<DependencyPreview> dependencyPreviews) {
        List<DependencyPreview> largestFirst = dependencyPreviews.stream()
            .sorted(
                Comparator.comparingInt((DependencyPreview dependencyPreview) -> dependencyPreview.preview()
                    .changes()
                    .size())
                    .reversed())
            .toList();

        Set<PromotionChange> keptChanges = new HashSet<>();
        Set<DependencyPreview> coveredDependencyPreviews = new HashSet<>();

        for (DependencyPreview dependencyPreview : largestFirst) {
            EnvironmentPromotionPreview preview = dependencyPreview.preview();
            List<PromotionChange> changes = preview.changes();

            if (!changes.isEmpty() && keptChanges.containsAll(changes)) {
                coveredDependencyPreviews.add(dependencyPreview);
            } else {
                keptChanges.addAll(changes);
            }
        }

        return coveredDependencyPreviews;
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

    private static EnvironmentPromotionPreview mergedPreview(
        EnvironmentPromotionPreview rootPreview, List<DependencyPreview> dependencyPreviews,
        List<String> extraWarnings) {

        Set<PromotionChange> changes = new LinkedHashSet<>(rootPreview.changes());
        Set<String> warnings = new LinkedHashSet<>(rootPreview.warnings());

        Set<DependencyPreview> coveredDependencyPreviews = coveredDependencyPreviews(dependencyPreviews);

        for (DependencyPreview dependencyPreview : dependencyPreviews) {
            EnvironmentPromotionPreview preview = dependencyPreview.preview();
            String dependencyTitle = dependencyTitle(dependencyPreview.dependency());

            changes.addAll(preview.changes());

            if (coveredDependencyPreviews.contains(dependencyPreview)) {
                continue;
            }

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
            PromotionChangeHashes.destructiveChangesHash(mergedChanges, fingerprints(rootPreview)));
    }

    private static List<String> fingerprints(EnvironmentPromotionPreview preview) {
        String destructiveChangesHash = preview.destructiveChangesHash();
        String changesHash = PromotionChangeHashes.destructiveChangesHash(preview.changes());

        return Objects.equals(changesHash, destructiveChangesHash) ? List.of() : List.of(destructiveChangesHash);
    }

    private static EnvironmentPromotionPreview withExtraWarnings(
        EnvironmentPromotionPreview preview, List<String> extraWarnings) {

        if (extraWarnings.isEmpty()) {
            return preview;
        }

        Set<String> warnings = new LinkedHashSet<>(preview.warnings());

        warnings.addAll(extraWarnings);

        return new EnvironmentPromotionPreview(
            preview.resourceType(), preview.sourceId(), preview.sourceEnvironment(), preview.targetEnvironment(),
            preview.existingTargetId(), preview.existingTargetName(), preview.connections(), List.copyOf(warnings),
            preview.changes(), preview.destructiveChangesHash());
    }

    private static String resourceLabel(String resourceType) {
        String lowerCaseResourceType = resourceType.toLowerCase(Locale.ROOT);

        return lowerCaseResourceType.replace('_', ' ');
    }

    private List<PromotionDependency> promotableDependencies(List<PromotionDependency> dependencies) {
        return dependencies.stream()
            .filter(dependency -> contributors.containsKey(dependency.resourceType()))
            .sorted(Comparator.comparingInt(dependency -> contributor(dependency.resourceType()).dependencyOrder()))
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

    private EnvironmentPromotionPreview previewResource(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<String, String> parameters) {

        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        EnvironmentPromotionPreview rootPreview = previewRoot(
            contributor, sourceId, sourceEnvironment, targetEnvironment, parameters);
        PromotionDependencies dependencies = contributor.dependencies(sourceId, sourceEnvironment, targetEnvironment);
        List<PromotionDependency> promotableDependencies = promotableDependencies(dependencies.dependencies());
        List<String> extraWarnings = new ArrayList<>(dependencies.unresolvedWarnings());

        extraWarnings.addAll(skippedDependencyWarnings(dependencies.dependencies()));

        if (promotableDependencies.isEmpty()) {
            return withExtraWarnings(rootPreview, extraWarnings);
        }

        List<DependencyPreview> dependencyPreviews = dependencyPreviews(
            promotableDependencies, sourceEnvironment, targetEnvironment, extraWarnings, true);

        return mergedPreview(rootPreview, dependencyPreviews, extraWarnings);
    }

    private EnvironmentPromotionResult promoteResource(
        String resourceType, long sourceId, long sourceEnvironmentId, long targetEnvironmentId,
        Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
        Map<String, String> parameters) {

        EnvironmentPromotionContributor contributor = contributor(resourceType);
        Environment sourceEnvironment = availableEnvironment(sourceEnvironmentId);
        Environment targetEnvironment = availableEnvironment(targetEnvironmentId);

        checkDifferentEnvironments(sourceEnvironment, targetEnvironment);

        try {
            PromotionDependencies dependencies = contributor.dependencies(
                sourceId, sourceEnvironment, targetEnvironment);
            List<PromotionDependency> promotableDependencies = promotableDependencies(dependencies.dependencies());
            List<String> extraWarnings = new ArrayList<>(dependencies.unresolvedWarnings());

            extraWarnings.addAll(skippedDependencyWarnings(dependencies.dependencies()));

            DependencyPromotion dependencyPromotion = DependencyPromotion.NONE;
            EnvironmentPromotionResult rootResult;

            if (promotableDependencies.isEmpty()) {
                rootResult = promoteRoot(
                    contributor, sourceId, sourceEnvironment, targetEnvironment, connectionMappings,
                    expectedDestructiveChangesHash, parameters);
            } else {
                EnvironmentPromotionPreview rootPreview = previewRoot(
                    contributor, sourceId, sourceEnvironment, targetEnvironment, parameters);
                List<DependencyPreview> dependencyPreviews = dependencyPreviews(
                    promotableDependencies, sourceEnvironment, targetEnvironment, extraWarnings, false);

                EnvironmentPromotionPreview mergedPreview = mergedPreview(rootPreview, dependencyPreviews, List.of());

                PromotionChangeHashes.checkNotStale(
                    expectedDestructiveChangesHash, mergedPreview.destructiveChangesHash());

                dependencyPromotion = promoteDependencies(dependencyPreviews, sourceEnvironment, targetEnvironment);

                rootResult = promoteRoot(
                    contributor, sourceId, sourceEnvironment, targetEnvironment, connectionMappings, null, parameters);
            }

            List<String> warnings = new ArrayList<>(dependencyPromotion.warnings());

            warnings.addAll(extraWarnings);

            EnvironmentPromotionResult result = rootResult;

            if (!warnings.isEmpty() || !dependencyPromotion.promotedDependencies()
                .isEmpty()) {

                result = rootResult.withDependencies(dependencyPromotion.promotedDependencies(), warnings);
            }

            EnvironmentPromotionResult promotionResult = result;
            List<DependencyResult> dependencyResults = dependencyPromotion.dependencyResults();

            afterCompletion(
                () -> {
                    record(resourceType, promotionResult.created() ? "created" : "updated");
                    recordDependencies(dependencyResults);

                    List<Long> unresolvedConnectionIds = promotionResult.unresolvedConnectionIds();

                    log.info(
                        "Promoted {} id={} from {} to {} (targetId={}, created={}, unresolvedConnections={}, " +
                            "dependencies={})",
                        resourceType, sourceId, sourceEnvironment, targetEnvironment, promotionResult.targetId(),
                        promotionResult.created(), unresolvedConnectionIds.size(),
                        promotionResult.promotedDependencies());
                },
                () -> recordFailure(resourceType, sourceId, sourceEnvironment, targetEnvironment, null));

            return result;
        } catch (RuntimeException runtimeException) {
            recordFailure(resourceType, sourceId, sourceEnvironment, targetEnvironment, runtimeException);

            throw runtimeException;
        }
    }

    private static EnvironmentPromotionPreview previewRoot(
        EnvironmentPromotionContributor contributor, long sourceId, Environment sourceEnvironment,
        Environment targetEnvironment, Map<String, String> parameters) {

        if (parameters.isEmpty()) {
            return contributor.preview(sourceId, sourceEnvironment, targetEnvironment);
        }

        return contributor.preview(sourceId, sourceEnvironment, targetEnvironment, parameters);
    }

    private static EnvironmentPromotionResult promoteRoot(
        EnvironmentPromotionContributor contributor, long sourceId, Environment sourceEnvironment,
        Environment targetEnvironment, Map<Long, Long> connectionMappings,
        @Nullable String expectedDestructiveChangesHash, Map<String, String> parameters) {

        if (parameters.isEmpty()) {
            return contributor.promote(
                sourceId, sourceEnvironment, targetEnvironment, connectionMappings, expectedDestructiveChangesHash);
        }

        return contributor.promote(
            sourceId, sourceEnvironment, targetEnvironment, connectionMappings, expectedDestructiveChangesHash,
            parameters);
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

    private void recordDependencies(List<DependencyResult> dependencyResults) {
        for (DependencyResult dependencyResult : dependencyResults) {
            PromotionDependency dependency = dependencyResult.dependency();
            EnvironmentPromotionResult dependencyPromotionResult = dependencyResult.result();

            record(dependency.resourceType(), dependencyPromotionResult.created() ? "created" : "updated");
        }
    }

    private void recordFailure(
        String resourceType, long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
        @Nullable RuntimeException runtimeException) {

        record(resourceType, "failed");

        log.warn(
            "Promoting {} id={} from {} to {} failed", resourceType, sourceId, sourceEnvironment, targetEnvironment,
            runtimeException);
    }

    private record DependencyPreview(PromotionDependency dependency, EnvironmentPromotionPreview preview) {
    }

    private record DependencyPromotion(
        List<String> promotedDependencies, List<String> warnings, List<DependencyResult> dependencyResults) {

        static final DependencyPromotion NONE = new DependencyPromotion(List.of(), List.of(), List.of());
    }

    private record DependencyResult(PromotionDependency dependency, EnvironmentPromotionResult result) {
    }
}
