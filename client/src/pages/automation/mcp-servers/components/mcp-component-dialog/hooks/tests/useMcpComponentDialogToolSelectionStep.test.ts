import {McpComponent, McpToolsByComponentIdQuery} from '@/shared/middleware/graphql';
import {ComponentDefinitionBasic} from '@/shared/middleware/platform/configuration';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useMcpComponentDialogToolSelectionStep from '../useMcpComponentDialogToolSelectionStep';

const hoisted = vi.hoisted(() => ({
    catalogEntries: [] as {slug: string; url: string}[],
    connections: [] as {connectionParameters?: {url?: string}; id: number; name: string}[],
    useGetComponentDefinitionQuery: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: hoisted.connections, isLoading: false, refetch: vi.fn()}),
}));

vi.mock('@/shared/components/mcp-server/hooks/useMcpServerCatalogTab', () => ({
    default: () => ({catalogEntries: hoisted.catalogEntries}),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: hoisted.useGetComponentDefinitionQuery,
}));

const clusterElements = [
    {
        componentName: 'hubspot',
        componentVersion: 1,
        description: 'Create a contact',
        name: 'createContact',
        title: 'Create Contact',
        type: 'TOOLS',
    },
];

describe('useMcpComponentDialogToolSelectionStep', () => {
    beforeEach(() => {
        hoisted.catalogEntries = [];
        hoisted.connections = [];
        hoisted.useGetComponentDefinitionQuery.mockReset();
        hoisted.useGetComponentDefinitionQuery.mockReturnValue({data: {clusterElements}, isLoading: false});
    });

    it('pre-selects the saved tools that the component still offers', () => {
        const onToolsChange = vi.fn();

        renderHook(() =>
            useMcpComponentDialogToolSelectionStep({
                existingTools: {
                    mcpToolsByComponentId: [
                        {name: 'createContact', parameters: {firstName: "=fromAi('firstName', 'STRING')"}},
                    ],
                } as unknown as McpToolsByComponentIdQuery,
                mcpComponent: undefined as unknown as McpComponent,
                onConnectionChange: vi.fn(),
                onToolsChange,
                open: true,
                selectedComponent: {name: 'hubspot', version: 1} as ComponentDefinitionBasic,
                selectedTools: [],
            })
        );

        expect(onToolsChange).toHaveBeenCalledWith([
            {
                componentName: 'hubspot',
                componentVersion: 1,
                description: 'Create a contact',
                name: 'createContact',
                title: 'Create Contact',
            },
        ]);
    });

    describe('connections of a catalog MCP server', () => {
        const NOTION_WORK = {connectionParameters: {url: 'https://mcp.notion.com/mcp'}, id: 1, name: 'Notion work'};
        const NOTION_TRAILING_SLASH = {
            connectionParameters: {url: 'https://mcp.notion.com/mcp/'},
            id: 2,
            name: 'Notion home',
        };
        const LINEAR = {connectionParameters: {url: 'https://mcp.linear.app/mcp'}, id: 3, name: 'Linear'};
        const WITHOUT_URL = {id: 4, name: 'Unknown'};

        const renderConnectionsHook = (catalogEntrySlug: string | null) =>
            renderHook(() =>
                useMcpComponentDialogToolSelectionStep({
                    catalogEntrySlug,
                    onConnectionChange: vi.fn(),
                    onToolsChange: vi.fn(),
                    open: true,
                    selectedComponent: {name: 'mcpClient', version: 1} as ComponentDefinitionBasic,
                    selectedTools: [],
                })
            );

        beforeEach(() => {
            hoisted.catalogEntries = [{slug: 'notion', url: 'https://mcp.notion.com/mcp'}];
            hoisted.connections = [NOTION_WORK, NOTION_TRAILING_SLASH, LINEAR, WITHOUT_URL];
        });

        it('lists only the connections to the chosen catalog server', () => {
            const {result} = renderConnectionsHook('notion');

            expect(result.current.connections.map((connection) => connection.name)).toEqual([
                'Notion work',
                'Notion home',
            ]);
        });

        it('matches the connections of a catalog server whose URL has placeholders', () => {
            hoisted.catalogEntries = [{slug: 'acme', url: 'https://{tenant}.acme.com/mcp'}];
            hoisted.connections = [
                {connectionParameters: {url: 'https://Team.ACME.com/mcp/'}, id: 5, name: 'Acme team'},
                {connectionParameters: {url: 'https://team.acme.com/other/mcp'}, id: 6, name: 'Acme other path'},
                {connectionParameters: {url: 'https://evil.com/x.acme.com/mcp'}, id: 7, name: 'Not Acme'},
                LINEAR,
            ];

            const {result} = renderConnectionsHook('acme');

            expect(result.current.connections.map((connection) => connection.name)).toEqual(['Acme team']);
        });

        it('lists every connection for a custom MCP server', () => {
            const {result} = renderConnectionsHook(null);

            expect(result.current.connections).toHaveLength(4);
        });

        it('lists every connection while the catalog entry is unknown', () => {
            const {result} = renderConnectionsHook('unknown-server');

            expect(result.current.connections).toHaveLength(4);
        });
    });

    describe('single tool preselection', () => {
        const renderSelectionHook = (preselectSingleTool: boolean, selectedTools = [] as never[]) => {
            const onToolsChange = vi.fn();

            renderHook(() =>
                useMcpComponentDialogToolSelectionStep({
                    onConnectionChange: vi.fn(),
                    onToolsChange,
                    open: true,
                    preselectSingleTool,
                    selectedComponent: {name: 'hubspot', version: 1} as ComponentDefinitionBasic,
                    selectedTools,
                })
            );

            return onToolsChange;
        };

        it('selects the only tool of the component when asked to', () => {
            const onToolsChange = renderSelectionHook(true);

            expect(onToolsChange).toHaveBeenCalledWith([
                {
                    componentName: 'hubspot',
                    componentVersion: 1,
                    description: 'Create a contact',
                    name: 'createContact',
                    title: 'Create Contact',
                },
            ]);
        });

        it('leaves the selection alone when not asked to', () => {
            const onToolsChange = renderSelectionHook(false);

            expect(onToolsChange).not.toHaveBeenCalled();
        });

        it('always selects a component whose only tool provides a set of tools', () => {
            hoisted.useGetComponentDefinitionQuery.mockReturnValue({
                data: {clusterElements: [{...clusterElements[0], toolsProvider: true}]},
                isLoading: false,
            });

            const onToolsChange = renderSelectionHook(false);

            expect(onToolsChange).toHaveBeenCalledWith([expect.objectContaining({name: 'createContact'})]);
        });

        it('leaves the selection alone when the component has several tools', () => {
            hoisted.useGetComponentDefinitionQuery.mockReturnValue({
                data: {clusterElements: [...clusterElements, {...clusterElements[0], name: 'updateContact'}]},
                isLoading: false,
            });

            const onToolsChange = renderSelectionHook(true);

            expect(onToolsChange).not.toHaveBeenCalled();
        });
    });
});
