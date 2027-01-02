import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AccountProfilePendingEmail from '../AccountProfilePendingEmail';

const hoisted = vi.hoisted(() => ({
    toastErrorMock: vi.fn(),
    toastMock: vi.fn(),
}));

vi.mock('sonner', () => ({
    toast: Object.assign(hoisted.toastMock, {error: hoisted.toastErrorMock}),
}));

const fetchMock = vi.fn();
const getAccountMock = vi.fn().mockResolvedValue(undefined);
const initialState = authenticationStore.getState();

beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=csrf-token; path=/';

    windowResizeObserver();

    vi.stubGlobal('fetch', fetchMock);

    authenticationStore.setState({getAccount: getAccountMock});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
    vi.unstubAllGlobals();

    authenticationStore.setState(initialState);
});

describe('AccountProfilePendingEmail', () => {
    it.each([
        ['Send again', '/api/account/email-change/resend', 'POST', 'Confirmation email has been sent.'],
        ['Cancel change', '/api/account/email-change', 'DELETE', 'Email change has been canceled.'],
    ])('should handle %s', async (label, path, method, message) => {
        fetchMock.mockResolvedValue({ok: true});

        render(<AccountProfilePendingEmail pendingEmail="new@acme.com" />);

        await userEvent.click(screen.getByRole('button', {name: label}));

        await waitFor(() => expect(hoisted.toastMock).toHaveBeenCalledWith(message));

        expect(fetchMock).toHaveBeenCalledWith(path, {headers: {'X-XSRF-TOKEN': 'csrf-token'}, method});
        expect(getAccountMock).toHaveBeenCalledOnce();
    });

    it('should report a failure and stay usable', async () => {
        fetchMock.mockResolvedValue({ok: false});

        render(<AccountProfilePendingEmail pendingEmail="new@acme.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Send again'}));

        await waitFor(() =>
            expect(hoisted.toastErrorMock).toHaveBeenCalledWith('Failed to send the confirmation email.')
        );

        await waitFor(() => expect(screen.getByRole('button', {name: 'Send again'})).toBeEnabled());
    });
});
