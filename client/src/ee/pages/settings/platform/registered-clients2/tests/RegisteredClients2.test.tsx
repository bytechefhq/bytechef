import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import RegisteredClients2 from '../RegisteredClients2';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    invalidateQueries: vi.fn(),
    queryState: {isLoading: false},
    registeredClients: [
        {
            authorizationGrantTypes: ['authorization_code'],
            clientId: 'acme-client',
            clientIdIssuedAt: Date.parse('2026-10-19T10:00:00Z'),
            clientName: 'Acme Client',
            deletable: true,
            grantCount: 2,
            grantedScopes: ['mcp:automation'],
            id: 'client-1',
            redirectUris: ['https://client.example.com/callback'],
            scopes: ['mcp:automation'],
        },
        {
            authorizationGrantTypes: ['authorization_code'],
            clientId: 'claude-client',
            clientIdIssuedAt: Date.parse('2026-11-01T10:00:00Z'),
            clientName: 'Claude',
            deletable: false,
            grantCount: 1,
            grantedScopes: ['mcp:management'],
            id: 'client-2',
            redirectUris: ['https://claude.example.com/callback'],
            scopes: ['mcp:management'],
        },
    ],
    revokeAllMutate: vi.fn(),
}));

interface MutationOptionsI {
    onSuccess?: () => void;
}

vi.mock('@/shared/middleware/graphql', () => ({
    useDeleteRegisteredClientMutation: (options?: MutationOptionsI) => ({
        mutate: (variables: unknown) => {
            hoisted.deleteMutate(variables);

            options?.onSuccess?.();
        },
    }),
    useRegisteredClientsQuery: () => ({
        data: {registeredClients: hoisted.registeredClients},
        error: null,
        isLoading: hoisted.queryState.isLoading,
    }),
    useRevokeRegisteredClientGrantsMutation: (options?: MutationOptionsI) => ({
        isPending: false,
        mutate: (variables: unknown) => {
            hoisted.revokeAllMutate(variables);

            options?.onSuccess?.();
        },
    }),
}));

vi.mock('@/ee/pages/settings/platform/registered-clients/components/RegisteredClientGrantsTable', () => ({
    default: ({registeredClientId}: {registeredClientId: string}) => <div>Grants for {registeredClientId}</div>,
}));

vi.mock('@tanstack/react-query', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueries}),
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

const CurrentSearch = () => {
    const location = useLocation();

    return <div data-testid="search">{location.search}</div>;
};

const renderPage = (initialEntry = '/settings/registered-clients2') =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[initialEntry]}>
                <RegisteredClients2 />

                <CurrentSearch />
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'OAuth2 clients'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-registered-client-id'));

describe('RegisteredClients2', () => {
    beforeEach(() => {
        hoisted.deleteMutate.mockClear();
        hoisted.invalidateQueries.mockClear();
        hoisted.revokeAllMutate.mockClear();
        hoisted.queryState.isLoading = false;
        hoisted.registeredClients[0].scopes = ['mcp:automation'];
    });

    it('says that no client matches when the scope filter hides every client', () => {
        renderPage('/settings/registered-clients2?scope=mcp:unused');

        expect(screen.getByText('No Matching OAuth2 Clients')).toBeInTheDocument();
        expect(screen.queryByText('No OAuth2 Clients')).not.toBeInTheDocument();
    });

    it('filters clients by the scope search parameter', async () => {
        hoisted.registeredClients[0].scopes = ['mcp:automation', 'mcp:management'];

        renderPage('/settings/registered-clients2?scope=mcp:management');

        expect(getRowIds()).toEqual(['client-2']);
        expect(screen.getByText('Signed in to the management MCP server')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Clear filter'}));

        expect(getRowIds()).toEqual(['client-1', 'client-2']);
        expect(screen.queryByText('Signed in to the management MCP server')).not.toBeInTheDocument();
        expect(screen.getByTestId('search')).toHaveTextContent('');
    });

    it('lists the registered clients with their client ID, scopes and user count', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /OAuth2 Clients/})).toHaveTextContent('2');
        expect(getRowIds()).toEqual(['client-1', 'client-2']);
        expect(screen.getByText('acme-client')).toBeInTheDocument();
        expect(screen.getByText('mcp:automation')).toBeInTheDocument();
        expect(screen.getByText('2 users')).toBeInTheDocument();
        expect(screen.getByText('1 user')).toBeInTheDocument();
    });

    it('renders the column header from the table columns', () => {
        renderPage();

        expect(screen.getByText('Client ID')).toBeInTheDocument();
        expect(screen.getByText('Scopes')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Name: sort/})).toHaveAttribute('aria-pressed', 'true');
        expect(screen.getByRole('button', {name: /^Issued: sort/})).toHaveAttribute('aria-pressed', 'false');
        expect(screen.getByRole('button', {name: /^Users: sort/})).toHaveAttribute('aria-pressed', 'false');
    });

    it('renders every column cell of a row from the table columns', () => {
        renderPage();

        const row = within(screen.getByRole('list', {name: 'OAuth2 clients'})).getAllByRole('listitem')[0];

        expect(within(row).getByRole('button', {name: 'Show grants for Acme Client'})).toBeInTheDocument();
        expect(within(row).getByText('Acme Client')).toBeInTheDocument();
        expect(within(row).getByTitle('acme-client')).toHaveTextContent('acme-client');
        expect(within(row).getByTitle('mcp:automation')).toHaveTextContent('mcp:automation');
        expect(within(row).getByText('Oct 19, 2026')).toBeInTheDocument();
        expect(within(row).getByText('2 users')).toBeInTheDocument();
        expect(within(row).getByRole('button', {name: 'More actions for Acme Client'})).toBeInTheDocument();
    });

    it('sorts by issued date from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Issued: sort/}));

        expect(getRowIds()).toEqual(['client-2', 'client-1']);
        expect(screen.getByRole('button', {name: /^Issued: sort/})).toHaveAttribute('aria-pressed', 'true');
    });

    it('sorts by user count from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Users: sort/}));

        expect(getRowIds()).toEqual(['client-1', 'client-2']);

        await userEvent.click(screen.getByRole('button', {name: /^Users: sort/}));

        expect(getRowIds()).toEqual(['client-2', 'client-1']);
    });

    it('filters the clients by the search text', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search OAuth2 clients'}), 'management');

        expect(getRowIds()).toEqual(['client-2']);
    });

    it('expands the grants from the chevron and from a click on the row', async () => {
        renderPage();

        expect(screen.queryByText('Grants for client-1')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show grants for Acme Client'}));

        expect(screen.getByText('Grants for client-1')).toBeInTheDocument();

        await userEvent.click(screen.getByText('claude-client'));

        expect(screen.getByText('Grants for client-2')).toBeInTheDocument();
    });

    it('deletes a deletable client after confirmation', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Acme Client'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(screen.getByText('Are you absolutely sure?')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: 'client-1'});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['registeredClients']});
    });

    it('revokes every grant of a client that cannot be deleted', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Claude'}));

        expect(screen.queryByRole('menuitem', {name: 'Delete'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('menuitem', {name: 'Revoke all grants'}));
        await userEvent.click(screen.getByRole('button', {name: 'Revoke'}));

        expect(hoisted.revokeAllMutate).toHaveBeenCalledWith({registeredClientId: 'client-2'});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['registeredClientGrants']});
    });

    it('does not revoke the grants when the confirmation is cancelled', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Claude'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Revoke all grants'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(hoisted.revokeAllMutate).not.toHaveBeenCalled();
    });

    it('shows header and list placeholders while loading', () => {
        hoisted.queryState.isLoading = true;

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading OAuth2 clients')).toHaveAttribute('aria-busy', 'true');
        expect(screen.getByText('Client ID')).toBeInTheDocument();
        expect(screen.getByText('Users')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /^Users: sort/})).not.toBeInTheDocument();
    });
});
