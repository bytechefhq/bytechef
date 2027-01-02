/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.automation.ai.building.rule.audit;

import com.bytechef.automation.ai.building.rule.domain.BuildingRule;
import com.bytechef.automation.ai.building.rule.service.BuildingRuleService;
import com.bytechef.platform.audit.AuditInvocation;
import com.bytechef.platform.audit.AuditMapper;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * @author Ivica Cardic
 */
@Component
public class BuildingRuleAuditMapper implements AuditMapper {

    private static final String ID = "id";
    private static final String TEXT = "text";

    private final BuildingRuleService buildingRuleService;

    @SuppressFBWarnings("EI")
    public BuildingRuleAuditMapper(BuildingRuleService buildingRuleService) {
        this.buildingRuleService = buildingRuleService;
    }

    @Override
    public @Nullable Object capture(AuditInvocation auditInvocation) {
        if (auditInvocation.argument(ID) instanceof Long id) {
            return buildingRuleService.fetchBuildingRule(id)
                .orElse(null);
        }

        return null;
    }

    @Override
    public Map<String, String> map(AuditInvocation auditInvocation) {
        Map<String, String> data = new LinkedHashMap<>();

        data.put("action", getAction(auditInvocation));

        if (auditInvocation.argument(ID) instanceof Long id) {
            data.put("ruleId", String.valueOf(id));
        }

        if (auditInvocation.result() instanceof BuildingRule buildingRule) {
            putBuildingRule(data, buildingRule);

            if (auditInvocation.captured() instanceof BuildingRule previousBuildingRule &&
                !previousBuildingRule.isSameOwner(buildingRule)) {

                putPreviousOwner(data, previousBuildingRule);
            }
        } else if (auditInvocation.captured() instanceof BuildingRule buildingRule) {
            putBuildingRule(data, buildingRule);
        } else if (auditInvocation.argument("scope") instanceof BuildingRule.Scope scope) {
            data.put("scope", scope.name());
        }

        return data;
    }

    private static String getAction(AuditInvocation auditInvocation) {
        if (auditInvocation.argument(ID) == null) {
            return "created";
        }

        return auditInvocation.argument(TEXT) == null ? "deleted" : "updated";
    }

    private static void putBuildingRule(Map<String, String> data, BuildingRule buildingRule) {
        BuildingRule.Scope scope = buildingRule.getScope();

        data.put("ruleId", String.valueOf(buildingRule.getId()));
        data.put("scope", scope.name());

        Long workspaceId = buildingRule.getWorkspaceId();

        if (workspaceId != null) {
            data.put("workspaceId", String.valueOf(workspaceId));
        }

        Long projectId = buildingRule.getProjectId();

        if (projectId != null) {
            data.put("projectId", String.valueOf(projectId));
        }
    }

    private static void putPreviousOwner(Map<String, String> data, BuildingRule buildingRule) {
        BuildingRule.Scope scope = buildingRule.getScope();

        data.put("previousScope", scope.name());

        Long workspaceId = buildingRule.getWorkspaceId();

        if (workspaceId != null) {
            data.put("previousWorkspaceId", String.valueOf(workspaceId));
        }

        Long projectId = buildingRule.getProjectId();

        if (projectId != null) {
            data.put("previousProjectId", String.valueOf(projectId));
        }
    }
}
