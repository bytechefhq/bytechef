import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {Mock, afterEach, beforeEach, expect, it, vi} from 'vitest';

import OAuth2Redirect from '../OAuth2Redirect';
import {mockApplicationInfoStore} from './mocks/mockApplicationInfoStore';
import {mockAuthenticationStore} from './mocks/mockAuthenticationStore';

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn(),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: vi.fn(),
}));

const LoginPage = () => <div>Login Page</div>;
const HomePage = () => <div>Home Page</div>;

const LoginSearch = () => <div>Login Search {useLocation().search || 'empty'}</div>;

const ProfilePage = () => <div>Profile Page {useLocation().search}</div>;

const renderOAuth2Redirect = (entry = '/oauth2/redirect') => {
    render(
        <MemoryRouter initialEntries={[entry]}>
            <Routes>
                <Route element={<OAuth2Redirect />} path="/oauth2/redirect" />

                <Route element={<HomePage />} path="/" />

                <Route element={<ProfilePage />} path="/automation/account" />

                <Route element={<ProfilePage />} path="/embedded/account" />

                <Route element={<LoginPage />} path="/login" />
            </Routes>
        </MemoryRouter>
    );
};

beforeEach(() => {
    mockApplicationInfoStore();
    mockAuthenticationStore({
        getAccount: vi.fn().mockResolvedValue(null),
    });
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
});

it('should redirect to home when account is returned successfully', async () => {
    mockAuthenticationStore({
        getAccount: vi.fn().mockResolvedValue({email: 'test@example.com', firstName: 'Test', lastName: 'User'}),
    });

    renderOAuth2Redirect();

    await waitFor(() => {
        expect(screen.getByText('Home Page')).toBeInTheDocument();
    });
});

it('should redirect to login with error when no account is returned', async () => {
    mockAuthenticationStore({
        getAccount: vi.fn().mockResolvedValue(null),
    });

    renderOAuth2Redirect();

    await waitFor(() => {
        expect(screen.getByText('Login Page')).toBeInTheDocument();
    });
});

it('should redirect to login with error when getAccount rejects', async () => {
    mockAuthenticationStore({
        getAccount: vi.fn().mockRejectedValue(new Error('Network error')),
    });

    renderOAuth2Redirect();

    await waitFor(() => {
        expect(screen.getByText('Login Page')).toBeInTheDocument();
    });
});

it('should redirect to home immediately when already authenticated', async () => {
    (useAuthenticationStore as unknown as Mock).mockReturnValue({
        authenticated: true,
        getAccount: vi.fn().mockResolvedValue(null),
    });

    renderOAuth2Redirect();

    await waitFor(() => {
        expect(screen.getByText('Home Page')).toBeInTheDocument();
    });
});

it('should load the authorization endpoint from the server when it was the remembered destination', async () => {
    const assignMock = vi.fn();

    vi.stubGlobal('location', {...window.location, assign: assignMock});

    window.sessionStorage.setItem('bytechef.loginRedirect', '/oauth2/authorize?response_type=code&client_id=client');

    mockAuthenticationStore({
        getAccount: vi.fn().mockResolvedValue({email: 'test@example.com', firstName: 'Test', lastName: 'User'}),
    });

    renderOAuth2Redirect();

    await waitFor(() => {
        expect(assignMock).toHaveBeenCalledWith('/oauth2/authorize?response_type=code&client_id=client');
    });

    expect(screen.queryByText('Home Page')).not.toBeInTheDocument();

    vi.unstubAllGlobals();
});

it.each([null, '/embedded/account'])(
    'should return to the profile with the link result, coming from %s',
    async (path) => {
        if (path) {
            window.sessionStorage.setItem('bytechef.loginRedirect', path);
        }

        mockAuthenticationStore({
            getAccount: vi.fn().mockResolvedValue({email: 'test@example.com'}),
        });

        renderOAuth2Redirect('/oauth2/redirect?link=linked');

        expect(await screen.findByText('Profile Page ?link=linked')).toBeInTheDocument();
    }
);

it('should not report a failed sign-in when the session ended while linking', async () => {
    mockAuthenticationStore({getAccount: vi.fn().mockResolvedValue(undefined)});

    render(
        <MemoryRouter initialEntries={['/oauth2/redirect?link=link_expired']}>
            <Routes>
                <Route element={<OAuth2Redirect />} path="/oauth2/redirect" />

                <Route element={<LoginSearch />} path="/login" />
            </Routes>
        </MemoryRouter>
    );

    expect(await screen.findByText('Login Search empty')).toBeInTheDocument();
});
