import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {Connections2} from '../Connections2';

const COMPONENT_DEFINITIONS = [
    {icon: '', name: 'gmail', title: 'Gmail', version: 1},
    {icon: '', name: 'slack', title: 'Slack', version: 1},
];

const CONNECTIONS = [
    {
        active: true,
        componentName: 'slack',
        connectionVersion: 1,
        createdDate: new Date('2026-01-01T10:00:00Z'),
        credentialStatus: 'VALID',
        id: 1,
        name: 'Alpha Slack',
        parameters: {},
        shared: true,
        tags: [],
    },
    {
        active: false,
        componentName: 'gmail',
        connectionVersion: 1,
        createdDate: new Date('2026-03-01T10:00:00Z'),
        credentialStatus: 'VALID',
        id: 2,
        name: 'Beta Gmail',
        parameters: {},
        tags: [],
    },
    {
        active: true,
        componentName: 'slack',
        connectionVersion: 1,
        createdDate: new Date('2026-02-01T10:00:00Z'),
        credentialStatus: 'INVALID',
        id: 3,
        name: 'Gamma Slack',
        parameters: {},
        tags: [],
    },
];

const CONNECTED_USER_CONNECTIONS = [
    {
        active: false,
        componentName: 'gmail',
        connectionVersion: 1,
        credentialStatus: 'VALID',
        id: 11,
        name: 'Provisioned Gmail',
        origin: 'PROVISIONED',
        parameters: {},
        tags: [],
    },
    {
        active: false,
        componentName: 'slack',
        connectionVersion: 1,
        credentialStatus: 'VALID',
        id: 12,
        name: 'Own Slack',
        origin: 'SELF_SERVE',
        parameters: {},
        tags: [],
    },
];

const hoisted = vi.hoisted(() => ({
    connectedUser: undefined as unknown,
    connectedUserConnections: [] as unknown[],
    connections: [] as unknown[],
    hasScope: true,
    integrationConnectionWorkflows: [] as unknown[],
}));

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => hoisted.hasScope,
}));

vi.mock('@/ee/shared/queries/embedded/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: COMPONENT_DEFINITIONS, isLoading: false}),
}));

vi.mock('@/ee/shared/queries/embedded/connections.queries', () => ({
    ConnectionKeys: {connectionTags: ['connectionTags'], connections: ['connections']},
    useGetAllConnectedUserConnectionsQuery: (_connectedUserId: number, enabled: boolean) => ({
        data: enabled ? hoisted.connectedUserConnections : undefined,
        error: null,
        isLoading: false,
    }),
    useGetConnectionTagsQuery: () => ({data: [], error: null, isLoading: false}),
    useGetConnectionsQuery: (_request: unknown, enabled = true) => ({
        data: enabled ? hoisted.connections : undefined,
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/ee/shared/queries/embedded/connectedUsers.queries', () => ({
    useGetConnectedUserQuery: (_connectedUserId: number, enabled: boolean) => ({
        data: enabled ? hoisted.connectedUser : undefined,
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useIntegrationConnectionWorkflowsQuery: (_variables: unknown, options?: {enabled?: boolean}) => ({
        data: options?.enabled ? {integrationConnectionWorkflows: hoisted.integrationConnectionWorkflows} : undefined,
        isLoading: false,
    }),
}));

vi.mock('@/ee/pages/embedded/shared/useOpenInEmbeddedEditor', () => ({
    default: () => ({openIntegrationWorkflow: vi.fn()}),
}));

vi.mock('@/ee/pages/embedded/connections/components/ConnectedUserFilterNav', () => ({
    default: () => null,
    getConnectedUserLabel: (connectedUser: {externalId: string; name?: string}) =>
        connectedUser.name || connectedUser.externalId,
}));

vi.mock('@/shared/components/connection/ConnectionsLeftSidebarNav', () => ({
    default: () => null,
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

const renderPage = (initialEntry = '/embedded/connections2') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <Connections2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowNames = (container: HTMLElement = document.body) =>
    Array.from(container.querySelectorAll('[data-connection-row]')).map(
        (row) => row.querySelector('[title]')?.getAttribute('title') ?? ''
    );

describe('Connections2 (Embedded)', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.connectedUser = undefined;
        hoisted.connectedUserConnections = CONNECTED_USER_CONNECTIONS;
        hoisted.connections = CONNECTIONS;
        hoisted.integrationConnectionWorkflows = [
            {
                id: 'w1',
                parentId: '5',
                parentName: 'Acme',
                parentType: 'INTEGRATION',
                parentVersion: 2,
                usage: 'DEPLOYMENT',
                workflowId: 'wf1',
                workflowName: 'Sync tickets',
                workflowUuid: 'uuid-1',
            },
            {
                id: 'w2',
                parentId: '7',
                parentName: 'Jane',
                parentType: 'CONNECTED_USER',
                parentVersion: 0,
                usage: 'DEPLOYMENT',
                workflowId: 'wf2',
                workflowName: 'Jane’s workflow',
                workflowUuid: null,
            },
        ];
    });

    it('hides the create button from a member who may not create a connection', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New Connection'})).not.toBeInTheDocument();
    });

    it('pins the broken connection above the rest and marks the shared one', () => {
        renderPage();

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All connections3');
        expect(getRowNames(screen.getByRole('region', {name: 'Needs attention'}))).toEqual(['Gamma Slack']);
        expect(getRowNames(screen.getByRole('region', {name: 'Everything else'}))).toEqual([
            'Alpha Slack',
            'Beta Gmail',
        ]);

        const sharedRow = screen.getByTitle('Alpha Slack').closest('li')!;

        expect(within(sharedRow).getByText('Shared')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Connection'})).toBeInTheDocument();
    });

    it('lists the integration and connected user workflows that use a connection once its row opens', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Show the workflows that use Alpha Slack'}));

        const usage = screen.getByRole('region', {name: 'Workflows that use Alpha Slack'});

        expect(within(usage).getByText('Sync tickets')).toBeInTheDocument();
        expect(within(usage).getByText('Integration:')).toBeInTheDocument();
        expect(within(usage).getByText('Connected user:')).toBeInTheDocument();
    });

    it('shows only unused connections under the unused status filter', () => {
        renderPage('/embedded/connections2?status=unused');

        expect(getRowNames()).toEqual(['Beta Gmail']);
    });

    it("shows a connected user's own connections with their origin, and no new connection button", () => {
        hoisted.connectedUser = {environmentId: 0, externalId: 'jane-1', id: 7, integrationInstances: [], name: 'Jane'};

        renderPage('/embedded/connections2?connectedUserId=7');

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('Jane2');
        expect(getRowNames()).toEqual(['Own Slack', 'Provisioned Gmail']);
        expect(within(screen.getByTitle('Own Slack').closest('li')!).getByText('Self-created')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'New Connection'})).not.toBeInTheDocument();
    });

    it('hides the sidebar and invites the first connection when there are none', () => {
        hoisted.connections = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first connection')).toBeInTheDocument();
    });

    it('tells a sidebar filter that matched nothing apart from a first run', () => {
        hoisted.connections = [];

        renderPage('/embedded/connections2?tagId=9');

        expect(screen.getByText('No Matching Connections')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
