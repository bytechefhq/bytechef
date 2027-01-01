import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AccountProfileLinkedAccounts from '../AccountProfileLinkedAccounts';

const hoisted = vi.hoisted(() => ({
    toastErrorMock: vi.fn(),
    toastMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: Object.assign(hoisted.toastMock, {error: hoisted.toastErrorMock}),
}));

const LocationSearch = () => <div data-testid="search">{useLocation().search}</div>;

const renderLinkedAccounts = (search = '') =>
    render(
        <MemoryRouter initialEntries={[`/automation/account${search}`]}>
            <AccountProfileLinkedAccounts />

            <LocationSearch />
        </MemoryRouter>
    );

const linkedAccount = {authProvider: 'GOOGLE', hasPassword: true, managed: false, providerId: 'google-123'};

let resolveUnlink: (response: {ok: boolean}) => void;
let rejectUnlink: (error: Error) => void;

const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (init?.method === 'DELETE') {
        return new Promise((resolve, reject) => {
            resolveUnlink = resolve;
            rejectUnlink = reject;
        });
    }

    return Promise.resolve({json: () => Promise.resolve(linkedAccount), ok: true});
});

const confirmUnlink = async () => {
    await userEvent.click(await screen.findByRole('button', {name: 'Unlink'}));

    await userEvent.click(screen.getByRole('button', {name: 'Unlink'}));
};

const unlinkRequests = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE');

beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=csrf-token; path=/';

    windowResizeObserver();

    vi.stubGlobal('fetch', fetchMock);
});

afterEach(() => {
    resetAll();
    vi.unstubAllGlobals();
});

describe('AccountProfileLinkedAccounts unlink dialog', () => {
    it('closes without unlinking when cancelled', async () => {
        renderLinkedAccounts();

        await userEvent.click(await screen.findByRole('button', {name: 'Unlink'}));

        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        expect(unlinkRequests()).toHaveLength(0);
    });

    it('keeps the dialog open and disabled while the unlink request is in flight', async () => {
        renderLinkedAccounts();

        await confirmUnlink();

        expect(screen.getByRole('alertdialog')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Unlink'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Cancel'})).toBeDisabled();
        expect(unlinkRequests()).toEqual([
            ['/api/account/linked-accounts/GOOGLE', {headers: {'X-XSRF-TOKEN': 'csrf-token'}, method: 'DELETE'}],
        ]);

        resolveUnlink({ok: true});

        await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());

        expect(hoisted.toastMock).toHaveBeenCalledWith('Provider has been unlinked.');
    });

    it('reports a failed unlink request and closes the dialog', async () => {
        renderLinkedAccounts();

        await confirmUnlink();

        rejectUnlink(new Error('Network error'));

        await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());

        expect(hoisted.toastErrorMock).toHaveBeenCalledWith('Failed to unlink provider.');
        expect(hoisted.toastMock).not.toHaveBeenCalled();
    });

    it('reports a rejected unlink response', async () => {
        renderLinkedAccounts();

        await confirmUnlink();

        resolveUnlink({ok: false});

        await waitFor(() => expect(hoisted.toastErrorMock).toHaveBeenCalledWith('Failed to unlink provider.'));
    });
});

it.each([
    ['SSO-1', false],
    ['GOOGLE', true],
    ['LOCAL', true],
])('offers no change for an account of a company identity provider: %s', async (authProvider, managed) => {
    vi.stubGlobal(
        'fetch',
        vi.fn(() =>
            Promise.resolve({
                json: () => Promise.resolve({authProvider, hasPassword: true, managed, providerId: 'subject'}),
                ok: true,
            })
        )
    );

    renderLinkedAccounts();

    expect(await screen.findByText(authProvider === 'LOCAL' ? 'No provider linked' : 'subject')).toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
});

describe('AccountProfileLinkedAccounts link', () => {
    const assignMock = vi.fn();

    const localAccountFetchMock = (postResponse: () => Promise<{ok: boolean}>) =>
        vi.fn((url: string, init?: RequestInit) =>
            init?.method === 'POST'
                ? postResponse()
                : Promise.resolve({
                      json: () =>
                          Promise.resolve({authProvider: 'LOCAL', hasPassword: true, managed: false, providerId: null}),
                      ok: true,
                  })
        );

    beforeEach(() => {
        vi.stubGlobal('location', {...window.location, assign: assignMock});
    });

    afterEach(() => {
        window.sessionStorage.clear();
    });

    it.each([
        ['Link Google', 'google'],
        ['Link GitHub', 'github'],
    ])('asks for permission before it opens the provider: %s', async (name, provider) => {
        const postMock = localAccountFetchMock(() => Promise.resolve({ok: true}));

        vi.stubGlobal('fetch', postMock);

        renderLinkedAccounts();

        await userEvent.click(await screen.findByRole('button', {name}));

        await waitFor(() => expect(assignMock).toHaveBeenCalledWith(`/oauth2/authorization/${provider}?link=true`));

        expect(postMock).toHaveBeenCalledWith(`/api/account/linked-accounts/${provider.toUpperCase()}`, {
            headers: {'X-XSRF-TOKEN': 'csrf-token'},
            method: 'POST',
        });
        expect(window.sessionStorage.getItem('bytechef.loginRedirect')).toBe('/automation/account');
    });

    it.each([
        ['a refused request', () => Promise.resolve({ok: false})],
        ['a network error', () => Promise.reject(new Error('Network error'))],
    ])('stays on the page after %s', async (_, postResponse) => {
        vi.stubGlobal('fetch', localAccountFetchMock(postResponse));

        renderLinkedAccounts();

        await userEvent.click(await screen.findByRole('button', {name: 'Link Google'}));

        await waitFor(() => expect(hoisted.toastErrorMock).toHaveBeenCalledWith('Failed to link provider.'));

        expect(assignMock).not.toHaveBeenCalled();
        expect(screen.getByRole('button', {name: 'Link Google'})).toBeEnabled();
    });

    it('reports a finished link once and cleans the address', async () => {
        renderLinkedAccounts('?link=linked');

        await waitFor(() => expect(screen.getByTestId('search')).toBeEmptyDOMElement());

        expect(hoisted.toastMock).toHaveBeenCalledExactlyOnceWith('Provider has been linked.', {id: 'account-link'});
        expect(hoisted.toastErrorMock).not.toHaveBeenCalled();
    });

    it.each([
        ['account_already_linked', 'Your account is already linked to a provider. Unlink it first.'],
        ['cancelled', 'You cancelled linking your account.'],
        ['identity_already_linked', 'That Google or GitHub account is already linked to another ByteChef account.'],
        ['link_expired', 'The request to link your account expired. Please try again.'],
        ['link_not_allowed', 'Your organization manages how you sign in, so you cannot link another provider.'],
        ['registration_busy', 'ByteChef is busy right now. Please try again in a few minutes.'],
        ['anything else', 'Failed to link your account. Please try again.'],
    ])('explains a refused link: %s', async (reason, message) => {
        renderLinkedAccounts(`?link=${encodeURIComponent(reason)}`);

        await waitFor(() => expect(hoisted.toastErrorMock).toHaveBeenCalledWith(message, {id: 'account-link'}));

        expect(hoisted.toastMock).not.toHaveBeenCalled();
    });
});
