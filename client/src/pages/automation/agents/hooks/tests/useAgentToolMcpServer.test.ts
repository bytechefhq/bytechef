import {AiAgentElement} from '@/shared/middleware/graphql';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useAgentToolMcpServer from '../useAgentToolMcpServer';

const hoisted = vi.hoisted(() => ({
    useGetComponentDefinitionsQuery: vi.fn(),
    useGetWorkspaceConnectionsQuery: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 3}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: hoisted.useGetWorkspaceConnectionsQuery,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: hoisted.useGetComponentDefinitionsQuery,
}));

vi.mock('@/shared/components/mcp-server/hooks/useMcpServerCatalogTab', () => ({
    default: () => ({
        catalogEntries: [
            {component: 'notion', slug: 'notion', title: 'Notion', url: 'https://mcp.notion.com/mcp'},
            {component: null, slug: 'linear', title: 'Linear', url: 'https://mcp.linear.app/mcp'},
        ],
        isMcpServerToolsTabEnabled: true,
    }),
}));

const buildElement = (connectionId: string | null, componentName = 'mcpClient', actionName = 'mcpTools') =>
    ({
        connectionId,
        id: 'tool-1',
        kind: 'TOOL',
        parameters: {actionName, componentName, componentVersion: 1},
        position: 0,
    }) as AiAgentElement;

describe('useAgentToolMcpServer', () => {
    beforeEach(() => {
        hoisted.useGetComponentDefinitionsQuery
            .mockReset()
            .mockImplementation((_, enabled) => ({data: enabled ? [{icon: 'notion.svg', name: 'notion'}] : undefined}));
        hoisted.useGetWorkspaceConnectionsQuery.mockReset().mockReturnValue({
            data: [
                {connectionParameters: {url: 'https://mcp.notion.com/mcp'}, id: 4, name: 'Team Notion'},
                {connectionParameters: {url: 'https://mcp.linear.app/mcp'}, id: 5, name: 'Team Linear'},
                {connectionParameters: {url: 'https://mcp.internal.example.com/mcp'}, id: 6, name: 'Team Internal'},
                {id: 7, name: 'No URL'},
            ],
        });
    });

    it('names the catalog server of the connection', () => {
        const {result} = renderHook(() => useAgentToolMcpServer(buildElement('4')));

        expect(result.current).toEqual({connectionName: 'Team Notion', icon: 'notion.svg', title: 'Notion'});
        expect(hoisted.useGetWorkspaceConnectionsQuery).toHaveBeenCalledWith(
            {componentName: 'mcpClient', environmentId: 2, id: 3},
            true
        );
    });

    it('leaves the icon out when the entry maps to no component', () => {
        const {result} = renderHook(() => useAgentToolMcpServer(buildElement('5')));

        expect(result.current).toEqual({connectionName: 'Team Linear', icon: undefined, title: 'Linear'});
        expect(hoisted.useGetComponentDefinitionsQuery).toHaveBeenLastCalledWith({actionDefinitions: true}, false);
    });

    it.each([
        ['6', 'Team Internal'],
        ['7', 'No URL'],
    ])('returns only the connection name of connection %s outside the catalog', (connectionId, connectionName) => {
        const {result} = renderHook(() => useAgentToolMcpServer(buildElement(connectionId)));

        expect(result.current).toEqual({connectionName, icon: undefined, title: undefined});
    });

    it.each([['99'], [null]])('returns nothing when connection %s is not in the list', (connectionId) => {
        const {result} = renderHook(() => useAgentToolMcpServer(buildElement(connectionId)));

        expect(result.current).toBeUndefined();
    });

    it('returns nothing and loads no connections for another tool', () => {
        const {result} = renderHook(() => useAgentToolMcpServer(buildElement('4', 'stripe', 'createRefund')));

        expect(result.current).toBeUndefined();
        expect(hoisted.useGetWorkspaceConnectionsQuery).toHaveBeenCalledWith(expect.anything(), false);
    });
});
