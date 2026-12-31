import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useMyWorkspaceScopesQuery} from '@/shared/middleware/graphql';
import {act, mockScrollIntoView, render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WorkspaceUsers from '../WorkspaceUsers';

const hoisted = vi.hoisted(() => ({
    addWorkspaceUserMutate: vi.fn(),
    assignCustomRoleMutate: vi.fn(),
    authenticated: true,
    authorities: ['ROLE_USER'] as string[],
    captureRemoveOnSuccess: vi.fn(),
    captureUpdateOnError: vi.fn(),
    customRoles: [{id: '900', name: 'Deployer', scopes: ['WORKFLOW_VIEW']}] as unknown[],
    failedScopeEnvironments: [] as string[],
    invalidateQueries: vi.fn(),
    inviteWorkspaceUserMutate: vi.fn(),
    loadingScopeEnvironments: [] as string[],
    removeEnvironmentRoleMutate: vi.fn(),
    removeWorkspaceUserMutate: vi.fn(),
    scopes: ['WORKSPACE_MEMBER_MANAGE'] as string[],
    scopesByEnvironment: {} as Record<string, string[]>,
    setEnvironmentRoleMutate: vi.fn(),
    setManagedByGroupMutate: vi.fn(),
    updateWorkspaceUserRoleMutate: vi.fn(),
    workspaceUsers: [] as unknown[],
}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: vi.fn(
        (selector: (state: {account: {authorities: string[]; id: number}; authenticated: boolean}) => unknown) =>
            selector({
                account: {authorities: hoisted.authorities, id: 1},
                authenticated: hoisted.authenticated,
            })
    ),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    EnvironmentEnum: {Development: 'DEVELOPMENT', Production: 'PRODUCTION', Staging: 'STAGING'},
    WorkspaceRole: {Admin: 'ADMIN', Editor: 'EDITOR', Viewer: 'VIEWER'},
    useAddWorkspaceUserMutation: vi.fn(() => ({mutate: hoisted.addWorkspaceUserMutate})),
    useAssignWorkspaceUserCustomRoleMutation: vi.fn(() => ({mutate: hoisted.assignCustomRoleMutate})),
    useCustomRolesQuery: vi.fn(() => ({data: {customRoles: hoisted.customRoles}})),
    useInviteWorkspaceUserMutation: vi.fn(() => ({mutate: hoisted.inviteWorkspaceUserMutate})),
    useMyWorkspaceScopesQuery: vi.fn((variables: {environment?: string}) => {
        const environment = variables.environment ?? '';

        if (hoisted.loadingScopeEnvironments.includes(environment)) {
            return {data: undefined, isError: false, isLoading: true};
        }

        if (hoisted.failedScopeEnvironments.includes(environment)) {
            return {data: undefined, isError: true, isLoading: false};
        }

        return {
            data: {myWorkspaceScopes: hoisted.scopesByEnvironment[environment] ?? hoisted.scopes},
            isError: false,
            isLoading: false,
        };
    }),
    useRemoveWorkspaceUserEnvironmentRoleMutation: vi.fn(() => ({mutate: hoisted.removeEnvironmentRoleMutate})),
    useRemoveWorkspaceUserMutation: vi.fn((options: {onSuccess: () => void}) => {
        hoisted.captureRemoveOnSuccess(options.onSuccess);

        return {mutate: hoisted.removeWorkspaceUserMutate};
    }),
    useSetWorkspaceUserEnvironmentRoleMutation: vi.fn(() => ({mutate: hoisted.setEnvironmentRoleMutate})),
    useSetWorkspaceUsersManagedByGroupMutation: vi.fn(() => ({mutate: hoisted.setManagedByGroupMutate})),
    useUpdateWorkspaceUserRoleMutation: vi.fn((options: {onError: (error: Error) => void}) => {
        hoisted.captureUpdateOnError(options.onError);

        return {mutate: hoisted.updateWorkspaceUserRoleMutate};
    }),
    useUsersQuery: vi.fn(() => ({data: {users: {content: [{email: 'existing@example.com', id: 5}]}}})),
    useWorkspaceUsersQuery: vi.fn(() => ({data: {workspaceUsers: hoisted.workspaceUsers}, isLoading: false})),
}));

// Partial mock: the shared render helper builds a real QueryClient, so only useQueryClient is replaced.
vi.mock(import('@tanstack/react-query'), async (importOriginal) => ({
    ...(await importOriginal()),
    useQueryClient: vi.fn(() => ({invalidateQueries: hoisted.invalidateQueries}) as never),
}));

const member = {
    environment: null,
    id: '1',
    inherited: false,
    user: {email: 'member@example.com', firstName: 'Mem', lastName: 'Ber'},
    userId: '10',
    workspaceId: '7',
    workspaceRole: 'EDITOR',
};

const inheritedAdmin = {
    environment: null,
    id: null,
    inherited: true,
    user: {email: 'owner@example.com', firstName: 'Ten', lastName: 'Ant'},
    userId: '99',
    workspaceId: '7',
    workspaceRole: 'ADMIN',
};

const developmentRole = {
    environment: 'DEVELOPMENT',
    id: '2',
    inherited: false,
    user: {email: 'member@example.com', firstName: 'Mem', lastName: 'Ber'},
    userId: '10',
    workspaceId: '7',
    workspaceRole: 'EDITOR',
};

const productionRole = {
    environment: 'PRODUCTION',
    id: '3',
    inherited: false,
    user: {email: 'member@example.com', firstName: 'Mem', lastName: 'Ber'},
    userId: '10',
    workspaceId: '7',
    workspaceRole: 'VIEWER',
};

describe('WorkspaceUsers', () => {
    beforeEach(() => {
        // Radix Select needs both: jsdom implements neither pointer capture nor ResizeObserver.
        windowResizeObserver();
        mockScrollIntoView();

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }

        vi.clearAllMocks();
        hoisted.authenticated = true;
        hoisted.authorities = ['ROLE_USER'];
        hoisted.scopes = ['WORKSPACE_MEMBER_MANAGE'];
        hoisted.scopesByEnvironment = {};
        hoisted.loadingScopeEnvironments = [];
        hoisted.failedScopeEnvironments = [];
        hoisted.workspaceUsers = [member];
        hoisted.customRoles = [{id: '900', name: 'Deployer', scopes: ['WORKFLOW_VIEW']}];

        // The real store, driven through setState, rather than a mock returning a bare number. A mocked hook keeps
        // passing if the state shape changes underneath the page's selector; this breaks, which is the point.
        useWorkspaceStore.setState({currentWorkspaceId: 7});
    });

    it('renders for a workspace admin who is not a tenant admin', () => {
        // The page is reachable on the workspace scope rather than ROLE_ADMIN, unlike every sibling settings route.
        render(<WorkspaceUsers />);

        expect(screen.getByRole('button', {name: 'Invite User'})).toBeInTheDocument();
        expect(screen.getByText('member@example.com')).toBeInTheDocument();
    });

    it('refuses the page without the member-manage scope', () => {
        hoisted.scopes = ['WORKSPACE_VIEW'];

        render(<WorkspaceUsers />);

        expect(screen.getByText(/do not have permission/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Invite User'})).not.toBeInTheDocument();
    });

    it('invites by email', async () => {
        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Invite User'}));
        await userEvent.type(screen.getByPlaceholderText('colleague@example.com'), 'new@example.com');
        await userEvent.click(screen.getByRole('button', {name: 'Invite'}));

        expect(hoisted.inviteWorkspaceUserMutate).toHaveBeenCalledWith({
            email: 'new@example.com',
            role: 'EDITOR',
            workspaceId: '7',
        });
    });

    it('hides the add-existing-user tab from a workspace admin', async () => {
        // Enumerating every tenant account is ROLE_ADMIN-only and exposes the whole organisation's user list, so a
        // workspace admin adds an existing colleague through the email path instead.
        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Invite User'}));

        expect(screen.queryByRole('tab', {name: 'Add existing user'})).not.toBeInTheDocument();
    });

    it('offers the add-existing-user tab to a tenant admin', async () => {
        hoisted.authorities = ['ROLE_ADMIN'];

        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Invite User'}));

        expect(screen.getByRole('tab', {name: 'Add existing user'})).toBeInTheDocument();
    });

    it('withholds the add-existing-user tab from a stale admin account with no session', async () => {
        // The store clears `authenticated` before `getAccount()` reconciles `account` for the incoming user, so during a
        // logout/re-login transition the previous session's ROLE_ADMIN is still on `account`. Reading the authority
        // alone would hand the new user the admin-only tenant user picker for that window.
        hoisted.authenticated = false;
        hoisted.authorities = ['ROLE_ADMIN'];

        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Invite User'}));

        expect(screen.queryByRole('tab', {name: 'Add existing user'})).not.toBeInTheDocument();
    });

    it('locks an inherited row', () => {
        hoisted.workspaceUsers = [member, inheritedAdmin];

        render(<WorkspaceUsers />);

        expect(screen.getByText('owner@example.com')).toBeInTheDocument();
        expect(screen.getByText(/inherited from tenant admin/)).toBeInTheDocument();

        // One remove button, for the real member only — an inherited entry has no row to remove. It names the member it
        // acts on, so a screen reader can tell two near-identical rows apart.
        expect(screen.getAllByRole('button', {name: /from workspace/})).toHaveLength(1);
        expect(screen.getByRole('button', {name: 'Remove member@example.com from workspace'})).toBeInTheDocument();
    });

    it('removes a stored member once confirmed', async () => {
        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Remove member@example.com from workspace'}));

        expect(screen.getByText('Remove member@example.com from the workspace?')).toBeInTheDocument();
        expect(hoisted.removeWorkspaceUserMutate).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        expect(hoisted.removeWorkspaceUserMutate).toHaveBeenCalledWith({userId: '10', workspaceId: '7'});
    });

    it('keeps a member when removal is cancelled', async () => {
        render(<WorkspaceUsers />);

        await userEvent.click(screen.getByRole('button', {name: 'Remove member@example.com from workspace'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(hoisted.removeWorkspaceUserMutate).not.toHaveBeenCalled();
        expect(screen.queryByText('Remove member@example.com from the workspace?')).not.toBeInTheDocument();
    });

    it("invalidates the caller's own permission queries after a membership mutation", () => {
        // A membership mutation can move the operator's own access -- removing themselves, demoting themselves, or
        // trading a built-in role for a custom one. Invalidating only ['WorkspaceUsers'] left myWorkspaceScopes cached,
        // so this page went on offering Invite and Remove against an answer the server no longer gives.
        render(<WorkspaceUsers />);

        const onSuccess = hoisted.captureRemoveOnSuccess.mock.calls.at(-1)?.[0] as () => void;

        onSuccess();

        const invalidatedKeys = hoisted.invalidateQueries.mock.calls.map(
            (call) => (call[0] as {queryKey: string[]}).queryKey[0]
        );

        expect(invalidatedKeys).toContain('WorkspaceUsers');
        expect(invalidatedKeys).toContain('MyWorkspaceScopes');
    });

    it('offers custom roles alongside the built-in ones', async () => {
        render(<WorkspaceUsers />);

        // Two comboboxes: the invite-role picker and the member row's. The member's is last.
        const comboboxes = screen.getAllByRole('combobox');

        await userEvent.click(comboboxes[comboboxes.length - 1]);

        expect(screen.getByRole('option', {name: 'Deployer'})).toBeInTheDocument();
        expect(screen.getByRole('option', {name: 'Editor'})).toBeInTheDocument();
    });

    it('shows one role row per environment once a member has environment roles', async () => {
        hoisted.workspaceUsers = [developmentRole, productionRole];

        render(<WorkspaceUsers />);

        expect(await screen.findByText('Development')).toBeInTheDocument();
        expect(screen.getByText('Production')).toBeInTheDocument();

        // One member, listed once, not once per row.
        expect(screen.getAllByText('member@example.com')).toHaveLength(1);
    });

    it('explains that removing the only environment role makes it a workspace-wide role', async () => {
        hoisted.workspaceUsers = [developmentRole];

        render(<WorkspaceUsers />);

        await userEvent.click(await screen.findByRole('button', {name: /remove development role/i}));

        expect(screen.getByText(/becomes a workspace-wide role/i)).toBeInTheDocument();
        expect(screen.getByText(/keep the Editor role in every environment/i)).toBeInTheDocument();
    });

    it('offers no removal of the only environment role without member management in every environment', async () => {
        hoisted.scopesByEnvironment = {PRODUCTION: ['WORKSPACE_VIEW'], STAGING: ['WORKSPACE_VIEW']};
        hoisted.workspaceUsers = [developmentRole];

        render(<WorkspaceUsers />);

        expect(await screen.findByText('Development')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /remove development role/i})).not.toBeInTheDocument();
    });

    it('names a custom role in the only-role removal confirmation instead of leaving it blank', async () => {
        hoisted.workspaceUsers = [{...developmentRole, customRoleId: '999', workspaceRole: null}];

        render(<WorkspaceUsers />);

        await userEvent.click(await screen.findByRole('button', {name: /remove development role/i}));

        expect(screen.getByText(/keep the custom role in every environment/i)).toBeInTheDocument();
    });

    it('warns about that environment when the member holds others', async () => {
        hoisted.workspaceUsers = [developmentRole, productionRole];

        render(<WorkspaceUsers />);

        await userEvent.click(await screen.findByRole('button', {name: /remove development role/i}));

        expect(screen.getByText(/lose access to Development/i)).toBeInTheDocument();
    });

    it('removes an environment role once confirmed', async () => {
        hoisted.workspaceUsers = [developmentRole, productionRole];

        render(<WorkspaceUsers />);

        await userEvent.click(await screen.findByRole('button', {name: /remove development role/i}));
        await userEvent.click(screen.getByRole('button', {name: 'Remove'}));

        expect(hoisted.removeEnvironmentRoleMutate).toHaveBeenCalledWith({
            environment: 'DEVELOPMENT',
            userId: '10',
            workspaceId: '7',
        });
    });

    it('sends a custom role for one environment as customRoleId, not as a built-in role', async () => {
        hoisted.workspaceUsers = [developmentRole];

        render(<WorkspaceUsers />);

        await userEvent.click(await screen.findByRole('combobox', {name: /development role/i}));
        await userEvent.click(screen.getByRole('option', {name: 'Deployer'}));

        // The value carries a prefix rather than a role name; sending it as `role` would put a bogus enum on the wire.
        expect(hoisted.setEnvironmentRoleMutate).toHaveBeenCalledWith({
            customRoleId: '900',
            environment: 'DEVELOPMENT',
            userId: '10',
            workspaceId: '7',
        });
    });

    it('renders a workspace-wide role for a member with no environment rows', () => {
        render(<WorkspaceUsers />);

        expect(screen.queryByText('Development')).not.toBeInTheDocument();
        expect(screen.getByText('All environments')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /per-environment roles/i})).toBeInTheDocument();
    });

    it('asks for the member-manage scope in every environment', () => {
        render(<WorkspaceUsers />);

        const environments = vi
            .mocked(useMyWorkspaceScopesQuery)
            .mock.calls.map(([variables]) => (variables as {environment?: string}).environment);

        expect(new Set(environments)).toEqual(new Set(['DEVELOPMENT', 'PRODUCTION', 'STAGING']));
    });

    it('withholds workspace-wide member controls from a member who manages members in only some environments', () => {
        hoisted.scopesByEnvironment = {PRODUCTION: ['WORKSPACE_VIEW'], STAGING: ['WORKSPACE_VIEW']};

        render(<WorkspaceUsers />);

        expect(screen.getByText('member@example.com')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Invite User'})).not.toBeInTheDocument();
        expect(
            screen.queryByRole('button', {name: 'Remove member@example.com from workspace'})
        ).not.toBeInTheDocument();
    });

    it('offers per-environment roles to a member who manages members in every environment', () => {
        render(<WorkspaceUsers />);

        expect(screen.getByRole('button', {name: /per-environment roles/i})).toBeInTheDocument();
    });

    it('withholds per-environment roles from a member who manages members in only one environment', () => {
        hoisted.scopesByEnvironment = {PRODUCTION: ['WORKSPACE_VIEW'], STAGING: ['WORKSPACE_VIEW']};

        render(<WorkspaceUsers />);

        expect(screen.getByText('All environments')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /per-environment roles/i})).not.toBeInTheDocument();
    });

    it('withholds per-environment roles while one environment is still loading', () => {
        hoisted.loadingScopeEnvironments = ['PRODUCTION'];

        render(<WorkspaceUsers />);

        expect(screen.queryByRole('button', {name: /per-environment roles/i})).not.toBeInTheDocument();
    });

    it('withholds per-environment roles when one environment failed to load', () => {
        hoisted.failedScopeEnvironments = ['PRODUCTION'];

        render(<WorkspaceUsers />);

        expect(screen.getByText('All environments')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /per-environment roles/i})).not.toBeInTheDocument();
    });

    it('lets a member change environment roles only where they manage members', async () => {
        hoisted.scopesByEnvironment = {PRODUCTION: ['WORKSPACE_VIEW'], STAGING: ['WORKSPACE_VIEW']};
        hoisted.workspaceUsers = [developmentRole, productionRole];

        render(<WorkspaceUsers />);

        expect(await screen.findByRole('combobox', {name: /development role/i})).toBeEnabled();
        expect(screen.getByRole('combobox', {name: /production role/i})).toBeDisabled();
        expect(screen.getByRole('button', {name: /remove development role/i})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: /remove production role/i})).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox', {name: 'Grant a role in another environment'})).not.toBeInTheDocument();
    });

    it('renders a membership error inline rather than only as a toast', async () => {
        // The typed errors — last admin, self-demotion, inherited entry — answer what the operator just tried, so
        // they belong beside the control. A toast is gone before they can read it against the row.
        render(<WorkspaceUsers />);

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();

        const onError = hoisted.captureUpdateOnError.mock.calls.at(-1)?.[0] as (error: Error) => void;

        await act(async () => {
            onError(new Error('Cannot remove the last admin of workspace 7'));
        });

        expect(screen.getByRole('alert')).toHaveTextContent('Cannot remove the last admin');
    });

    describe('roles given by a group', () => {
        const groupMember = {...member, groupAvailable: true, scimGroupName: 'Marketing'};
        const matchingMember = {
            ...member,
            groupAvailable: true,
            id: '4',
            scimGroupName: null,
            user: {email: 'matching@example.com', firstName: 'Mat', lastName: 'Ching'},
            userId: '11',
        };

        it('locks the role and names the group', () => {
            hoisted.workspaceUsers = [groupMember];

            render(<WorkspaceUsers />);

            expect(screen.getByText('Given by the group Marketing')).toBeInTheDocument();
            expect(screen.getByRole('combobox')).toBeDisabled();
            expect(screen.queryByRole('button', {name: 'Use per-environment roles'})).not.toBeInTheDocument();
            expect(
                screen.queryByRole('button', {name: 'Remove member@example.com from workspace'})
            ).not.toBeInTheDocument();
        });

        it('offers no switch when no linked group matches anyone', () => {
            render(<WorkspaceUsers />);

            expect(screen.queryByRole('switch')).not.toBeInTheDocument();
            expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        });

        it('turns the switch off at once and keeps the role', async () => {
            hoisted.workspaceUsers = [groupMember];

            render(<WorkspaceUsers />);

            await userEvent.click(screen.getByRole('switch', {name: 'Managed by group: member@example.com'}));

            expect(hoisted.setManagedByGroupMutate).toHaveBeenCalledWith({
                managed: false,
                userIds: ['10'],
                workspaceId: '7',
            });
        });

        it('asks before a group replaces a role given by hand', async () => {
            hoisted.workspaceUsers = [matchingMember];

            render(<WorkspaceUsers />);

            await userEvent.click(screen.getByRole('switch', {name: 'Managed by group: matching@example.com'}));

            expect(hoisted.setManagedByGroupMutate).not.toHaveBeenCalled();
            expect(screen.getByText(/replaces the role they have now/)).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Manage by group'}));

            expect(hoisted.setManagedByGroupMutate).toHaveBeenCalledWith({
                managed: true,
                userIds: ['11'],
                workspaceId: '7',
            });
        });

        it('changes several members in one request', async () => {
            const secondMatchingMember = {
                ...matchingMember,
                id: '5',
                user: {email: 'second@example.com', firstName: 'Sec', lastName: 'Ond'},
                userId: '12',
            };

            hoisted.workspaceUsers = [member, matchingMember, secondMatchingMember, inheritedAdmin];

            render(<WorkspaceUsers />);

            expect(screen.queryByRole('checkbox', {name: 'Select member@example.com'})).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'Select matching@example.com'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'Select second@example.com'}));

            expect(screen.getByText('2 selected')).toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Turn on Managed by group'}));
            await userEvent.click(screen.getByRole('button', {name: 'Manage by group'}));

            expect(hoisted.setManagedByGroupMutate).toHaveBeenCalledTimes(1);
            expect(hoisted.setManagedByGroupMutate).toHaveBeenCalledWith({
                managed: true,
                userIds: ['11', '12'],
                workspaceId: '7',
            });
        });

        it('shows the switch but locks it without the scope in every environment', () => {
            hoisted.scopesByEnvironment = {PRODUCTION: ['WORKSPACE_VIEW']};
            hoisted.workspaceUsers = [groupMember];

            render(<WorkspaceUsers />);

            expect(screen.getByRole('switch', {name: 'Managed by group: member@example.com'})).toBeDisabled();
            expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
        });
    });
});
