export type McpToolPermissionType = 'allow' | 'ask' | 'block';

export type McpToolGroupType = 'readOnly' | 'write';

export interface McpClientToolI {
    description?: string | null;
    name: string;
    readOnly: boolean;
    title?: string | null;
}

export type McpToolParametersType = Record<string, unknown>;

export const MCP_TOOL_PERMISSION_LABELS: Record<McpToolPermissionType, string> = {
    allow: 'Allow',
    ask: 'Ask first',
    block: 'Block',
};

const PERMISSIONS_MODE = 'permissions';

const GROUP_PARAMETERS: Record<McpToolGroupType, {defaultPermission: McpToolPermissionType; name: string}> = {
    readOnly: {defaultPermission: 'allow', name: 'readOnlyToolsPermission'},
    write: {defaultPermission: 'ask', name: 'writeToolsPermission'},
};

const toPermission = (value: unknown): McpToolPermissionType =>
    value === 'allow' || value === 'ask' ? value : 'block';

const getGroup = (tool: McpClientToolI): McpToolGroupType => (tool.readOnly ? 'readOnly' : 'write');

export const getStringArray = (value: unknown): string[] =>
    Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string') : [];

export function getMcpToolExceptions(parameters?: McpToolParametersType | null): Record<string, unknown> {
    const toolPermissions = parameters?.toolPermissions;

    return toolPermissions && typeof toolPermissions === 'object' && !Array.isArray(toolPermissions)
        ? (toolPermissions as Record<string, unknown>)
        : {};
}

export function isMcpPermissionsMode(parameters?: McpToolParametersType | null): boolean {
    return parameters?.toolFilterType === PERMISSIONS_MODE;
}

export function getMcpToolGroupPermission(
    parameters: McpToolParametersType,
    group: McpToolGroupType
): McpToolPermissionType {
    const {defaultPermission, name} = GROUP_PARAMETERS[group];

    return toPermission(parameters[name] ?? defaultPermission);
}

export function getMcpToolPermission(parameters: McpToolParametersType, tool: McpClientToolI): McpToolPermissionType {
    const exceptions = getMcpToolExceptions(parameters);

    return Object.hasOwn(exceptions, tool.name)
        ? toPermission(exceptions[tool.name])
        : getMcpToolGroupPermission(parameters, getGroup(tool));
}

export function getMcpToolGroupExceptions(
    parameters: McpToolParametersType,
    group: McpToolGroupType,
    tools: McpClientToolI[] = []
): McpClientToolI[] {
    const exceptions = getMcpToolExceptions(parameters);

    return tools.filter((tool) => getGroup(tool) === group && Object.hasOwn(exceptions, tool.name));
}

export function getNewMcpToolPermissions(askAvailable: boolean): McpToolParametersType {
    return {
        readOnlyToolsPermission: 'allow',
        toolFilterType: PERMISSIONS_MODE,
        writeToolsPermission: askAvailable ? 'ask' : 'allow',
    };
}

export function withKnownReadOnlyTools(
    parameters: McpToolParametersType,
    tools?: McpClientToolI[]
): McpToolParametersType {
    if (!tools) {
        return parameters;
    }

    return {...parameters, knownReadOnlyTools: tools.filter((tool) => tool.readOnly).map((tool) => tool.name)};
}

export function convertToMcpToolPermissions(
    parameters: McpToolParametersType,
    gated: boolean,
    tools?: McpClientToolI[]
): McpToolParametersType {
    const {toolFilterType, toolsToExclude, toolsToInclude, ...otherParameters} = parameters;

    const allowedPermission: McpToolPermissionType = gated ? 'ask' : 'allow';
    const included = toolFilterType === 'include';

    const groupPermission = included ? 'block' : allowedPermission;
    const exceptionPermission = included ? allowedPermission : 'block';

    const exceptionNames = included
        ? getStringArray(toolsToInclude)
        : toolFilterType === 'exclude'
          ? getStringArray(toolsToExclude)
          : [];

    return withKnownReadOnlyTools(
        {
            ...otherParameters,
            readOnlyToolsPermission: groupPermission,
            toolFilterType: PERMISSIONS_MODE,
            toolPermissions: Object.fromEntries(exceptionNames.map((name) => [name, exceptionPermission])),
            writeToolsPermission: groupPermission,
        },
        tools
    );
}

export function setMcpToolGroupPermission(
    parameters: McpToolParametersType,
    group: McpToolGroupType,
    permission: McpToolPermissionType,
    tools?: McpClientToolI[]
): McpToolParametersType {
    const changedParameters = {...parameters, [GROUP_PARAMETERS[group].name]: permission};

    if (!tools) {
        return changedParameters;
    }

    const clearedNames = new Set(getMcpToolGroupExceptions(parameters, group, tools).map((tool) => tool.name));

    return withKnownReadOnlyTools(
        {
            ...changedParameters,
            toolPermissions: Object.fromEntries(
                Object.entries(getMcpToolExceptions(parameters)).filter(([name]) => !clearedNames.has(name))
            ),
        },
        tools
    );
}

export function setMcpToolPermission(
    parameters: McpToolParametersType,
    tool: McpClientToolI,
    permission: McpToolPermissionType,
    tools: McpClientToolI[]
): McpToolParametersType {
    const exceptions = Object.entries(getMcpToolExceptions(parameters)).filter(([name]) => name !== tool.name);

    if (permission !== getMcpToolGroupPermission(parameters, getGroup(tool))) {
        exceptions.push([tool.name, permission]);
    }

    return withKnownReadOnlyTools({...parameters, toolPermissions: Object.fromEntries(exceptions)}, tools);
}

export function canAskForApproval(parameters?: McpToolParametersType | null): boolean {
    if (!parameters || !isMcpPermissionsMode(parameters)) {
        return false;
    }

    return (
        getMcpToolGroupPermission(parameters, 'readOnly') === 'ask' ||
        getMcpToolGroupPermission(parameters, 'write') === 'ask' ||
        Object.values(getMcpToolExceptions(parameters)).includes('ask')
    );
}

export function hasOutdatedReadOnlyTools(parameters: McpToolParametersType, tools: McpClientToolI[]): boolean {
    if (getMcpToolGroupPermission(parameters, 'readOnly') === getMcpToolGroupPermission(parameters, 'write')) {
        return false;
    }

    const exceptions = getMcpToolExceptions(parameters);
    const knownReadOnlyTools = new Set(getStringArray(parameters.knownReadOnlyTools));

    return tools.some(
        (tool) => tool.readOnly && !knownReadOnlyTools.has(tool.name) && !Object.hasOwn(exceptions, tool.name)
    );
}
