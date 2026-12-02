import {TooltipProvider} from '@/components/Tooltip/Tooltip';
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
    automationConfigurationsByServerId: {} as Record<string, unknown>,
    hasScope: true,
    integrationConfigurationsByServerId: {} as Record<string, unknown>,
    mcpServersState: {} as Record<string, unknown>,
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/hooks/useMcpServers', () => ({
    default: () => hoisted.mcpServersState,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (query: unknown, variables?: {mcpServerId?: string}) => async () => {
        if (!variables?.mcpServerId) {
            return {};
        }

        if (String(query).includes('mcpAutomationProjectConfigurationsByServerId')) {
            return {
                mcpAutomationProjectConfigurationsByServerId:
                    hoisted.automationConfigurationsByServerId[variables.mcpServerId] ?? [],
            };
        }

        return {
            mcpIntegrationInstanceConfigurationsByServerId:
                hoisted.integrationConfigurationsByServerId[variables.mcpServerId] ?? [],
        };
    },
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/McpServerDialog', () => ({
    default: ({triggerNode}: {triggerNode?: ReactNode}) => <>{triggerNode}</>,
}));

vi.mock('@/ee/pages/embedded/mcp-servers/components/McpServersLeftSidebarNav', () => ({
    default: () => null,
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/ee/pages/embedded/automations/components/automation-executions-sheet/AutomationExecutionsSheet', () => ({
    default: () => null,
}));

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

const renderPage = (initialEntry = '/embedded/mcp-servers2') => {
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});

    return render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <McpServers2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );
};

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'MCP servers'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-server-id'));

describe('McpServers2 (Embedded)', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.automationConfigurationsByServerId = {
            '1': [{id: 'a1', workflows: [{id: 'aw1'}]}],
        };

        hoisted.integrationConfigurationsByServerId = {
            '1': [{id: 'i1', mcpIntegrationInstanceConfigurationWorkflows: [{id: 'iw1'}, null]}],
        };

        hoisted.mcpServersState = {
            allComponentNames: [],
            componentDefinitions: [],
            filterData: {id: undefined, type: 0},
            filteredMcpServers: MCP_SERVERS,
            mcpServersError: null,
            mcpServersIsLoading: false,
            tags: [],
            tagsError: null,
            tagsIsLoading: false,
            uniqueIntegrations: [],
            validMcpServerIds: new Set(MCP_SERVERS.map((mcpServer) => mcpServer.id)),
            validMcpServers: MCP_SERVERS,
        };
    });

    it('hides the create button from a member who may not create an MCP server', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New MCP Server'})).not.toBeInTheDocument();
    });

    it('lists the servers by name with component, integration and automation tools counted together', async () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All MCP servers/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['3', '2', '1']);
        expect(await screen.findByText('4 tools')).toBeInTheDocument();
    });

    it('flags an enabled server without tools and narrows the list to it from the filter menu', async () => {
        renderPage();

        await screen.findByText('4 tools');

        expect(screen.getAllByText('Needs attention')).toHaveLength(1);

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort.*1 need attention/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /Needs attention/}));

        expect(getRowIds()).toEqual(['2']);
    });

    it('opens the server sheet with its workflow tool count when a row is clicked', async () => {
        renderPage();

        await screen.findByText('4 tools');

        await userEvent.click(screen.getByRole('button', {name: 'Support Desk'}));

        expect(screen.getByRole('dialog', {name: 'Support Desk'})).toHaveTextContent('2 workflow tools');
    });

    it('puts the search, the filter menu and the new server button in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search MCP servers'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: 'New MCP Server'})).toBeInTheDocument();
    });

    it('names the selected integration in the title', () => {
        hoisted.mcpServersState.filterData = {id: '5', type: 1};
        hoisted.mcpServersState.uniqueIntegrations = [{id: '5', name: 'Acme'}];

        renderPage('/embedded/mcp-servers2?integrationId=5');

        expect(screen.getByRole('heading', {name: /Acme/})).toHaveTextContent('3');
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
        expect(screen.getByRole('link', {name: /How MCP servers work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/embedded/configure/mcp-servers'
        );
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        hoisted.mcpServersState.filterData = {id: '9', type: 2};
        hoisted.mcpServersState.filteredMcpServers = [];

        renderPage('/embedded/mcp-servers2?tagId=9');

        expect(screen.getByText('No matching MCP servers')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
