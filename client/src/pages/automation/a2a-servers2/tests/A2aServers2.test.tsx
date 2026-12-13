import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import A2aServers2 from '../A2aServers2';

const A2A_SERVERS = [
    {
        authenticationRequired: true,
        description: 'Answers support tickets',
        enabled: true,
        environmentId: '1',
        id: '1',
        lastModifiedDate: '2026-04-01T10:00:00Z',
        name: 'Support Agent',
        tags: [],
    },
    {
        authenticationRequired: false,
        enabled: true,
        environmentId: '1',
        id: '2',
        lastModifiedDate: '2026-03-01T10:00:00Z',
        name: 'Billing Agent',
        tags: [],
    },
    {
        authenticationRequired: false,
        enabled: false,
        environmentId: '1',
        id: '3',
        lastModifiedDate: '2026-02-01T10:00:00Z',
        name: 'Archive Agent',
        tags: [],
    },
];

const hoisted = vi.hoisted(() => ({
    a2aProjectsByServerId: {} as Record<string, unknown>,
    a2aServersState: {} as Record<string, unknown>,
    toast: vi.fn(),
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

vi.mock('@/pages/automation/a2a-servers/hooks/useA2aServers', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    default: () => hoisted.a2aServersState,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (_query: unknown, variables?: {a2aServerId?: string}) => async () =>
        variables?.a2aServerId
            ? {a2aProjectsByServerId: hoisted.a2aProjectsByServerId[variables.a2aServerId] ?? []}
            : {},
}));

vi.mock('@/pages/automation/a2a-servers/components/A2aServerDialog', () => ({
    default: ({triggerNode}: {triggerNode?: ReactNode}) => <>{triggerNode}</>,
}));

vi.mock('@/pages/automation/a2a-servers/components/A2aServersLeftSidebarNav', () => ({
    default: () => null,
}));

vi.mock(
    '@/pages/automation/project-deployments/components/project-deployment-workflow-executions-sheet/ProjectDeploymentWorkflowExecutionsSheet',
    () => ({default: () => null})
);

vi.mock('@/pages/automation/a2a-servers/components/A2aServerSheet', () => ({
    default: ({a2aServer}: {a2aServer: {name: string}}) => <div aria-label={a2aServer.name} role="dialog" />,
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

const renderPage = (initialEntry = '/automation/a2a-servers2') =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <A2aServers2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'A2A servers'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-server-id'));

describe('A2aServers2', () => {
    beforeEach(() => {
        hoisted.a2aProjectsByServerId = {
            '1': [
                {id: 'p1', workflowIds: ['w1', 'w2']},
                {id: 'p2', workflowIds: ['w3']},
            ],
        };

        hoisted.a2aServersState = {
            a2aProjectsIsLoading: false,
            a2aServers: A2A_SERVERS,
            a2aServersError: null,
            a2aServersIsLoading: false,
            filterData: {id: undefined, type: 0},
            filteredA2aServers: A2A_SERVERS,
            tags: [],
            tagsError: null,
            tagsIsLoading: false,
            uniqueProjects: [],
        };
    });

    it('lists the servers by name with their skills counted across projects', async () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All A2A servers/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['3', '2', '1']);
        expect(await screen.findByText('3 skills')).toBeInTheDocument();
        expect(screen.getByText('Auth required')).toBeInTheDocument();
    });

    it('flags an enabled server without skills and narrows the list to it from the filter menu', async () => {
        renderPage();

        await screen.findByText('3 skills');

        await userEvent.click(screen.getByRole('button', {name: /^Filter and sort.*1 need attention/}));
        await userEvent.click(screen.getByRole('menuitemradio', {name: /Needs attention/}));

        expect(getRowIds()).toEqual(['2']);
    });

    it('opens the server sheet when its name is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Billing Agent'}));

        expect(screen.getByRole('dialog', {name: 'Billing Agent'})).toBeInTheDocument();
    });

    it('puts the search, the filter menu and the new server button in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search A2A servers'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: 'New A2A Server'})).toBeInTheDocument();
    });

    it('shows header and list placeholders instead of loading dots while loading', () => {
        hoisted.a2aServersState.a2aServersIsLoading = true;
        hoisted.a2aServersState.a2aServers = [];
        hoisted.a2aServersState.filteredA2aServers = [];

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading A2A servers')).toHaveAttribute('aria-busy', 'true');
    });

    it('hides the sidebar and shows the getting-started guide when there are no A2A servers', () => {
        hoisted.a2aServersState.a2aServers = [];
        hoisted.a2aServersState.filteredA2aServers = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first A2A server')).toBeInTheDocument();
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        hoisted.a2aServersState.filterData = {id: '9', type: 1};
        hoisted.a2aServersState.filteredA2aServers = [];

        renderPage('/automation/a2a-servers2?tagId=9');

        expect(screen.getByText('No matching A2A servers')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });

    it('opens and highlights the A2A server the Command Bar picked', async () => {
        hoisted.toast.mockReset();

        renderPage('/automation/a2a-servers2?a2aServerId=2');

        expect(await screen.findByRole('dialog', {name: 'Billing Agent'})).toBeInTheDocument();
        expect(screen.queryByRole('dialog', {name: 'Support Agent'})).not.toBeInTheDocument();

        const arrivedRow = document.querySelector('[data-list-arrival]');

        expect(arrivedRow).toHaveAttribute('data-server-id', '2');
        expect(arrivedRow?.firstElementChild).toHaveClass(LIST_ROW_ARRIVED_CLASS_NAME);
        expect(hoisted.toast).not.toHaveBeenCalled();
    });

    it('tells the user when the picked A2A server is not in this list', () => {
        hoisted.toast.mockReset();

        renderPage('/automation/a2a-servers2?a2aServerId=9');

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(document.querySelector('[data-list-arrival]')).toBeNull();
        expect(hoisted.toast).toHaveBeenCalledWith(
            'The A2A server is not in this list. It may belong to another environment.'
        );
    });

    it('waits for the A2A servers to load before resolving the picked one', () => {
        hoisted.toast.mockReset();
        hoisted.a2aServersState.a2aServersIsLoading = true;

        renderPage('/automation/a2a-servers2?a2aServerId=2');

        expect(hoisted.toast).not.toHaveBeenCalled();
    });
});
