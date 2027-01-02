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

    it.each([
        ['User', 101, 'This address can no longer be used. Cancel the change and choose another one.'],
        ['AdminUserDTO', 116, 'This email change is no longer waiting for confirmation.'],
        ['AdminUserDTO', 117, 'Failed to send the confirmation email.'],
    ])('should tell why %s error %i stopped the resend', async (entityClass, errorKey, message) => {
        fetchMock.mockResolvedValue({json: () => Promise.resolve({entityClass, errorKey}), ok: false});

        render(<AccountProfilePendingEmail pendingEmail="new@acme.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Send again'}));

        await waitFor(() => expect(hoisted.toastErrorMock).toHaveBeenCalledWith(message));
    });

    it('should report a network failure and stay usable', async () => {
        fetchMock.mockRejectedValue(new Error('offline'));

        render(<AccountProfilePendingEmail pendingEmail="new@acme.com" />);

        await userEvent.click(screen.getByRole('button', {name: 'Send again'}));

        await waitFor(() =>
            expect(hoisted.toastErrorMock).toHaveBeenCalledWith('Failed to send the confirmation email.')
        );

        await waitFor(() => expect(screen.getByRole('button', {name: 'Send again'})).toBeEnabled());
    });
});
