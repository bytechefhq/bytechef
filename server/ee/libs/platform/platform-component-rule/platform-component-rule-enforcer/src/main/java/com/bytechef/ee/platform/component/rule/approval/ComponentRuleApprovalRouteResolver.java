/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.approval;

import com.bytechef.atlas.execution.domain.Job;
import com.bytechef.atlas.execution.service.JobService;
import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleApprovalChannel;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import com.bytechef.platform.component.ApprovalChannel;
import com.bytechef.platform.component.ComponentConnection;
import com.bytechef.platform.component.constant.MetadataConstants;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import com.bytechef.platform.workflow.task.dispatcher.subflow.AgentSubflowLink;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Component
@ConditionalOnEEVersion
public class ComponentRuleApprovalRouteResolver {

    private static final Set<String> NON_USER_LOGINS = Set.of("anonymousUser", "system");

    private static final Logger log = LoggerFactory.getLogger(ComponentRuleApprovalRouteResolver.class);

    private final ConnectionService connectionService;
    private final JobService jobService;

    @SuppressFBWarnings("EI2")
    public ComponentRuleApprovalRouteResolver(ConnectionService connectionService, JobService jobService) {
        this.connectionService = connectionService;
        this.jobService = jobService;
    }

    public List<ApprovalChannel> resolveApprovalChannels(List<ComponentRule> componentRules) {
        Set<ComponentRuleApprovalChannel> componentRuleApprovalChannels = new LinkedHashSet<>();

        for (ComponentRule componentRule : componentRules) {
            componentRuleApprovalChannels.addAll(componentRule.getApprovalChannels());
        }

        List<ApprovalChannel> approvalChannels = new ArrayList<>();

        for (ComponentRuleApprovalChannel componentRuleApprovalChannel : componentRuleApprovalChannels) {
            try {
                approvalChannels.add(toApprovalChannel(componentRuleApprovalChannel));
            } catch (RuntimeException exception) {
                log.warn(
                    "Skipping approval channel {}/{}: its connection id={} could not be loaded",
                    componentRuleApprovalChannel.componentName(), componentRuleApprovalChannel.clusterElementName(),
                    componentRuleApprovalChannel.connectionId(), exception);
            }
        }

        return approvalChannels;
    }

    public @Nullable Long resolveApproverWorkspaceId(List<ComponentRule> componentRules, @Nullable Long workspaceId) {
        boolean tenantWide = componentRules.stream()
            .anyMatch(componentRule -> componentRule.getWorkspaceId() == null);

        return tenantWide ? null : workspaceId;
    }

    public @Nullable String resolveTriggeredBy(@Nullable Long jobId) {
        if (jobId == null) {
            return null;
        }

        Job job = jobService.getJob(jobId);

        while (true) {
            Object restartedBy = job.getMetadata(MetadataConstants.RESTARTED_BY);

            if (restartedBy != null) {
                return toUserLogin(restartedBy.toString());
            }

            Optional<Job> callerJobOptional = fetchCallerJob(job);

            if (callerJobOptional.isEmpty()) {
                Object startedBy = job.getMetadata(MetadataConstants.STARTED_BY);

                return toUserLogin(startedBy == null ? job.getCreatedBy() : startedBy.toString());
            }

            job = callerJobOptional.get();
        }
    }

    private Optional<Job> fetchCallerJob(Job job) {
        Long parentTaskExecutionId = job.getParentTaskExecutionId();

        if (parentTaskExecutionId != null) {
            return Optional.of(jobService.getTaskExecutionJob(parentTaskExecutionId));
        }

        Optional<AgentSubflowLink> agentSubflowLinkOptional = AgentSubflowLink.fromMetadata(job.getMetadata());

        return agentSubflowLinkOptional.map(agentSubflowLink -> jobService.getJob(agentSubflowLink.agentJobId()));
    }

    private static @Nullable String toUserLogin(@Nullable String login) {
        return login == null || NON_USER_LOGINS.contains(login) ? null : login;
    }

    private ApprovalChannel toApprovalChannel(ComponentRuleApprovalChannel componentRuleApprovalChannel) {
        return new ApprovalChannel(
            componentRuleApprovalChannel.componentName(), componentRuleApprovalChannel.componentVersion(),
            componentRuleApprovalChannel.clusterElementName(), componentRuleApprovalChannel.parameters(),
            getComponentConnection(componentRuleApprovalChannel.connectionId()));
    }

    private @Nullable ComponentConnection getComponentConnection(@Nullable Long connectionId) {
        if (connectionId == null) {
            return null;
        }

        Connection connection = connectionService.getConnection(connectionId);

        return new ComponentConnection(
            connection.getComponentName(), connection.getConnectionVersion(), connectionId,
            connection.getParameters(), connection.getAuthorizationType());
    }
}
