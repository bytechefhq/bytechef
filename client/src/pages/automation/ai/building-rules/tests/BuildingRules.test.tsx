import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import BuildingRules from '../BuildingRules';

const hoisted = vi.hoisted(() => ({
    createMutateAsync: vi.fn(),
    deleteMutate: vi.fn(),
    groups: [] as Array<Record<string, unknown>>,
    settingMutate: vi.fn(),
    tenantAdmin: false,
    updateMutateAsync: vi.fn(),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: [{id: 5, name: 'Invoices'}]}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleGroupsQuery: () => ({data: {buildingRuleGroups: hoisted.groups}, error: null, isLoading: false}),
    useBuildingRuleSuggestionsEnabledQuery: () => ({data: {buildingRuleSuggestionsEnabled: true}}),
    useCreateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.createMutateAsync}),
    useDeleteBuildingRuleMutation: () => ({isPending: false, mutate: hoisted.deleteMutate}),
    useUpdateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.updateMutateAsync}),
    useUpdateBuildingRuleSuggestionsEnabledMutation: () => ({isPending: false, mutate: hoisted.settingMutate}),
}));

const getGroup = (scope: BuildingRuleScope, editable: boolean, texts: string[] = []) => ({
    buildingRules: texts.map((text, index) => ({id: `${scope}-${index}`, scope, text})),
    editable,
    scope,
});

const getSection = (name: string) => within(screen.getByRole('region', {name}));

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.createMutateAsync.mockResolvedValue({});
    hoisted.updateMutateAsync.mockResolvedValue({});

    hoisted.tenantAdmin = false;
    hoisted.groups = [
        getGroup(BuildingRuleScope.User, true, ['Name steps in English']),
        getGroup(BuildingRuleScope.Workspace, false, ['Post errors to #alerts']),
        getGroup(BuildingRuleScope.Organization, false),
    ];

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

describe('BuildingRules', () => {
    it('lets a member change only the rules the server marks as editable', () => {
        render(<BuildingRules />);

        expect(getSection('Personal').getByRole('button', {name: 'Edit rule: Name steps in English'})).toBeVisible();
        expect(getSection('Workspace').getByText('Post errors to #alerts')).toBeVisible();
        expect(getSection('Workspace').queryByRole('button')).not.toBeInTheDocument();
        expect(getSection('Workspace').queryByRole('textbox')).not.toBeInTheDocument();
        expect(getSection('Organization').getByText('No rules yet.')).toBeVisible();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
    });

    it('adds a trimmed personal rule and clears the field', async () => {
        render(<BuildingRules />);

        const textbox = getSection('Personal').getByRole('textbox', {name: 'New personal rule'});

        await userEvent.type(textbox, '  Add an error handler ');
        await userEvent.click(getSection('Personal').getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Add an error handler', workspaceId: undefined},
        });

        await waitFor(() => expect(textbox).toHaveValue(''));
    });

    it('keeps the typed rule when it could not be saved', async () => {
        hoisted.createMutateAsync.mockRejectedValue(new Error('failed'));

        render(<BuildingRules />);

        const textbox = getSection('Personal').getByRole('textbox', {name: 'New personal rule'});

        await userEvent.type(textbox, 'Add an error handler');
        await userEvent.click(getSection('Personal').getByRole('button', {name: 'Add rule'}));

        expect(textbox).toHaveValue('Add an error handler');
    });

    it('edits a rule in place', async () => {
        render(<BuildingRules />);

        await userEvent.click(screen.getByRole('button', {name: 'Edit rule: Name steps in English'}));

        const textbox = screen.getByRole('textbox', {name: 'Rule'});

        await userEvent.clear(textbox);
        await userEvent.type(textbox, 'Name steps in German');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateMutateAsync).toHaveBeenCalledWith({id: 'USER-0', text: 'Name steps in German'});
    });

    it('asks before it deletes a rule', async () => {
        render(<BuildingRules />);

        await userEvent.click(screen.getByRole('button', {name: 'Delete rule: Name steps in English'}));

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();

        await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: 'USER-0'}, expect.anything());
    });

    it('stops offering new rules once an owner has the most it may have', () => {
        hoisted.groups = [
            getGroup(
                BuildingRuleScope.User,
                true,
                Array.from({length: 20}, (_, index) => `Rule ${index}`)
            ),
        ];

        render(<BuildingRules />);

        expect(getSection('Personal').queryByRole('textbox')).not.toBeInTheDocument();
        expect(getSection('Personal').getByText(/at most 20 rules/)).toBeVisible();
    });

    it('lets an organization admin turn the suggestions off', async () => {
        hoisted.tenantAdmin = true;

        render(<BuildingRules />);

        await userEvent.click(screen.getByRole('switch', {name: /Suggest rules in chats/}));

        expect(hoisted.settingMutate).toHaveBeenCalledWith({enabled: false});
    });
});
