import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServers from '../McpServers';

const hoisted = vi.hoisted(() => ({
    mcpServersState: {
        allComponentNames: [],
        componentDefinitions: [],
        componentDefinitionsIsLoading: false,
        filterData: {id: undefined, type: 0},
        filteredMcpServers: [],
        mcpProjectsIsLoading: false,
        mcpServersError: null,
        mcpServersIsLoading: false,
        tags: [],
        tagsError: null,
        tagsIsLoading: false,
        uniqueProjects: [],
        validMcpServers: [],
    } as Record<string, unknown>,
    toast: vi.fn(),
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('../hooks/useMcpServers', () => ({
    default: () => hoisted.mcpServersState,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            {children}
        </div>
    ),
}));

vi.mock('@/shared/layout/Header', () => ({
    default: ({right}: {right?: ReactNode}) => <header>{right}</header>,
}));

vi.mock('../components/McpServerDialog', () => ({
    default: () => null,
}));

vi.mock('../components/McpServersLeftSidebarNav', () => ({
    default: () => null,
}));

vi.mock('../components/mcp-server-list/McpServerList', () => ({
    default: ({arrivedMcpServerId}: {arrivedMcpServerId?: string}) => (
        <div data-arrived-id={arrivedMcpServerId ?? ''} data-testid="mcp-server-list" />
    ),
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

const MCP_SERVERS = [
    {id: '1', name: 'Support Desk'},
    {id: '2', name: 'Billing'},
];

const renderMcpServers = (initialEntry = '/automation/mcp-servers') => {
    const queryClient = new QueryClient();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue();

    const result = render(
        <QueryClientProvider client={queryClient}>
            <MemoryRouter initialEntries={[initialEntry]}>
                <McpServers />
            </MemoryRouter>
        </QueryClientProvider>
    );

    return {...result, invalidateQueriesSpy};
};

describe('McpServers', () => {
    beforeEach(() => {
        useCopilotPostTurnRegistry.setState({callbacks: {}});
        hoisted.mcpServersState.mcpServersIsLoading = false;
        hoisted.mcpServersState.tagsIsLoading = false;
        hoisted.mcpServersState.filteredMcpServers = [];
        hoisted.mcpServersState.validMcpServers = [];
        hoisted.toast.mockReset();
    });

    it('should refresh the MCP server queries after a copilot turn for the MCP server source', () => {
        const {invalidateQueriesSpy} = renderMcpServers();

        useCopilotPostTurnRegistry.getState().runFor(Source.MCP_SERVER);

        expect(invalidateQueriesSpy).toHaveBeenCalledTimes(3);
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['workspaceMcpServers']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['mcpProjects']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['mcpProjectsByServerId']});
    });

    it('should not refresh the MCP server queries after a copilot turn for another source', () => {
        const {invalidateQueriesSpy} = renderMcpServers();

        useCopilotPostTurnRegistry.getState().runFor(Source.WORKFLOW_EDITOR);

        expect(invalidateQueriesSpy).not.toHaveBeenCalled();
    });

    it('should unregister the post-turn callback when unmounted', () => {
        const {invalidateQueriesSpy, unmount} = renderMcpServers();

        unmount();

        useCopilotPostTurnRegistry.getState().runFor(Source.MCP_SERVER);

        expect(useCopilotPostTurnRegistry.getState().callbacks[Source.MCP_SERVER]).toBeUndefined();
        expect(invalidateQueriesSpy).not.toHaveBeenCalled();
    });

    it('should hide the sidebar and show the getting-started guide when there are no MCP servers', () => {
        renderMcpServers();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first MCP server')).toBeInTheDocument();
        expect(screen.getByText('Create an MCP server').closest('li')).toHaveAttribute('aria-current', 'step');
        expect(screen.getByText('How MCP servers work')).toBeInTheDocument();
    });

    it('should keep the sidebar hidden while the tags are still loading on an empty page', () => {
        hoisted.mcpServersState.tagsIsLoading = true;

        renderMcpServers();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('should open the MCP server the Command Bar picked', () => {
        hoisted.mcpServersState.filteredMcpServers = MCP_SERVERS;
        hoisted.mcpServersState.validMcpServers = MCP_SERVERS;

        renderMcpServers('/automation/mcp-servers?mcpServerId=2');

        expect(screen.getByTestId('mcp-server-list')).toHaveAttribute('data-arrived-id', '2');
        expect(hoisted.toast).not.toHaveBeenCalled();
    });

    it('should tell the user when the picked MCP server is not in this list', () => {
        hoisted.mcpServersState.filteredMcpServers = MCP_SERVERS;
        hoisted.mcpServersState.validMcpServers = MCP_SERVERS;

        renderMcpServers('/automation/mcp-servers?mcpServerId=9');

        expect(screen.getByTestId('mcp-server-list')).toHaveAttribute('data-arrived-id', '');
        expect(hoisted.toast).toHaveBeenCalledWith(
            'The MCP server is not in this list. It may belong to another environment.'
        );
    });

    it('should wait for the MCP servers to load before resolving the picked server', () => {
        hoisted.mcpServersState.mcpServersIsLoading = true;

        renderMcpServers('/automation/mcp-servers?mcpServerId=2');

        expect(hoisted.toast).not.toHaveBeenCalled();
    });
});
