import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {fireEvent, render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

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

const hoisted = vi.hoisted(() => ({
    connections: [] as unknown[],
}));

vi.mock('@/pages/automation/connections2/components/LazyConnectionDialog', () => ({
    default: () => <div aria-label="New connection" role="dialog" />,
    preloadConnectionDialog: () => undefined,
}));

vi.mock('@/shared/queries/automation/componentDefinitions.queries', () => ({
    useGetComponentDefinitionsQuery: () => ({data: COMPONENT_DEFINITIONS, isLoading: false}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    ConnectionKeys: {connectionTags: ['connectionTags'], connections: ['connections']},
    useGetConnectionTagsQuery: () => ({data: [], error: null, isLoading: false}),
    useGetWorkspaceConnectionsQuery: () => ({data: hoisted.connections, error: null, isLoading: false}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/pages/automation/project-deployments/hooks/useOpenInProject', () => ({
    default: () => ({openProjectWorkflow: vi.fn()}),
}));

vi.mock('@/pages/automation/connections2/hooks/useOpenByDefaultConnections', () => ({
    useOpenByDefaultConnections: () => ({firstListReady: true, openByDefaultConnectionIds: new Set()}),
}));

vi.mock('@/shared/components/connection/ConnectionsLeftSidebarNav', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/connections2/components/ConnectionRow', () => ({
    default: ({arrived, connection}: {arrived?: boolean; connection: {id: number; name: string}}) => (
        <li data-arrived={String(!!arrived)} data-connection-id={connection.id}>
            {connection.name}
        </li>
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

const renderPage = (initialEntry = '/automation/connections2') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <Connections2 />
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = (container: HTMLElement = document.body) =>
    Array.from(container.querySelectorAll('[data-connection-id]')).map((row) => row.getAttribute('data-connection-id'));

describe('Connections2', () => {
    beforeEach(() => {
        hoisted.connections = CONNECTIONS;
    });

    afterEach(() => {
        useCommandIntentStore.getState().reset();
    });

    it('opens the new connection dialog for the create connection command', () => {
        useCommandIntentStore.getState().publish('connection.create');

        renderPage();

        expect(screen.getByRole('dialog', {name: 'New connection'})).toBeInTheDocument();
        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });

    it('marks the connection picked in the Command Bar', () => {
        renderPage('/automation/connections2?connectionId=2');

        expect(screen.getByText('Beta Gmail')).toHaveAttribute('data-arrived', 'true');
        expect(screen.getByText('Alpha Slack')).toHaveAttribute('data-arrived', 'false');
    });

    it('keeps the new connection dialog closed without the create connection command', () => {
        renderPage();

        expect(screen.queryByRole('dialog', {name: 'New connection'})).not.toBeInTheDocument();
    });

    it('pins the broken connection above the rest, which are sorted by name', () => {
        renderPage();

        expect(screen.getByRole('heading', {level: 1})).toHaveTextContent('All connections3');
        expect(getRowIds(screen.getByRole('region', {name: 'Needs attention'}))).toEqual(['3']);
        expect(getRowIds(screen.getByRole('region', {name: 'Everything else'}))).toEqual(['1', '2']);
    });

    it('narrows the list as the user searches, and clears the search from the empty result', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox'), 'Beta');

        expect(getRowIds()).toEqual(['2']);

        await userEvent.clear(screen.getByRole('searchbox'));
        await userEvent.type(screen.getByRole('searchbox'), 'zzz');

        const emptyResult = screen.getByText('No connections match “zzz”.').parentElement!;

        await userEvent.click(within(emptyResult).getByRole('button', {name: 'Clear search'}));

        expect(getRowIds()).toEqual(['3', '1', '2']);
    });

    it('shows only unused connections under the unused status filter', () => {
        renderPage('/automation/connections2?status=unused');

        expect(getRowIds()).toEqual(['2']);
    });

    it('sorts by creation date from the URL, keeping the broken connection pinned', () => {
        renderPage('/automation/connections2?sort=created&dir=desc');

        expect(getRowIds()).toEqual(['3', '2', '1']);
    });

    it('groups the remaining connections under their app when grouping by app', () => {
        renderPage('/automation/connections2?group=app');

        const rest = screen.getByRole('region', {name: 'Everything else'});

        expect(getRowIds(within(rest).getByRole('list', {name: 'Gmail'}))).toEqual(['2']);
        expect(getRowIds(within(rest).getByRole('list', {name: 'Slack'}))).toEqual(['1']);
    });

    it('focuses the search box when the user presses slash', () => {
        renderPage();

        fireEvent.keyDown(document.body, {key: '/'});

        expect(screen.getByRole('searchbox')).toHaveFocus();
    });

    it('hides the sidebar and invites the first connection when there are none', () => {
        hoisted.connections = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Connect your first app')).toBeInTheDocument();
    });
});
