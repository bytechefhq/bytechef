import {McpRequiredRole, McpRequiredRoleInput, WorkspaceRole} from '@/shared/middleware/graphql';

const CUSTOM_ROLE_PREFIX = 'custom:';

const BUILT_IN_ROLE_LABELS: Record<WorkspaceRole, string> = {
    [WorkspaceRole.Admin]: 'Admin',
    [WorkspaceRole.Editor]: 'Editor and above',
    [WorkspaceRole.Viewer]: 'Viewer and above',
};

export const BUILT_IN_ROLES = [WorkspaceRole.Viewer, WorkspaceRole.Editor, WorkspaceRole.Admin];

export const getBuiltInRoleLabel = (workspaceRole: WorkspaceRole) => BUILT_IN_ROLE_LABELS[workspaceRole];

export const getCustomRoleValue = (customRoleId: string) => `${CUSTOM_ROLE_PREFIX}${customRoleId}`;

export const getRequiredRoleLabel = ({builtInRole, name}: McpRequiredRole) =>
    builtInRole ? getBuiltInRoleLabel(builtInRole) : name;

export const getRequiredRoleValue = ({builtInRole, customRoleId}: McpRequiredRole) =>
    builtInRole || getCustomRoleValue(customRoleId!);

export const toRequiredRoleInput = (value: string): McpRequiredRoleInput =>
    value.startsWith(CUSTOM_ROLE_PREFIX)
        ? {customRoleId: value.slice(CUSTOM_ROLE_PREFIX.length)}
        : {builtInRole: value as WorkspaceRole};
