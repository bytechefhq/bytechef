import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import IdentityProviderProvisioningSection from '../IdentityProviderProvisioningSection';

const SCIM_KEY = 'scim_public_test-key';

const hoisted = vi.hoisted(() => ({
    fetch: vi.fn(),
}));

let queryClient: QueryClient;

const renderSection = ({domains = ['acme.com'], scimKeyConfigured = false} = {}) =>
    render(
        <QueryClientProvider client={queryClient}>
            <IdentityProviderProvisioningSection
                domains={domains}
                identityProviderId="7"
                scimKeyConfigured={scimKeyConfigured}
            />
        </QueryClientProvider>
    );

const getRequests = () =>
    hoisted.fetch.mock.calls.map(([, init]) => {
        const {query, variables} = JSON.parse(init.body);

        return {operation: query.match(/mutation (\w+)/)[1], variables};
    });

beforeEach(() => {
    windowResizeObserver();

    queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    hoisted.fetch.mockImplementation(async (_url: string, init: RequestInit) => {
        const data = String(init.body).includes('revokeIdentityProviderScimKey')
            ? {revokeIdentityProviderScimKey: true}
            : {generateIdentityProviderScimKey: SCIM_KEY};

        return new Response(JSON.stringify({data}), {status: 200});
    });

    vi.stubGlobal('fetch', hoisted.fetch);
});

afterEach(() => {
    resetAll();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('IdentityProviderProvisioningSection', () => {
    it('should show the SCIM address', () => {
        renderSection();

        expect(screen.getByLabelText('SCIM address')).toHaveValue(`${window.location.origin}/api/scim/v2`);
        expect(screen.getByRole('button', {name: 'Copy SCIM address'})).toBeInTheDocument();
    });

    it('should not offer to revoke a key when there is none', () => {
        renderSection();

        expect(screen.getByRole('button', {name: 'Generate key'})).toBeEnabled();
        expect(screen.queryByRole('button', {name: 'Revoke key'})).not.toBeInTheDocument();
    });

    it('should ask for a domain before a key can be generated', () => {
        renderSection({domains: []});

        expect(
            screen.getByText("Add an email domain first. SCIM manages only users in the provider's domains.")
        ).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Generate key'})).toBeDisabled();
    });

    it('should allow revoking the key of a provider without domains', () => {
        renderSection({domains: [], scimKeyConfigured: true});

        expect(screen.getByRole('button', {name: 'Generate new key'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Revoke key'})).toBeEnabled();
    });

    it('should show a generated key once and keep it out of the cache', async () => {
        const {unmount} = renderSection();

        await userEvent.click(screen.getByRole('button', {name: 'Generate key'}));

        expect(await screen.findByLabelText('SCIM key')).toHaveValue(SCIM_KEY);
        expect(screen.getByText("Copy this key now. You can't see it again.")).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Revoke key'})).toBeInTheDocument();
        expect(getRequests()).toEqual([{operation: 'generateIdentityProviderScimKey', variables: {id: '7'}}]);

        await waitFor(() => {
            expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
        });

        unmount();

        renderSection({scimKeyConfigured: true});

        expect(screen.queryByLabelText('SCIM key')).not.toBeInTheDocument();
        expect(document.body.innerHTML).not.toContain(SCIM_KEY);
    });

    it('should ask before it replaces a key', async () => {
        renderSection({scimKeyConfigured: true});

        await userEvent.click(screen.getByRole('button', {name: 'Generate new key'}));

        expect(screen.getByText(/Provisioning with the current key stops/)).toBeInTheDocument();
        expect(hoisted.fetch).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(hoisted.fetch).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Generate new key'}));
        await userEvent.click(screen.getByRole('button', {name: 'Generate new key'}));

        expect(await screen.findByLabelText('SCIM key')).toHaveValue(SCIM_KEY);

        await waitFor(() => {
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        });

        expect(getRequests()).toEqual([{operation: 'generateIdentityProviderScimKey', variables: {id: '7'}}]);
    });

    it('should ask before it revokes a key', async () => {
        renderSection({scimKeyConfigured: true});

        await userEvent.click(screen.getByRole('button', {name: 'Revoke key'}));

        expect(screen.getByText(/Provisioning with the current key stops/)).toBeInTheDocument();
        expect(hoisted.fetch).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Revoke key'}));

        expect(await screen.findByRole('button', {name: 'Generate key'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Revoke key'})).not.toBeInTheDocument();
        expect(getRequests()).toEqual([{operation: 'revokeIdentityProviderScimKey', variables: {id: '7'}}]);
    });

    it('should say that the key works while the provider is disabled', () => {
        renderSection({scimKeyConfigured: true});

        expect(
            screen.getByText('A key is set. It keeps working when the provider is disabled, until you revoke it.')
        ).toBeInTheDocument();
    });
});
