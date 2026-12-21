/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter.PromotedDependencies;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencyResult;
import com.bytechef.ee.automation.promotion.facade.EnvironmentPromotionFacade;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class ProjectVersionDependencyPromoterTest {

    private static final PromotionDependency ORDERS = new PromotionDependency("DATA_TABLE", 11L, "orders", null);
    private static final WorkflowReferences REFERENCES = new WorkflowReferences(
        List.of("orders"), List.of(), List.of());

    private final EnvironmentPromotionFacade environmentPromotionFacade = mock(EnvironmentPromotionFacade.class);
    private final ProjectDeploymentDependencyResolver projectDeploymentDependencyResolver =
        mock(ProjectDeploymentDependencyResolver.class);
    private final ProjectDeploymentPromoter projectDeploymentPromoter = mock(ProjectDeploymentPromoter.class);
    private final ProjectService projectService = mock(ProjectService.class);

    @BeforeEach
    void beforeEach() {
        when(projectService.getProject(2L)).thenReturn(
            Project.builder()
                .id(2L)
                .name("Support")
                .workspaceId(3L)
                .build());
        when(projectDeploymentPromoter.collectReferences(2L, 4)).thenReturn(REFERENCES);
    }

    @Test
    void testPromotesFromTheEnvironmentBelowTheTarget() {
        when(projectDeploymentDependencyResolver.resolve(3L, REFERENCES, Environment.STAGING, Environment.PRODUCTION))
            .thenReturn(new PromotionDependencies(List.of(ORDERS), List.of("unresolved")));
        when(environmentPromotionFacade.promoteDependencies(List.of(ORDERS), 1L, 2L))
            .thenReturn(new PromotionDependencyResult(List.of("DATA_TABLE:11"), List.of("promoted")));

        PromotedDependencies promotedDependencies = newPromoter(Environment.values())
            .promoteDependencies(2L, 4, Environment.PRODUCTION);

        assertThat(promotedDependencies.promotedDependencies()).containsExactly("DATA_TABLE:11");
        assertThat(promotedDependencies.warnings()).containsExactly("promoted", "unresolved");
    }

    @Test
    void testSkipsAnEnvironmentThatIsNotAvailable() {
        when(
            projectDeploymentDependencyResolver.resolve(
                3L, REFERENCES, Environment.DEVELOPMENT, Environment.PRODUCTION))
                    .thenReturn(new PromotionDependencies(List.of(ORDERS), List.of()));
        when(environmentPromotionFacade.promoteDependencies(List.of(ORDERS), 0L, 2L))
            .thenReturn(new PromotionDependencyResult(List.of("DATA_TABLE:11"), List.of()));

        PromotedDependencies promotedDependencies = newPromoter(Environment.DEVELOPMENT, Environment.PRODUCTION)
            .promoteDependencies(2L, 4, Environment.PRODUCTION);

        assertThat(promotedDependencies.promotedDependencies()).containsExactly("DATA_TABLE:11");
    }

    @Test
    void testPromotesNothingToTheLowestEnvironment() {
        PromotedDependencies promotedDependencies = newPromoter(Environment.values())
            .promoteDependencies(2L, 4, Environment.DEVELOPMENT);

        assertThat(promotedDependencies).isEqualTo(PromotedDependencies.NONE);

        verify(environmentPromotionFacade, never()).promoteDependencies(anyList(), anyLong(), anyLong());
    }

    @Test
    void testReturnsUnresolvedWarningsWithoutPromotingWhenNothingResolves() {
        when(projectDeploymentDependencyResolver.resolve(3L, REFERENCES, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(new PromotionDependencies(List.of(), List.of("unresolved")));

        PromotedDependencies promotedDependencies = newPromoter(Environment.values())
            .promoteDependencies(2L, 4, Environment.STAGING);

        assertThat(promotedDependencies.warnings()).containsExactly("unresolved");

        verify(environmentPromotionFacade, never()).promoteDependencies(anyList(), anyLong(), anyLong());
    }

    private ProjectVersionDependencyPromoter newPromoter(Environment... availableEnvironments) {
        EnvironmentService environmentService = () -> List.of(availableEnvironments);

        return new ProjectVersionDependencyPromoter(
            environmentPromotionFacade, environmentService, projectDeploymentDependencyResolver,
            projectDeploymentPromoter, projectService);
    }
}
