import {BuildingRuleInput, BuildingRuleOwner, BuildingRuleScope} from '@/shared/middleware/graphql';

export type BuildingRuleOwnerType = Pick<
    BuildingRuleOwner,
    'projectId' | 'projectName' | 'scope' | 'workspaceId' | 'workspaceName'
>;

export const BUILDING_RULE_SCOPE_LABELS: Record<BuildingRuleScope, string> = {
    [BuildingRuleScope.Organization]: 'Organization',
    [BuildingRuleScope.Project]: 'Project',
    [BuildingRuleScope.User]: 'Personal',
    [BuildingRuleScope.Workspace]: 'Workspace',
};

export const getBuildingRuleOwnerKey = ({projectId, scope, workspaceId}: BuildingRuleOwnerType) => {
    if (scope === BuildingRuleScope.Project) {
        return `${scope}:${projectId}`;
    }

    return scope === BuildingRuleScope.Workspace ? `${scope}:${workspaceId}` : scope;
};

export const getBuildingRuleOwnerLabel = (
    {projectName, scope, workspaceName}: BuildingRuleOwnerType,
    withWorkspace = false
) => {
    if (scope === BuildingRuleScope.User) {
        return 'Only me';
    }

    if (scope === BuildingRuleScope.Project) {
        return withWorkspace ? `Project: ${projectName} (${workspaceName})` : `Project: ${projectName}`;
    }

    return scope === BuildingRuleScope.Workspace ? `Workspace: ${workspaceName}` : 'Organization';
};

export const toBuildingRuleInput = (
    {projectId, scope, workspaceId}: BuildingRuleOwnerType,
    text: string
): BuildingRuleInput => ({
    projectId: scope === BuildingRuleScope.Project ? projectId : undefined,
    scope,
    text,
    workspaceId: scope === BuildingRuleScope.Workspace ? workspaceId : undefined,
});
