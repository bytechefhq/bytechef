import {
    MCP_TOOL_PERMISSION_LABELS,
    getMcpToolExceptions,
    getMcpToolGroupPermission,
    getStringArray,
    isMcpPermissionsMode,
} from './mcpToolPermissions';

export const MCP_CLIENT_COMPONENT_NAME = 'mcpClient';

export const MCP_CLIENT_TOOLS_NAME = 'mcpTools';

export function isMcpServerToolComponent(mcpComponent?: {componentName: string} | null): boolean {
    return mcpComponent?.componentName === MCP_CLIENT_COMPONENT_NAME;
}

export function isMcpServerTools(componentName?: string | null, toolName?: string | null): boolean {
    return componentName === MCP_CLIENT_COMPONENT_NAME && toolName === MCP_CLIENT_TOOLS_NAME;
}

export interface McpServerToolSelectionI {
    filterType: 'all' | 'exclude' | 'include' | 'permissions';
    summary: string;
    toolNames: string[];
}

const pluralizeTools = (count: number) => (count === 1 ? '1 tool' : `${count} tools`);

export function getMcpServerToolSelection(parameters?: Record<string, unknown> | null): McpServerToolSelectionI {
    if (parameters && isMcpPermissionsMode(parameters)) {
        const exceptionCount = Object.keys(getMcpToolExceptions(parameters)).length;

        const summary = [
            `Read-only: ${MCP_TOOL_PERMISSION_LABELS[getMcpToolGroupPermission(parameters, 'readOnly')]}`,
            `Write: ${MCP_TOOL_PERMISSION_LABELS[getMcpToolGroupPermission(parameters, 'write')]}`,
            ...(exceptionCount ? [exceptionCount === 1 ? '1 exception' : `${exceptionCount} exceptions`] : []),
        ].join(', ');

        return {filterType: 'permissions', summary, toolNames: []};
    }

    const filterType = parameters?.toolFilterType;

    if (filterType === 'include') {
        const toolNames = getStringArray(parameters?.toolsToInclude);

        return {filterType, summary: pluralizeTools(toolNames.length), toolNames};
    }

    if (filterType === 'exclude') {
        const toolNames = getStringArray(parameters?.toolsToExclude);

        return {
            filterType,
            summary: toolNames.length ? `All but ${pluralizeTools(toolNames.length)}` : 'All tools',
            toolNames,
        };
    }

    return {filterType: 'all', summary: 'All tools', toolNames: []};
}
