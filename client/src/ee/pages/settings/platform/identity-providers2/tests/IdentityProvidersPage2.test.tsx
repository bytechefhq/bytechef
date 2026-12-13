import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useDeleteIdentityProviderDialogStore} from '@/ee/pages/settings/platform/identity-providers/stores/useDeleteIdentityProviderDialogStore';
import {useIdentityProviderDialogStore} from '@/ee/pages/settings/platform/identity-providers/stores/useIdentityProviderDialogStore';
import {render, resetAll, screen, windowResizeObserver, within} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, test, vi} from 'vitest';

import IdentityProvidersPage2 from '../IdentityProvidersPage2';

const hoisted = vi.hoisted(() => ({
    deleteMutate: vi.fn(),
    mockUseIdentityProvidersQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCreateIdentityProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
        useDeleteIdentityProviderMutation: () => ({isPending: false, mutate: hoisted.deleteMutate}),
        useIdentityProvidersQuery: hoisted.mockUseIdentityProvidersQuery,
        useUpdateIdentityProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
    };
});

const createIdentityProvider = (
    id: string,
    name: string,
    type: 'OIDC' | 'SAML',
    domain: string,
    lastModifiedDate: number
) => ({
    autoProvision: true,
    clientId: type === 'OIDC' ? 'client-id' : null,
    createdBy: null,
    createdDate: lastModifiedDate,
    defaultAuthority: 'ROLE_USER',
    domains: [domain],
    enabled: true,
    enforced: false,
    id,
    issuerUri: type === 'OIDC' ? `https://${domain}/oidc` : null,
    lastModifiedBy: null,
    lastModifiedDate,
    metadataUri: type === 'SAML' ? `https://${domain}/saml/metadata` : null,
    mfaMethod: null,
    mfaRequired: false,
    name,
    nameIdFormat: null,
    scopes: null,
    signingCertificate: null,
    type,
});

const renderIdentityProvidersPage = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <IdentityProvidersPage2 />
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowNames = () =>
    within(screen.getByRole('list', {name: 'Identity providers'}))
        .getAllByRole('listitem')
        .map((row) => within(row).getAllByRole('button')[0].textContent);

beforeEach(() => {
    windowResizeObserver();

    useDeleteIdentityProviderDialogStore.setState({idToDelete: null});
    useIdentityProviderDialogStore.setState({identityProvider: null, open: false});

    hoisted.mockUseIdentityProvidersQuery.mockReturnValue({
        data: {
            identityProviders: [
                createIdentityProvider('1', 'Okta', 'OIDC', 'okta.example.com', Date.parse('2026-01-02T10:00:00Z')),
                createIdentityProvider(
                    '2',
                    'Azure AD',
                    'SAML',
                    'azure.example.com',
                    Date.parse('2026-03-02T10:00:00Z')
                ),
            ],
        },
        error: null,
        isLoading: false,
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('IdentityProvidersPage2', () => {
    test('shows a loading skeleton while the identity providers load', () => {
        hoisted.mockUseIdentityProvidersQuery.mockReturnValue({data: undefined, error: null, isLoading: true});

        renderIdentityProvidersPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading identity providers')).toBeInTheDocument();
    });

    test('shows the empty state and opens the add dialog from it', async () => {
        hoisted.mockUseIdentityProvidersQuery.mockReturnValue({
            data: {identityProviders: []},
            error: null,
            isLoading: false,
        });

        const user = userEvent.setup();

        renderIdentityProvidersPage();

        expect(screen.getByText('No Identity Providers')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How identity providers work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/settings/identity-providers'
        );

        await user.click(screen.getByRole('button', {name: 'Add Identity Provider'}));

        expect(await screen.findByRole('dialog', {name: 'Add Identity Provider'})).toBeInTheDocument();
    });

    test('lists identity providers with a count, sorts them and searches them', async () => {
        const user = userEvent.setup();

        renderIdentityProvidersPage();

        expect(screen.getByLabelText('2 identity providers')).toBeInTheDocument();
        expect(getRowNames()).toEqual(['Azure AD', 'Okta']);
        expect(screen.getByText('https://okta.example.com/oidc')).toBeInTheDocument();
        expect(screen.getByText('https://azure.example.com/saml/metadata')).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: /^name: sort/i}));

        expect(getRowNames()).toEqual(['Okta', 'Azure AD']);

        await user.click(screen.getByRole('button', {name: /^modified: sort/i}));

        expect(getRowNames()).toEqual(['Azure AD', 'Okta']);

        await user.type(screen.getByRole('searchbox', {name: 'Search identity providers'}), 'okta.example');

        expect(getRowNames()).toEqual(['Okta']);

        await user.clear(screen.getByRole('searchbox', {name: 'Search identity providers'}));
        await user.type(screen.getByRole('searchbox', {name: 'Search identity providers'}), 'nothing');

        expect(screen.getByText('No identity providers match “nothing”.')).toBeInTheDocument();
    });

    test('opens the edit dialog from the row menu', async () => {
        const user = userEvent.setup();

        renderIdentityProvidersPage();

        await user.click(screen.getByRole('button', {name: 'More actions for Okta'}));
        await user.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(await screen.findByRole('dialog', {name: 'Edit Identity Provider'})).toBeInTheDocument();
    });

    test('deletes an identity provider from the row menu after confirmation', async () => {
        const user = userEvent.setup();

        renderIdentityProvidersPage();

        await user.click(screen.getByRole('button', {name: 'More actions for Azure AD'}));
        await user.click(screen.getByRole('menuitem', {name: 'Delete'}));
        await user.click(await screen.findByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: '2'});
    });
});
