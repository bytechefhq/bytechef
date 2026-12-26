import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServers2 from '../McpServers2';

const MCP_SERVERS = [
    {
        enabled: true,
        environmentId: '1',
        id: '1',
        lastModifiedDate: '2026-04-01T10:00:00Z',
        mcpComponents: [{id: 'c1', mcpTools: [{id: 't1'}, {id: 't2'}]}],
        name: 'Support Desk',
        tags: [],
        url: 'https://mcp.example/1',
    },
    {
        enabled: true,
        environmentId: '1',
        id: '2',
        lastModifiedDate: '2026-03-01T10:00:00Z',
        mcpComponents: [],
        name: 'Billing',
        tags: [],
        url: 'https://mcp.example/2',
    },
    {
        enabled: false,
        environmentId: '1',
        id: '3',
        lastModifiedDate: '2026-02-01T10:00:00Z',
        mcpComponents: [],
        name: 'Archive',
        tags: [],
        url: 'https://mcp.example/3',
    },
];

const hoisted = vi.hoisted(() => ({
    hasScope: true,
    mcpProjectsByServerId: {} as Record<string, unknown>,
    mcpServersState: {} as Record<string, unknown>,
    toast: vi.fn(),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.hasScope,
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('@/pages/automation/mcp-servers/hooks/useMcpServers', () => ({
    default: () => hoisted.mcpServersState,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (_query: unknown, variables?: {mcpServerId?: string}) => async () =>
        variables?.mcpServerId
            ? {mcpProjectsByServerId: hoisted.mcpProjectsByServerId[variables.mcpServerId] ?? []}
            : {},
}));

vi.mock('@/pages/automation/mcp-servers/components/McpServerDialog', () => ({
    default: ({triggerNode}: {triggerNode?: ReactNode}) => <>{triggerNode}</>,
}));

vi.mock('@/pages/automation/mcp-servers/components/McpServersLeftSidebarNav', () => ({
    default: () => null,
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/shared/components/mcp-server/McpServerSheet', () => ({
    default: ({mcpServer, workflowToolCount}: {mcpServer: {name: string}; workflowToolCount?: number}) => (
        <div aria-label={mcpServer.name} role="dialog">
            {`${workflowToolCount} workflow tools`}
        </div>
    ),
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

const renderPage = (initialEntry = '/automation/mcp-servers2') => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

    const result = render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <McpServers2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

    return {...result, invalidateQueriesSpy};
};

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'MCP servers'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-server-id'));

describe('McpServers2', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        useCopilotPostTurnRegistry.setState({callbacks: {}});

        hoisted.mcpProjectsByServerId = {
            '1': [{id: 'p1', mcpProjectWorkflows: [{id: 'w1'}]}],
        };

        hoisted.mcpServersState = {
            allComponentNames: [],
            componentDefinitions: [],
            componentDefinitionsIsLoading: false,
            filterData: {id: undefined, type: 0},
            filteredMcpServers: MCP_SERVERS,
            mcpProjectsIsLoading: false,
            mcpServersError: null,
            mcpServersIsLoading: false,
            tags: [],
            tagsError: null,
            tagsIsLoading: false,
            uniqueProjects: [],
            validMcpServers: MCP_SERVERS,
        };
    });

    it('hides the create button from a member who may not create an MCP server', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New MCP Server'})).not.toBeInTheDocument();
    });

    it('lists the servers by name with their component and workflow tools counted together', async () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All MCP servers/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['3', '2', '1']);
        expect(await screen.findByText('3 tools')).toBeInTheDocument();
    });

    it('flags an enabled server without tools and narrows the list to it from the filter menu', async () => {
        renderPage();

        await screen.findByText('3 tools');

        expect(screen.getAllByText('Needs attention')).toHaveLength(1);

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort.*1 need attention/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /Needs attention/}));

        expect(getRowIds()).toEqual(['2']);
    });

    it('opens the server sheet with its workflow tool count when a row is clicked', async () => {
        renderPage();

        await screen.findByText('3 tools');

        await userEvent.click(screen.getByRole('button', {name: 'Support Desk'}));

        expect(screen.getByRole('dialog', {name: 'Support Desk'})).toHaveTextContent('1 workflow tools');
    });

    it('puts the search, the filter menu and the new server button in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search MCP servers'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: 'New MCP Server'})).toBeInTheDocument();
    });

    it('shows header and list placeholders instead of loading dots while loading', () => {
        hoisted.mcpServersState.mcpServersIsLoading = true;
        hoisted.mcpServersState.filteredMcpServers = [];
        hoisted.mcpServersState.validMcpServers = [];

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading MCP servers')).toHaveAttribute('aria-busy', 'true');
    });

    it('hides the sidebar and shows the getting-started guide when there are no MCP servers', () => {
        hoisted.mcpServersState.filteredMcpServers = [];
        hoisted.mcpServersState.validMcpServers = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first MCP server')).toBeInTheDocument();
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        hoisted.mcpServersState.filterData = {id: '9', type: 2};
        hoisted.mcpServersState.filteredMcpServers = [];

        renderPage('/automation/mcp-servers2?tagId=9');

        expect(screen.getByText('No matching MCP servers')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });

    it('refreshes the servers and their tools after a copilot turn for MCP servers', () => {
        const {invalidateQueriesSpy} = renderPage();

        invalidateQueriesSpy.mockClear();

        useCopilotPostTurnRegistry.getState().runFor(Source.MCP_SERVER);

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['workspaceMcpServers']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['mcpProjects']});
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['mcpProjectsByServerId']});
    });

    it('opens and highlights the MCP server the Command Bar picked', async () => {
        hoisted.toast.mockReset();

        renderPage('/automation/mcp-servers2?mcpServerId=2');

        expect(await screen.findByRole('dialog', {name: 'Billing'})).toBeInTheDocument();
        expect(screen.queryByRole('dialog', {name: 'Support Desk'})).not.toBeInTheDocument();

        const arrivedRow = document.querySelector('[data-list-arrival]');

        expect(arrivedRow).toHaveAttribute('data-server-id', '2');
        expect(arrivedRow?.firstElementChild).toHaveClass(LIST_ROW_ARRIVED_CLASS_NAME);
        expect(hoisted.toast).not.toHaveBeenCalled();
    });

    it('tells the user when the picked MCP server is not in this list', () => {
        hoisted.toast.mockReset();

        renderPage('/automation/mcp-servers2?mcpServerId=9');

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(document.querySelector('[data-list-arrival]')).toBeNull();
        expect(hoisted.toast).toHaveBeenCalledWith(
            'The MCP server is not in this list. It may belong to another environment.'
        );
    });

    it('waits for the MCP servers to load before resolving the picked one', () => {
        hoisted.toast.mockReset();
        hoisted.mcpServersState.mcpServersIsLoading = true;

        renderPage('/automation/mcp-servers2?mcpServerId=2');

        expect(hoisted.toast).not.toHaveBeenCalled();
    });
});
