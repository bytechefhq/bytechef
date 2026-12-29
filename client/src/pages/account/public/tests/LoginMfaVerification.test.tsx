import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {Mock, afterEach, beforeEach, expect, it, vi} from 'vitest';

import AccountErrorPage from '../AccountErrorPage';
import Login from '../Login';
import {mockApplicationInfoStore} from './mocks/mockApplicationInfoStore';

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    EditionType: {CE: 'CE', EE: 'EE'},
    useApplicationInfoStore: vi.fn(),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: vi.fn(() => vi.fn()),
}));

let fetchMock: Mock;

beforeEach(() => {
    mockApplicationInfoStore();
    windowResizeObserver();

    fetchMock = vi.fn();

    vi.stubGlobal('fetch', fetchMock);

    authenticationStore.getState().reset();
    authenticationStore.setState({mfaRequired: true});
});

afterEach(() => {
    vi.unstubAllGlobals();

    authenticationStore.getState().reset();

    resetAll();
});

const submitCode = async () => {
    render(
        <MemoryRouter initialEntries={['/login']}>
            <Routes>
                <Route element={<Login />} path="/login" />

                <Route element={<AccountErrorPage />} path="/account-error" />
            </Routes>
        </MemoryRouter>
    );

    await userEvent.type(screen.getByLabelText('MFA verification code'), '123456');
    await userEvent.click(screen.getByRole('button', {name: 'Verify'}));
};

it('should tell the user that verification is locked and stay on the verification step', async () => {
    fetchMock.mockResolvedValue(new Response(null, {status: 429}));

    await submitCode();

    expect(await screen.findByText('Too many failed attempts. Please try again later.')).toBeInTheDocument();
    expect(screen.getByText('Two-Factor Authentication')).toBeInTheDocument();
});

it('should tell the user that the code is wrong and stay on the verification step', async () => {
    fetchMock.mockResolvedValue(new Response(null, {status: 400}));

    await submitCode();

    expect(await screen.findByText('Invalid code. Please try again.')).toBeInTheDocument();
    expect(screen.getByText('Two-Factor Authentication')).toBeInTheDocument();
});

it('should return to the sign-in form when the pending sign-in has expired', async () => {
    fetchMock.mockResolvedValue(new Response(null, {status: 401}));

    await submitCode();

    expect(await screen.findByText('Welcome back')).toBeInTheDocument();
    expect(screen.queryByText('Two-Factor Authentication')).not.toBeInTheDocument();
});

it('should send the code once when Enter is pressed twice', async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));

    render(
        <MemoryRouter initialEntries={['/login']}>
            <Login />
        </MemoryRouter>
    );

    await userEvent.type(screen.getByLabelText('MFA verification code'), '123456{Enter}{Enter}');

    expect(fetchMock).toHaveBeenCalledTimes(1);
});
