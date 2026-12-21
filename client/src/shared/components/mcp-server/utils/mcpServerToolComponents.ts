export const MCP_CLIENT_COMPONENT_NAME = 'mcpClient';

export const MCP_CLIENT_TOOLS_NAME = 'mcpTools';

export function isMcpServerToolComponent(mcpComponent?: {componentName: string} | null): boolean {
    return mcpComponent?.componentName === MCP_CLIENT_COMPONENT_NAME;
}

export interface McpServerToolSelectionI {
    filterType: 'all' | 'exclude' | 'include';
    summary: string;
    toolNames: string[];
}

const getStringArray = (value: unknown): string[] =>
    Array.isArray(value) ? value.filter((item): item is string => typeof item === 'string') : [];

const pluralizeTools = (count: number) => (count === 1 ? '1 tool' : `${count} tools`);

export function getMcpServerToolSelection(parameters?: Record<string, unknown> | null): McpServerToolSelectionI {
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
