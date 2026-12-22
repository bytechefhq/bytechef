import {fireEvent, render, screen, userEvent} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {AppSidebarFooter} from '../AppSidebarFooter';

const DOCS = {
    changelogUrl: 'https://changelog.example.com',
    communitySupportUrl: 'https://community.example.com',
    documentationUrl: 'https://docs.example.com',
    reportBugUrl: 'https://bugs.example.com',
};

const hoisted = vi.hoisted(() => ({
    authorities: [] as string[],
    canCreateProject: false,
    canDisableNewLayout: false,
    canEnableNewLayout: false,
    currentType: 0,
    disableNewLayoutMock: vi.fn(),
    docs: {} as Record<string, string | undefined>,
    edition: 'CE',
    enableNewLayoutMock: vi.fn(),
    logoutMock: vi.fn(() => Promise.resolve()),
    userGuidingEnabled: false,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useEnvironmentsQuery: () => ({data: {environments: []}}),
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.canCreateProject,
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => () => false,
}));

vi.mock('../hooks/useNewLayout', () => ({
    default: () => ({
        canDisable: hoisted.canDisableNewLayout,
        canEnable: hoisted.canEnableNewLayout,
        disable: hoisted.disableNewLayoutMock,
        enable: hoisted.enableNewLayoutMock,
    }),
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    EditionType: {CE: 'CE', EE: 'EE'},
    useApplicationInfoStore: vi.fn(
        (
            selector: (state: {
                application: {edition: string} | null;
                docs: Record<string, string | undefined>;
                userGuiding: {containerId: string | undefined; enabled: boolean};
            }) => unknown
        ) =>
            selector({
                application: {edition: hoisted.edition},
                docs: hoisted.docs,
                userGuiding: {containerId: 'container', enabled: hoisted.userGuidingEnabled},
            })
    ),
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn(
        (
            selector: (state: {
                account: {authorities: string[]; email: string; id: number} | undefined;
                logout: () => void;
            }) => unknown
        ) =>
            selector({
                account: {authorities: hoisted.authorities, email: 'user@localhost.com', id: 1},
                logout: hoisted.logoutMock,
            })
    ),
}));

vi.mock('@/pages/home/stores/usePlatformTypeStore', () => ({
    PlatformType: {AUTOMATION: 0, EMBEDDED: 1},
    usePlatformTypeStore: vi.fn((selector: (state: {currentType: number; setCurrentType: () => void}) => unknown) =>
        selector({currentType: hoisted.currentType, setCurrentType: vi.fn()})
    ),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: vi.fn(
        (
            selector: (state: {
                currentEnvironmentId: number | undefined;
                setCurrentEnvironmentId: () => void;
            }) => unknown
        ) => selector({currentEnvironmentId: 0, setCurrentEnvironmentId: vi.fn()})
    ),
}));

describe('AppSidebarFooter', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.authorities = [];
        hoisted.canCreateProject = false;
        hoisted.canDisableNewLayout = false;
        hoisted.canEnableNewLayout = false;
        hoisted.currentType = 0;
        hoisted.docs = {...DOCS};
        hoisted.edition = 'CE';
        hoisted.userGuidingEnabled = false;
    });

    it('renders the user menu trigger with the signed-in email', () => {
        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        expect(screen.getByRole('button', {name: 'User menu'})).toBeInTheDocument();
        expect(screen.getAllByText('user@localhost.com').length).toBeGreaterThan(0);
    });

    it('shows the account menu with Log Out when opened', async () => {
        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));

        expect(screen.getByText('Log Out')).toBeInTheDocument();
        // Email appears in both the trigger and the open menu.
        expect(screen.getAllByText('user@localhost.com').length).toBeGreaterThanOrEqual(2);
    });

    it('switches back to the old layout only while the new one is on', async () => {
        const user = userEvent.setup();

        const {unmount} = render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));

        expect(screen.queryByText('Switch to the old layout')).not.toBeInTheDocument();

        unmount();

        hoisted.canDisableNewLayout = true;

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Switch to the old layout'));

        expect(hoisted.disableNewLayoutMock).toHaveBeenCalledOnce();
    });

    it('switches to the new layout while the old one is on', async () => {
        hoisted.canEnableNewLayout = true;

        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Switch to the new layout'));

        expect(hoisted.enableNewLayoutMock).toHaveBeenCalledOnce();
    });

    it('no longer offers Approval Tasks in the user menu', async () => {
        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));

        expect(screen.getByText('Log Out')).toBeInTheDocument();
        expect(screen.queryByText('Approval Tasks')).not.toBeInTheDocument();
    });

    it('opens the Automation settings from an Organization settings page after coming from Automation', async () => {
        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/settings/users']}>
                <Routes>
                    <Route element={<AppSidebarFooter />} path="/settings/users" />

                    <Route element={<div>Automation settings page</div>} path="/automation/settings" />

                    <Route element={<div>Embedded settings page</div>} path="/embedded/settings" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Settings'));

        expect(await screen.findByText('Automation settings page')).toBeInTheDocument();
    });

    it('opens the Automation account from an Organization settings page after coming from Automation', async () => {
        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/settings/users']}>
                <Routes>
                    <Route element={<AppSidebarFooter />} path="/settings/users" />

                    <Route element={<div>Automation account page</div>} path="/automation/account" />

                    <Route element={<div>Embedded account page</div>} path="/embedded/account" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Your account'));

        expect(await screen.findByText('Automation account page')).toBeInTheDocument();
    });

    it('opens the Embedded settings from an Organization settings page after coming from Embedded', async () => {
        hoisted.currentType = 1;

        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/settings/users']}>
                <Routes>
                    <Route element={<AppSidebarFooter />} path="/settings/users" />

                    <Route element={<div>Automation settings page</div>} path="/automation/settings" />

                    <Route element={<div>Embedded settings page</div>} path="/embedded/settings" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Settings'));

        expect(await screen.findByText('Embedded settings page')).toBeInTheDocument();
    });

    it('opens the Help & Feedback links in a new tab', async () => {
        const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);
        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        expect(await screen.findByText('Need Help?')).toBeInTheDocument();

        fireEvent.click(screen.getByText('Documentation'));

        expect(openSpy).toHaveBeenLastCalledWith(DOCS.documentationUrl, '_blank', 'noopener,noreferrer');

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));
        fireEvent.click(await screen.findByText('Changelog'));

        expect(openSpy).toHaveBeenLastCalledWith(DOCS.changelogUrl, '_blank', 'noopener,noreferrer');

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));
        fireEvent.click(await screen.findByText('Community Support'));

        expect(openSpy).toHaveBeenLastCalledWith(DOCS.communitySupportUrl, '_blank', 'noopener,noreferrer');

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));
        fireEvent.click(await screen.findByText('Report a Bug'));

        expect(openSpy).toHaveBeenLastCalledWith(DOCS.reportBugUrl, '_blank', 'noopener,noreferrer');

        openSpy.mockRestore();
    });

    it('opens the bytechef.io changelog when running on the cloud host', async () => {
        const locationSpy = vi.spyOn(window, 'location', 'get').mockReturnValue({
            ...window.location,
            hostname: 'app.bytechef.io',
        });
        const openSpy = vi.spyOn(window, 'open').mockImplementation(() => null);

        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));
        fireEvent.click(await screen.findByText('Changelog'));

        expect(openSpy).toHaveBeenLastCalledWith('https://www.bytechef.io/changelog', '_blank', 'noopener,noreferrer');

        openSpy.mockRestore();
        locationSpy.mockRestore();
    });

    it('hides the links whose URLs are not configured', async () => {
        hoisted.docs = {documentationUrl: DOCS.documentationUrl};

        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        expect(await screen.findByText('Documentation')).toBeInTheDocument();
        expect(screen.queryByText('Changelog')).not.toBeInTheDocument();
        expect(screen.queryByText('Need Help?')).not.toBeInTheDocument();
        expect(screen.queryByText('Community Support')).not.toBeInTheDocument();
        expect(screen.queryByText('Report a Bug')).not.toBeInTheDocument();
    });

    it('shows the Getting started help item for EE admins on embedded pages', async () => {
        hoisted.authorities = ['ROLE_ADMIN'];
        hoisted.edition = 'EE';

        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/embedded/integrations']}>
                <Routes>
                    <Route element={<AppSidebarFooter />} path="/embedded/integrations" />

                    <Route element={<div>Getting started page</div>} path="/embedded/getting-started" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        fireEvent.click(await screen.findByText('Getting started'));

        expect(await screen.findByText('Getting started page')).toBeInTheDocument();
    });

    it('shows the Getting started help item on automation pages for users who can create projects', async () => {
        hoisted.canCreateProject = true;

        const user = userEvent.setup();

        render(
            <MemoryRouter initialEntries={['/automation/projects']}>
                <Routes>
                    <Route element={<AppSidebarFooter />} path="/automation/projects" />

                    <Route element={<div>Automation getting started page</div>} path="/automation/getting-started" />
                </Routes>
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        fireEvent.click(await screen.findByText('Getting started'));

        expect(await screen.findByText('Automation getting started page')).toBeInTheDocument();
    });

    it('hides the Getting started help item for non-admins and outside embedded pages', async () => {
        hoisted.edition = 'EE';

        const user = userEvent.setup();

        const {unmount} = render(
            <MemoryRouter initialEntries={['/embedded/integrations']}>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        expect(await screen.findByText('Report a Bug')).toBeInTheDocument();
        expect(screen.queryByText('Getting started')).not.toBeInTheDocument();

        unmount();

        hoisted.authorities = ['ROLE_ADMIN'];

        render(
            <MemoryRouter initialEntries={['/automation/projects']}>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        expect(await screen.findByText('Report a Bug')).toBeInTheDocument();
        expect(screen.queryByText('Getting started')).not.toBeInTheDocument();
    });

    it('does not offer a guide toggle even when UserGuiding is enabled', async () => {
        hoisted.userGuidingEnabled = true;

        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <AppSidebarFooter />
            </MemoryRouter>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Help & Feedback'));

        expect(await screen.findByText('Report a Bug')).toBeInTheDocument();
        expect(screen.queryByText('Hide Guide')).not.toBeInTheDocument();
        expect(screen.queryByText('Show Guide')).not.toBeInTheDocument();
    });

    it('drops the query cache on log out without refetching anything', async () => {
        const user = userEvent.setup();
        const queryClient = new QueryClient();

        const cancelQueriesSpy = vi.spyOn(queryClient, 'cancelQueries');
        const clearSpy = vi.spyOn(queryClient, 'clear');
        const resetQueriesSpy = vi.spyOn(queryClient, 'resetQueries');

        render(
            <QueryClientProvider client={queryClient}>
                <MemoryRouter>
                    <AppSidebarFooter />
                </MemoryRouter>
            </QueryClientProvider>
        );

        await user.click(screen.getByRole('button', {name: 'User menu'}));
        await user.click(screen.getByText('Log Out'));

        expect(resetQueriesSpy).not.toHaveBeenCalled();
        expect(cancelQueriesSpy).toHaveBeenCalled();
        expect(hoisted.logoutMock).toHaveBeenCalled();
        expect(clearSpy).toHaveBeenCalled();
    });
});
