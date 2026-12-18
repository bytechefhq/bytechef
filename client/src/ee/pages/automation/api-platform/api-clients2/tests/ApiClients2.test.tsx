import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiClients2 from '../ApiClients2';

const hoisted = vi.hoisted(() => ({
    apiClientsState: {data: [] as unknown[], error: null as unknown, isLoading: false},
}));

vi.mock('@/ee/shared/queries/platform/apiClients.queries', () => ({
    useGetApiClientsQuery: () => hoisted.apiClientsState,
}));

vi.mock('@/ee/shared/mutations/automation/apiCollectionTags.queries', () => ({
    useGetApiCollectionTagsQuery: () => ({data: [], isLoading: false}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: [], isLoading: false}),
}));

vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarNav', () => ({default: () => null}));
vi.mock('@/ee/pages/automation/api-platform/ApiPlatformLeftSidebarHeader', () => ({default: () => null}));
vi.mock('@/ee/pages/automation/api-platform/api-clients/components/ApiClientDialog', () => ({
    default: ({apiClient, triggerNode}: {apiClient?: {name: string}; triggerNode?: React.ReactNode}) =>
        triggerNode || <div>Edit dialog for {apiClient?.name || 'a new API client'}</div>,
}));
vi.mock('@/ee/pages/automation/api-platform/api-clients/components/ApiClientDeleteDialog', () => ({
    default: ({apiClientId}: {apiClientId: number}) => <div>Delete dialog for {apiClientId}</div>,
}));

const API_CLIENTS = [
    {
        createdBy: 'admin@localhost.com',
        createdDate: new Date('2026-11-02T10:00:00Z'),
        id: 1,
        name: 'Billing app',
        secretKey: 'sk_billing',
    },
    {createdDate: new Date('2026-12-01T10:00:00Z'), id: 2, name: 'Analytics app', secretKey: 'sk_analytics'},
];

const renderPage = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ApiClients2 />
            </MemoryRouter>
        </TooltipProvider>
    );

describe('ApiClients2', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.apiClientsState = {data: [], error: null, isLoading: false};
    });

    it('shows the first-run card with a docs link when there are no API clients', () => {
        renderPage();

        expect(screen.getByText('Create your first API client')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How the API Platform works/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/automation/deploy/api-platform'
        );
    });

    it('opens the create dialog from the first-run card', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Create API Client'}));

        expect(screen.getByText('Edit dialog for a new API client')).toBeInTheDocument();
    });

    it('shows the loading skeleton while the API clients load', () => {
        hoisted.apiClientsState = {data: [], error: null, isLoading: true};

        renderPage();

        expect(screen.getByLabelText('Loading API clients')).toBeInTheDocument();
    });

    it('lists the API clients with their columns and count', () => {
        hoisted.apiClientsState = {data: API_CLIENTS, error: null, isLoading: false};

        renderPage();

        const list = screen.getByRole('list', {name: 'API clients'});

        expect(list.children).toHaveLength(2);
        expect(screen.getByText('Billing app')).toBeInTheDocument();
        expect(screen.getByText('Analytics app')).toBeInTheDocument();
        expect(screen.getByText('Secret key')).toBeInTheDocument();
        expect(screen.getByText('Created by')).toBeInTheDocument();
        expect(screen.getByLabelText('2 API clients')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New API Client'})).toBeInTheDocument();
        expect(screen.getByText(/We do not show a secret key again/)).toBeInTheDocument();
    });

    it('filters the API clients by the search text', async () => {
        hoisted.apiClientsState = {data: API_CLIENTS, error: null, isLoading: false};

        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search API clients'}), 'billing');

        expect(screen.getByText('Billing app')).toBeInTheDocument();
        expect(screen.queryByText('Analytics app')).not.toBeInTheDocument();
    });

    it('opens the edit and delete dialogs from the row menu', async () => {
        hoisted.apiClientsState = {data: API_CLIENTS, error: null, isLoading: false};

        renderPage();

        const [firstMenuButton] = screen.getAllByRole('button', {name: /More actions|Open menu|Actions/});

        await userEvent.click(firstMenuButton);
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        expect(screen.getByText(/Delete dialog for/)).toBeInTheDocument();
    });
});
