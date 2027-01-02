import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {StrictMode} from 'react';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ConfirmEmail from '../ConfirmEmail';

const fetchMock = vi.fn();
const getAccountMock = vi.fn().mockResolvedValue(undefined);
const initialState = authenticationStore.getState();

const LoginSearch = () => <div data-testid="login">{useLocation().search}</div>;

const renderConfirmEmail = () =>
    render(
        <StrictMode>
            <MemoryRouter initialEntries={['/confirm-email?key=email-key']}>
                <Routes>
                    <Route element={<ConfirmEmail />} path="/confirm-email" />

                    <Route element={<LoginSearch />} path="/login" />
                </Routes>
            </MemoryRouter>
        </StrictMode>
    );

beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=csrf-token; path=/';

    windowResizeObserver();

    vi.stubGlobal('fetch', fetchMock);

    authenticationStore.setState({authenticated: true, getAccount: getAccountMock});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
    vi.unstubAllGlobals();

    authenticationStore.setState(initialState);
});

describe('ConfirmEmail', () => {
    it('should confirm the email once and load the account again', async () => {
        fetchMock.mockResolvedValue({ok: true});

        renderConfirmEmail();

        expect(await screen.findByText('Your new email is confirmed')).toBeInTheDocument();
        expect(screen.getByRole('link')).toHaveAttribute('href', '/automation/account');
        expect(fetchMock).toHaveBeenCalledOnce();
        expect(fetchMock).toHaveBeenCalledWith(
            '/api/account/email-change/confirm',
            expect.objectContaining({body: JSON.stringify({key: 'email-key'}), method: 'POST'})
        );

        await waitFor(() => expect(getAccountMock).toHaveBeenCalledOnce());
    });

    it.each([
        [{entityClass: 'AdminUserDTO', errorKey: 116}, /invalid, expired, already used or belongs to another account/],
        [{entityClass: 'User', errorKey: 101}, /can no longer be used/],
        [{entityClass: 'User', errorKey: 1}, /Something went wrong/],
    ])('should explain the refusal %o', async (error, message) => {
        fetchMock.mockResolvedValue({json: () => Promise.resolve(error), ok: false});

        renderConfirmEmail();

        expect(await screen.findByText(message)).toBeInTheDocument();
        expect(getAccountMock).not.toHaveBeenCalled();
    });

    it('should ask a signed out person to sign in and keep the link for afterwards', async () => {
        authenticationStore.setState({authenticated: false});

        renderConfirmEmail();

        expect(await screen.findByTestId('login')).toHaveTextContent('?redirect=%2Fconfirm-email%3Fkey%3Demail-key');
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('should report a failed request', async () => {
        fetchMock.mockRejectedValue(new Error('offline'));

        renderConfirmEmail();

        expect(await screen.findByText(/Something went wrong/)).toBeInTheDocument();
    });
});
