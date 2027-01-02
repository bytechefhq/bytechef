import {BuildingRuleInput, BuildingRuleOwner, BuildingRuleScope} from '@/shared/middleware/graphql';

export type BuildingRuleOwnerType = Pick<BuildingRuleOwner, 'scope' | 'workspaceId' | 'workspaceName'>;

export const BUILDING_RULE_SCOPE_LABELS: Record<BuildingRuleScope, string> = {
    [BuildingRuleScope.Organization]: 'Organization',
    [BuildingRuleScope.User]: 'Personal',
    [BuildingRuleScope.Workspace]: 'Workspace',
};

export const getBuildingRuleOwnerKey = ({scope, workspaceId}: BuildingRuleOwnerType) =>
    scope === BuildingRuleScope.Workspace ? `${scope}:${workspaceId}` : scope;

export const getBuildingRuleOwnerLabel = ({scope, workspaceName}: BuildingRuleOwnerType) => {
    if (scope === BuildingRuleScope.User) {
        return 'Only me';
    }

    return scope === BuildingRuleScope.Workspace ? `Workspace: ${workspaceName}` : 'Organization';
};

export const toBuildingRuleInput = ({scope, workspaceId}: BuildingRuleOwnerType, text: string): BuildingRuleInput => ({
    scope,
    text,
    workspaceId: scope === BuildingRuleScope.Workspace ? workspaceId : undefined,
});
