import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {act, render, screen, userEvent, within} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import SigningKeys2 from '../SigningKeys2';

const hoisted = vi.hoisted(() => ({
    queryState: {
        data: [
            {
                createdBy: 'admin@example.com',
                createdDate: new Date('2026-10-19T10:00:00Z'),
                id: 1,
                keyId: 'kid-production-0123456789',
                lastUsedDate: new Date('2026-11-02T10:00:00Z'),
                name: 'Production',
            },
            {
                createdBy: 'admin@example.com',
                createdDate: new Date('2026-09-01T10:00:00Z'),
                id: 2,
                keyId: 'kid-staging-9876543210',
                name: 'Staging',
            },
        ] as unknown[],
        error: null,
        isLoading: false,
    },
}));

vi.mock('@/ee/shared/queries/embedded/signingKeys.queries', () => ({
    useGeSigningKeysQuery: () => hoisted.queryState,
}));

vi.mock('@/ee/pages/settings/embedded/signing-keys/components/SigningKeyDialog', () => ({
    default: ({signingKey, triggerNode}: {signingKey?: {name: string}; triggerNode?: ReactNode}) =>
        triggerNode ?? <div role="dialog">{signingKey ? `Edit ${signingKey.name}` : 'Create signing key'}</div>,
}));

vi.mock('@/ee/pages/settings/embedded/signing-keys/components/SigningKeyDeleteDialog', () => ({
    default: ({apiKeyId}: {apiKeyId: number}) => <div role="alertdialog">{`Delete ${apiKeyId}`}</div>,
}));

vi.mock('@/ee/pages/settings/embedded/trusted-logins/TrustedLogins', () => ({
    default: () => <section>Trusted logins</section>,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

const renderPage = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <SigningKeys2 />
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'Signing keys'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-key-id'));

describe('SigningKeys2', () => {
    beforeEach(() => {
        hoisted.queryState.isLoading = false;
    });

    afterEach(() => {
        act(() => {
            authenticationStore.setState({account: undefined, authenticated: false});
        });
    });

    it('shows the trusted logins only to a tenant admin', () => {
        renderPage();

        expect(screen.queryByText('Trusted logins')).not.toBeInTheDocument();

        act(() => {
            authenticationStore.setState({
                account: {authorities: ['ROLE_ADMIN'], login: 'admin'} as never,
                authenticated: true,
            });
        });

        expect(screen.getByText('Trusted logins')).toBeInTheDocument();
    });

    it('lists the signing keys with their key ID and shows Never for an unused key', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /Signing Keys/})).toHaveTextContent('2');
        expect(getRowIds()).toEqual(['1', '2']);
        expect(screen.getByText('kid-production-0123456789')).toBeInTheDocument();
        expect(within(screen.getAllByRole('listitem')[1]).getByText('Never')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Signing Key'})).toBeInTheDocument();
    });

    it('sorts by creation date from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Created: sort/}));

        expect(getRowIds()).toEqual(['1', '2']);

        await userEvent.click(screen.getByRole('button', {name: /^Created: sort/}));

        expect(getRowIds()).toEqual(['2', '1']);
    });

    it('filters the signing keys by the search text', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search signing keys'}), 'staging');

        expect(getRowIds()).toEqual(['2']);
    });

    it('opens the edit and delete dialogs from the row menu', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Staging'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(screen.getByRole('dialog')).toHaveTextContent('Edit Staging');

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Production'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(screen.getByRole('alertdialog')).toHaveTextContent('Delete 1');
    });

    it('shows header and list placeholders while loading', () => {
        hoisted.queryState.isLoading = true;

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading signing keys')).toHaveAttribute('aria-busy', 'true');
    });
});
