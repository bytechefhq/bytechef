import {getLoginRedirect} from '@/shared/auth/login-redirect-utils';
import {authenticationStore, useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {
    act,
    createTestQueryClientWrapper,
    fireEvent,
    render,
    resetAll,
    screen,
    waitFor,
} from '@/shared/util/test-utils';
import {MemoryRouter, Navigate, Route, Routes, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ResumeForm from '../ResumeForm';

const QUESTION = {
    formTitle: 'Which region?',
    inputs: [{defaultValue: 'eu', fieldLabel: 'Region', fieldName: 'question_0', fieldType: 5}],
    requestKind: 'QUESTION',
    respondentsRestricted: true,
};

const SignInPage = () => {
    const authenticated = useAuthenticationStore((state) => state.authenticated);

    const {search} = useLocation();

    return authenticated ? <Navigate replace to={getLoginRedirect(search) || '/'} /> : <div>Sign-in page {search}</div>;
};

describe('ResumeForm', () => {
    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = global.fetch;

    const renderPage = (path = '/resume/abc') => {
        const Wrapper = createTestQueryClientWrapper();

        return render(
            <Wrapper>
                <MemoryRouter initialEntries={[path]}>
                    <Routes>
                        <Route element={<ResumeForm />} path="/resume/:id" />

                        <Route element={<SignInPage />} path="/login" />
                    </Routes>
                </MemoryRouter>
            </Wrapper>
        );
    };

    const respond = (status: number, body: unknown = {}) =>
        new Response(status === 204 ? null : JSON.stringify(body), {
            headers: {'Content-Type': 'application/json'},
            status,
        });

    beforeEach(() => {
        authenticationStore.setState({authenticated: false});
        fetchSpy.mockReset();

        global.fetch = fetchSpy;
    });

    afterEach(() => {
        global.fetch = originalFetch;

        resetAll();
    });

    it('signs in and comes back to answer', async () => {
        fetchSpy.mockImplementation(async () => respond(401));

        renderPage('/resume/abc?approved=true');

        expect(await screen.findByText(/Sign-in page/)).toHaveTextContent(
            encodeURIComponent('/resume/abc?approved=true')
        );

        fetchSpy.mockReset();
        fetchSpy.mockImplementation(async (_input, init) =>
            init?.method === 'POST' ? respond(204) : respond(200, QUESTION)
        );

        act(() => authenticationStore.setState({authenticated: true}));

        fireEvent.click(await screen.findByRole('button', {name: 'Send answer'}));

        expect(await screen.findByRole('heading', {name: 'Answer sent'})).toBeInTheDocument();

        const postCall = fetchSpy.mock.calls.find(([, init]) => init?.method === 'POST');

        expect(postCall?.[0]).toBe('/api/platform/internal/approval-form/abc/responses');
        expect(postCall?.[1]?.body).toBe(JSON.stringify({question_0: 'eu'}));
    });

    it('does not loop when the server keeps asking a signed-in person to sign in', async () => {
        fetchSpy.mockImplementation(async () => respond(401));

        renderPage();

        await screen.findByText(/Sign-in page/);

        act(() => authenticationStore.setState({authenticated: true}));

        expect(await screen.findByText(/You can't answer this. Ask the person who set it up/)).toBeInTheDocument();
        expect(screen.queryByText(/Sign-in page/)).not.toBeInTheDocument();
    });

    it('signs a refused person out, and another account comes back to answer', async () => {
        authenticationStore.setState({authenticated: true});

        fetchSpy.mockImplementation(async (input) => {
            if (input === '/api/logout') {
                return respond(200);
            }

            return respond(input === '/api/account' ? 401 : 403);
        });

        renderPage('/resume/abc?approved=true');

        fireEvent.click(await screen.findByRole('link', {name: 'Sign in with another account'}));

        expect(await screen.findByText(/Sign-in page/)).toHaveTextContent(
            encodeURIComponent('/resume/abc?approved=true')
        );
        expect(fetchSpy.mock.calls.filter(([input]) => input === '/api/logout')).toHaveLength(1);

        await waitFor(() => expect(authenticationStore.getState().loading).toBe(false));

        fetchSpy.mockImplementation(async () => respond(200, QUESTION));

        act(() => authenticationStore.setState({authenticated: true}));

        expect(await screen.findByRole('button', {name: 'Send answer'})).toBeInTheDocument();
    });

    it('stays on the refusal when the other account cannot answer either', async () => {
        authenticationStore.setState({authenticated: true});

        fetchSpy.mockImplementation(async (input) => {
            if (input === '/api/logout') {
                return respond(200);
            }

            return respond(input === '/api/account' ? 401 : 403);
        });

        renderPage();

        fireEvent.click(await screen.findByRole('link', {name: 'Sign in with another account'}));

        await screen.findByText(/Sign-in page/);

        await waitFor(() => expect(authenticationStore.getState().loading).toBe(false));

        const callCount = fetchSpy.mock.calls.length;

        act(() => authenticationStore.setState({authenticated: true}));

        expect(await screen.findByRole('link', {name: 'Sign in with another account'})).toBeInTheDocument();
        expect(screen.queryByText(/Sign-in page/)).not.toBeInTheDocument();
        expect(fetchSpy.mock.calls.length).toBe(callCount + 1);
        expect(fetchSpy.mock.calls.filter(([input]) => input === '/api/logout')).toHaveLength(1);
    });

    it('comes back to the refusal when the sign-out fails', async () => {
        authenticationStore.setState({authenticated: true});

        fetchSpy.mockImplementation(async (input) => {
            if (input === '/api/logout') {
                return respond(500);
            }

            return input === '/api/account' ? respond(200, {activated: true}) : respond(403);
        });

        renderPage();

        fireEvent.click(await screen.findByRole('link', {name: 'Sign in with another account'}));

        await waitFor(() => expect(fetchSpy.mock.calls.filter(([input]) => input === '/api/account')).toHaveLength(1));

        expect(await screen.findByRole('link', {name: 'Sign in with another account'})).toBeInTheDocument();
        expect(fetchSpy.mock.calls.filter(([input]) => input === '/api/logout')).toHaveLength(1);
    });

    it('goes to the sign-in page when the session ended before the answer', async () => {
        authenticationStore.setState({authenticated: true});
        fetchSpy.mockImplementation(async (_input, init) =>
            init?.method === 'POST' ? respond(401) : respond(200, QUESTION)
        );

        renderPage();

        fireEvent.click(await screen.findByRole('button', {name: 'Send answer'}));

        expect(await screen.findByText(/Sign-in page/)).toHaveTextContent(encodeURIComponent('/resume/abc'));
    });
});
