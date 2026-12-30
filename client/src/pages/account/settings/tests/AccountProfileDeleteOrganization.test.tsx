import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AccountProfileDeleteOrganization from '../AccountProfileDeleteOrganization';

const hoisted = vi.hoisted(() => ({
    analyticsResetMock: vi.fn(),
    clearAuthenticationMock: vi.fn(),
    logoutMock: vi.fn(() => Promise.resolve()),
    toastMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: Object.assign(hoisted.toastMock, {error: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({reset: hoisted.analyticsResetMock}),
}));

const PURGE_AFTER = '2026-11-18T10:00:00Z';

let authProvider = 'LOCAL';
let deleteResponse: {json?: () => Promise<unknown>; ok: boolean} = {
    json: () => Promise.resolve({purgeAfter: PURGE_AFTER}),
    ok: true,
};

const fetchMock = vi.fn<(url: string, init?: RequestInit) => Promise<unknown>>((url) => {
    if (url === '/api/account/organization/delete') {
        return Promise.resolve(deleteResponse);
    }

    return Promise.resolve({json: () => Promise.resolve({authProvider, hasPassword: true}), ok: true});
});

const deleteRequests = () => fetchMock.mock.calls.filter(([url]) => url === '/api/account/organization/delete');

const openDialog = async () => {
    await userEvent.click(screen.getByRole('button', {name: 'Delete organization'}));

    return screen.getByRole('dialog');
};

const getConfirmButton = () => screen.getAllByRole('button', {name: 'Delete organization'}).at(-1)!;

beforeEach(() => {
    windowResizeObserver();

    authProvider = 'LOCAL';
    deleteResponse = {json: () => Promise.resolve({purgeAfter: PURGE_AFTER}), ok: true};

    vi.stubGlobal('fetch', fetchMock);

    applicationInfoStore.setState({tenant: {deletion: {enabled: true, gracePeriodSeconds: 30 * 24 * 60 * 60}}});

    authenticationStore.setState({
        account: {authorities: ['ROLE_ADMIN'], email: 'admin@localhost.com', login: 'admin@localhost.com'},
        authenticated: true,
        clearAuthentication: hoisted.clearAuthenticationMock,
        logout: hoisted.logoutMock,
    });
});

afterEach(() => {
    resetAll();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
    applicationInfoStore.setState({tenant: {deletion: {enabled: false, gracePeriodSeconds: 0}}});
});

describe('AccountProfileDeleteOrganization', () => {
    it('is hidden for a user who is not a tenant admin', () => {
        authenticationStore.setState({
            account: {authorities: ['ROLE_USER'], email: 'user@localhost.com', login: 'user@localhost.com'},
        });

        render(<AccountProfileDeleteOrganization />);

        expect(screen.queryByText('Delete organization')).not.toBeInTheDocument();
    });

    it('is hidden when the server does not offer the deletion', () => {
        applicationInfoStore.setState({tenant: {deletion: {enabled: false, gracePeriodSeconds: 0}}});

        render(<AccountProfileDeleteOrganization />);

        expect(screen.queryByText('Delete organization')).not.toBeInTheDocument();
    });

    it('shows the date on which the data is deleted', async () => {
        render(<AccountProfileDeleteOrganization />);

        const purgeDate = new Date();

        purgeDate.setTime(purgeDate.getTime() + 30 * 24 * 60 * 60 * 1000);

        const dialog = await openDialog();

        expect(dialog).toHaveTextContent(
            `On ${purgeDate.toLocaleDateString(undefined, {dateStyle: 'long'})} all data of the organization is deleted`
        );
    });

    it('keeps the delete button disabled until the email and password are entered', async () => {
        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        expect(getConfirmButton()).toBeDisabled();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');

        expect(getConfirmButton()).toBeDisabled();

        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        expect(getConfirmButton()).toBeEnabled();
    });

    it('does not ask for a password when the admin signs in through an identity provider', async () => {
        authProvider = 'github';

        render(<AccountProfileDeleteOrganization />);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/account/linked-accounts'));

        await openDialog();

        await waitFor(() => expect(screen.queryByLabelText('Password')).not.toBeInTheDocument());

        await userEvent.type(screen.getByLabelText(/to confirm/), 'ADMIN@localhost.com');

        expect(getConfirmButton()).toBeEnabled();
    });

    it('requests deletion and logs out', async () => {
        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');
        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        await userEvent.click(getConfirmButton());

        await waitFor(() => expect(hoisted.clearAuthenticationMock).toHaveBeenCalled());

        expect(deleteRequests()).toHaveLength(1);
        expect(JSON.parse(String(deleteRequests()[0][1]?.body))).toEqual({
            confirmation: 'admin@localhost.com',
            password: 'secret',
        });
        expect(hoisted.logoutMock).toHaveBeenCalled();
        expect(hoisted.analyticsResetMock).toHaveBeenCalled();
        expect(hoisted.toastMock).toHaveBeenCalledWith(
            `Your organization is closed. Its data will be deleted on ${new Date(PURGE_AFTER).toLocaleDateString(undefined, {dateStyle: 'long'})}.`
        );
    });

    it('signs the user out also when the logout request fails', async () => {
        hoisted.logoutMock.mockImplementationOnce(() => Promise.reject(new Error('network down')));

        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');
        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        await userEvent.click(getConfirmButton());

        await waitFor(() => expect(hoisted.clearAuthenticationMock).toHaveBeenCalled());
    });

    it('stays logged in when the server rejects the deletion', async () => {
        deleteResponse = {ok: false};

        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');
        await userEvent.type(screen.getByLabelText('Password'), 'wrong');

        await userEvent.click(getConfirmButton());

        await waitFor(() => expect(getConfirmButton()).toBeEnabled());

        expect(deleteRequests()).toHaveLength(1);
        expect(hoisted.logoutMock).not.toHaveBeenCalled();
        expect(hoisted.clearAuthenticationMock).not.toHaveBeenCalled();
    });

    it('clears the confirmation and password when the dialog is cancelled', async () => {
        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');
        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

        await openDialog();

        expect(screen.getByLabelText(/to confirm/)).toHaveValue('');
        expect(screen.getByLabelText('Password')).toHaveValue('');
    });

    it('still asks for the password when the linked accounts cannot be loaded', async () => {
        fetchMock.mockImplementationOnce(() => Promise.reject(new Error('network down')));

        render(<AccountProfileDeleteOrganization />);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/account/linked-accounts'));

        await openDialog();

        expect(screen.getByLabelText('Password')).toBeInTheDocument();
    });

    it('still asks for the password when the linked accounts request fails', async () => {
        fetchMock.mockImplementationOnce(() => Promise.resolve({ok: false}));

        render(<AccountProfileDeleteOrganization />);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/account/linked-accounts'));

        await openDialog();

        expect(screen.getByLabelText('Password')).toBeInTheDocument();
    });

    it('still asks for the password when the linked account has no auth provider', async () => {
        fetchMock.mockImplementationOnce(() => Promise.resolve({json: () => Promise.resolve({}), ok: true}));

        render(<AccountProfileDeleteOrganization />);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/account/linked-accounts'));

        await openDialog();

        expect(screen.getByLabelText('Password')).toBeInTheDocument();
    });

    it('sends no password when an identity provider admin deletes the organization', async () => {
        authProvider = 'github';

        render(<AccountProfileDeleteOrganization />);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/account/linked-accounts'));

        await openDialog();

        await waitFor(() => expect(screen.queryByLabelText('Password')).not.toBeInTheDocument());

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin@localhost.com');

        await userEvent.click(getConfirmButton());

        await waitFor(() => expect(hoisted.clearAuthenticationMock).toHaveBeenCalled());

        expect(JSON.parse(String(deleteRequests()[0][1]?.body))).toEqual({
            confirmation: 'admin@localhost.com',
            password: null,
        });
    });

    it('asks for the login when the account has no email', async () => {
        authenticationStore.setState({
            account: {authorities: ['ROLE_ADMIN'], login: 'admin'},
        });

        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin');
        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        expect(getConfirmButton()).toBeEnabled();
    });

    it('keeps the delete button disabled when the account has neither email nor login', async () => {
        authenticationStore.setState({
            account: {authorities: ['ROLE_ADMIN']},
        });

        render(<AccountProfileDeleteOrganization />);

        await openDialog();

        await userEvent.type(screen.getByLabelText(/to confirm/), 'admin');
        await userEvent.type(screen.getByLabelText('Password'), 'secret');

        expect(getConfirmButton()).toBeDisabled();
    });
});
