/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.policy.facade;

import com.bytechef.ee.platform.component.policy.audit.ComponentPolicyAuditEvents;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy;
import com.bytechef.ee.platform.component.policy.domain.ComponentOperationPolicy.OperationType;
import com.bytechef.ee.platform.component.policy.domain.ComponentPolicy;
import com.bytechef.ee.platform.component.policy.dto.ComponentPolicyDTO;
import com.bytechef.ee.platform.component.policy.service.ComponentPolicyService;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.audit.AuditData;
import com.bytechef.platform.audit.Audited;
import com.bytechef.platform.component.domain.ComponentDefinition;
import com.bytechef.platform.component.service.ComponentDefinitionService;
import com.bytechef.platform.security.constant.AuthorityConstants;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@ConditionalOnEEVersion
public class ComponentPolicyFacadeImpl implements ComponentPolicyFacade {

    private static final int MAX_PAGE_SIZE = 100;

    private final ComponentDefinitionService componentDefinitionService;
    private final ComponentPolicyService componentPolicyService;

    @SuppressFBWarnings("EI2")
    public ComponentPolicyFacadeImpl(
        ComponentDefinitionService componentDefinitionService, ComponentPolicyService componentPolicyService) {

        this.componentDefinitionService = componentDefinitionService;
        this.componentPolicyService = componentPolicyService;
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public List<ComponentOperationPolicy> getComponentOperationPolicies(String componentName) {
        return componentPolicyService.getComponentOperationPolicies(componentName);
    }

    @Override
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public Page<ComponentPolicyDTO> getComponentPolicies(@Nullable String search, int pageNumber, int pageSize) {
        Set<String> disabledComponentNames = componentPolicyService.getDisabledComponentNames();

        Map<String, ComponentDefinition> componentDefinitionsByName =
            componentDefinitionService.getComponentDefinitions()
                .stream()
                .collect(
                    Collectors.toMap(
                        ComponentDefinition::getName, Function.identity(),
                        ComponentPolicyFacadeImpl::preferHighestVersion));

        String searchText = search == null ? "" : StringUtils.trim(search);

        List<ComponentPolicyDTO> componentPolicies = componentDefinitionsByName.values()
            .stream()
            .map(componentDefinition -> toComponentPolicyDTO(
                componentDefinition, !disabledComponentNames.contains(componentDefinition.getName())))
            .filter(componentPolicyDTO -> matchesSearch(componentPolicyDTO, searchText))
            .sorted(
                Comparator.comparing(ComponentPolicyFacadeImpl::getSortKey, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(ComponentPolicyDTO::name))
            .toList();

        PageRequest pageRequest = PageRequest.of(pageNumber, Math.min(pageSize, MAX_PAGE_SIZE));

        List<ComponentPolicyDTO> content = componentPolicies.stream()
            .skip(pageRequest.getOffset())
            .limit(pageRequest.getPageSize())
            .toList();

        return new PageImpl<>(content, pageRequest, componentPolicies.size());
    }

    @Override
    @Audited(event = ComponentPolicyAuditEvents.COMPONENT_OPERATION_POLICY_UPDATED, data = {
        @AuditData(key = "componentName", value = "#componentName"),
        @AuditData(key = "operationType", value = "#operationType"),
        @AuditData(key = "operationName", value = "#operationName"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public void updateComponentOperationPolicy(
        String componentName, OperationType operationType, String operationName, boolean enabled) {

        componentPolicyService.updateComponentOperationPolicy(componentName, operationType, operationName, enabled);
    }

    @Override
    @Audited(event = ComponentPolicyAuditEvents.COMPONENT_POLICY_UPDATED, data = {
        @AuditData(key = "componentName", value = "#componentName"),
        @AuditData(key = "enabled", value = "#enabled")
    })
    @PreAuthorize("hasAuthority(\"" + AuthorityConstants.ADMIN + "\")")
    public ComponentPolicyDTO updateComponentPolicy(String componentName, boolean enabled) {
        ComponentPolicy componentPolicy = componentPolicyService.updateComponentPolicy(componentName, enabled);

        ComponentDefinition componentDefinition = componentDefinitionService.getComponentDefinition(
            componentName, null);

        return toComponentPolicyDTO(componentDefinition, componentPolicy.isEnabled());
    }

    private static String getSortKey(ComponentPolicyDTO componentPolicyDTO) {
        String title = componentPolicyDTO.title();

        return title == null ? componentPolicyDTO.name() : title;
    }

    private static boolean matchesSearch(ComponentPolicyDTO componentPolicyDTO, String searchText) {
        return Strings.CI.contains(componentPolicyDTO.title(), searchText) ||
            Strings.CI.contains(componentPolicyDTO.name(), searchText);
    }

    private static ComponentDefinition preferHighestVersion(
        ComponentDefinition firstComponentDefinition, ComponentDefinition secondComponentDefinition) {

        return firstComponentDefinition.getVersion() >= secondComponentDefinition.getVersion()
            ? firstComponentDefinition
            : secondComponentDefinition;
    }

    private static ComponentPolicyDTO toComponentPolicyDTO(ComponentDefinition componentDefinition, boolean enabled) {
        return new ComponentPolicyDTO(
            componentDefinition.getName(), componentDefinition.getTitle(), componentDefinition.getDescription(),
            componentDefinition.getIcon(), componentDefinition.getVersion(), enabled);
    }
}
