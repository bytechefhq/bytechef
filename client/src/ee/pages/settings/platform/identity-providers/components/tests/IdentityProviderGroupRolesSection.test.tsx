import {
    createTestQueryClientWrapper,
    mockScrollIntoView,
    render,
    resetAll,
    screen,
    userEvent,
    waitFor,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import IdentityProviderGroupRolesSection from '../IdentityProviderGroupRolesSection';

const hoisted = vi.hoisted(() => ({
    failingOperation: null as string | null,
    fetch: vi.fn(),
    links: [] as unknown[],
    scimGroups: [] as unknown[],
    workspaces: {data: [] as unknown[], isError: false, isLoading: false},
}));

vi.mock('@/ee/shared/queries/automation/workspaces.queries', () => ({
    useGetWorkspacesQuery: () => hoisted.workspaces,
}));

const marketingLink = {customRoleId: null, id: '1', scimGroupId: '7', workspaceId: '3', workspaceRole: 'EDITOR'};
const salesLink = {customRoleId: '900', id: '2', scimGroupId: '8', workspaceId: '3', workspaceRole: null};

const renderSection = () =>
    render(<IdentityProviderGroupRolesSection identityProviderId="5" />, {wrapper: createTestQueryClientWrapper()});

const getSavedVariables = () =>
    hoisted.fetch.mock.calls
        .map(([, init]) => JSON.parse(init.body))
        .filter(({query}) => query.includes('mutation SaveScimGroupWorkspaceRoles'))
        .map(({variables}) => variables);

const choose = async (label: string, option: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: label}));
    await userEvent.click(await screen.findByRole('option', {name: option}));
};

beforeEach(() => {
    windowResizeObserver();
    mockScrollIntoView();

    if (!Element.prototype.hasPointerCapture) {
        Element.prototype.hasPointerCapture = vi.fn(() => false);
        Element.prototype.setPointerCapture = vi.fn();
        Element.prototype.releasePointerCapture = vi.fn();
    }

    hoisted.failingOperation = null;
    hoisted.links = [marketingLink, salesLink];
    hoisted.scimGroups = [
        {displayName: 'Marketing', id: '7', memberCount: 3},
        {displayName: 'Sales', id: '8', memberCount: 1},
    ];
    hoisted.workspaces = {data: [{id: 3, name: 'Default'}], isError: false, isLoading: false};

    hoisted.fetch.mockImplementation(async (_url: string, init: RequestInit) => {
        const {query, variables} = JSON.parse(String(init.body));
        const operation = query.match(/(?:query|mutation) (\w+)/)[1];

        if (operation === hoisted.failingOperation) {
            return new Response(JSON.stringify({errors: [{message: 'Workspace not found: 3'}]}), {status: 200});
        }

        const data: Record<string, unknown> = {
            CustomRoles: {customRoles: [{description: null, id: '900', name: 'Deployer', scopes: []}]},
            SaveScimGroupWorkspaceRoles: {
                saveScimGroupWorkspaceRoles: variables.links?.map((link: object, index: number) => ({
                    customRoleId: null,
                    id: String(index + 1),
                    workspaceRole: null,
                    ...link,
                })),
            },
            ScimGroupWorkspaceRoles: {scimGroupWorkspaceRoles: hoisted.links},
            scimGroups: {scimGroups: hoisted.scimGroups},
        };

        return new Response(JSON.stringify({data: data[operation]}), {status: 200});
    });

    vi.stubGlobal('fetch', hoisted.fetch);
});

afterEach(() => {
    resetAll();
    vi.unstubAllGlobals();
    vi.clearAllMocks();
});

describe('IdentityProviderGroupRolesSection', () => {
    it('should list the links in their order', async () => {
        renderSection();

        const rows = await screen.findAllByRole('listitem');

        expect(rows).toHaveLength(2);
        expect(within(rows[0]).getByRole('combobox', {name: 'Group 1'})).toHaveTextContent('Marketing');
        expect(within(rows[0]).getByRole('combobox', {name: 'Role 1'})).toHaveTextContent('Editor');
        expect(within(rows[1]).getByRole('combobox', {name: 'Group 2'})).toHaveTextContent('Sales');
        expect(within(rows[1]).getByRole('combobox', {name: 'Role 2'})).toHaveTextContent('Deployer');
        expect(screen.getByRole('button', {name: 'Save group roles'})).toBeDisabled();
    });

    it('should save a changed order', async () => {
        renderSection();

        await userEvent.click(await screen.findByRole('button', {name: 'Move link 2 up'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save group roles'}));

        await waitFor(() => {
            expect(getSavedVariables()).toEqual([
                {
                    identityProviderId: '5',
                    links: [
                        {customRoleId: '900', scimGroupId: '8', workspaceId: '3'},
                        {scimGroupId: '7', workspaceId: '3', workspaceRole: 'EDITOR'},
                    ],
                },
            ]);
        });

        await waitFor(() => {
            expect(screen.getByRole('button', {name: 'Save group roles'})).toBeDisabled();
        });

        expect(screen.getByRole('combobox', {name: 'Group 1'})).toHaveTextContent('Sales');
    });

    it('should save a new link only when it is complete', async () => {
        hoisted.links = [];

        renderSection();

        await userEvent.click(await screen.findByRole('button', {name: 'Add link'}));

        expect(screen.getByRole('button', {name: 'Save group roles'})).toBeDisabled();

        await choose('Group 1', 'Marketing (3 members)');
        await choose('Workspace 1', 'Default');
        await choose('Role 1', 'Viewer');
        await userEvent.click(screen.getByRole('button', {name: 'Save group roles'}));

        await waitFor(() => {
            expect(getSavedVariables()).toEqual([
                {
                    identityProviderId: '5',
                    links: [{scimGroupId: '7', workspaceId: '3', workspaceRole: 'VIEWER'}],
                },
            ]);
        });
    });

    it('should refuse the same group and workspace twice', async () => {
        renderSection();

        await screen.findAllByRole('listitem');
        await choose('Group 2', 'Marketing (3 members)');

        expect(screen.getByText('A group can be linked to a workspace only once.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save group roles'})).toBeDisabled();
    });

    it('should save the removal of the last link', async () => {
        hoisted.links = [marketingLink];

        renderSection();

        await userEvent.click(await screen.findByRole('button', {name: 'Remove link 1'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save group roles'}));

        await waitFor(() => {
            expect(getSavedVariables()).toEqual([{identityProviderId: '5', links: []}]);
        });
    });

    it('should not offer to save when the links could not be loaded', async () => {
        hoisted.failingOperation = 'ScimGroupWorkspaceRoles';

        renderSection();

        expect(await screen.findByRole('alert')).toHaveTextContent('The group roles could not be loaded.');
        expect(screen.queryByRole('button', {name: 'Save group roles'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add link'})).not.toBeInTheDocument();
    });

    it('should keep the changes and show the reason when saving fails', async () => {
        hoisted.failingOperation = 'SaveScimGroupWorkspaceRoles';

        renderSection();

        await userEvent.click(await screen.findByRole('button', {name: 'Move link 2 up'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save group roles'}));

        expect(await screen.findByRole('alert')).toHaveTextContent('Workspace not found: 3');
        expect(screen.getByRole('combobox', {name: 'Group 1'})).toHaveTextContent('Sales');
        expect(screen.getByRole('button', {name: 'Save group roles'})).toBeEnabled();
    });

    it('should explain where the groups come from when there are none', async () => {
        hoisted.links = [];
        hoisted.scimGroups = [];

        renderSection();

        expect(await screen.findByText(/No groups yet/)).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Add link'})).not.toBeInTheDocument();
    });
});
