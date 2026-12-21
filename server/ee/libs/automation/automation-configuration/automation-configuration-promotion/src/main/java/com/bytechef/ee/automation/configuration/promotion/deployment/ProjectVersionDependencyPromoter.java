/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencyResult;
import com.bytechef.ee.automation.promotion.facade.EnvironmentPromotionFacade;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Promotes the data tables and knowledge bases a project version's workflows use when the version is deployed to an
 * environment without the promotion wizard, such as by the {@code promoteWorkflow} tool. They are copied from the
 * nearest available environment below the target, the one a promotion to the target normally starts from.
 *
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ProjectVersionDependencyPromoter implements ProjectDeploymentDependencyPromoter {

    private final EnvironmentPromotionFacade environmentPromotionFacade;
    private final EnvironmentService environmentService;
    private final ProjectDeploymentDependencyResolver projectDeploymentDependencyResolver;
    private final ProjectDeploymentPromoter projectDeploymentPromoter;
    private final ProjectService projectService;

    @SuppressFBWarnings("EI")
    public ProjectVersionDependencyPromoter(
        EnvironmentPromotionFacade environmentPromotionFacade, EnvironmentService environmentService,
        ProjectDeploymentDependencyResolver projectDeploymentDependencyResolver,
        ProjectDeploymentPromoter projectDeploymentPromoter, ProjectService projectService) {

        this.environmentPromotionFacade = environmentPromotionFacade;
        this.environmentService = environmentService;
        this.projectDeploymentDependencyResolver = projectDeploymentDependencyResolver;
        this.projectDeploymentPromoter = projectDeploymentPromoter;
        this.projectService = projectService;
    }

    @Override
    public PromotedDependencies promoteDependencies(
        long projectId, int projectVersion, Environment targetEnvironment) {

        Optional<Environment> sourceEnvironment = sourceEnvironment(targetEnvironment);

        if (sourceEnvironment.isEmpty()) {
            return PromotedDependencies.NONE;
        }

        Environment environment = sourceEnvironment.get();
        Project project = projectService.getProject(projectId);

        PromotionDependencies dependencies = projectDeploymentDependencyResolver.resolve(
            project.getWorkspaceId(), projectDeploymentPromoter.collectReferences(projectId, projectVersion),
            environment, targetEnvironment);

        if (dependencies.dependencies()
            .isEmpty()) {

            return new PromotedDependencies(List.of(), dependencies.unresolvedWarnings());
        }

        PromotionDependencyResult promotionDependencyResult = environmentPromotionFacade.promoteDependencies(
            dependencies.dependencies(), environment.ordinal(), targetEnvironment.ordinal());

        List<String> warnings = new ArrayList<>(promotionDependencyResult.warnings());

        warnings.addAll(dependencies.unresolvedWarnings());

        return new PromotedDependencies(promotionDependencyResult.promotedDependencies(), warnings);
    }

    private Optional<Environment> sourceEnvironment(Environment targetEnvironment) {
        return environmentService.getEnvironments()
            .stream()
            .filter(environment -> environment.ordinal() < targetEnvironment.ordinal())
            .max(Comparator.comparingInt(Environment::ordinal));
    }
}
