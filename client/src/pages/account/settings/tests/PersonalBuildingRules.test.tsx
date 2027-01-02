import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent, waitFor, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import PersonalBuildingRules from '../PersonalBuildingRules';

const hoisted = vi.hoisted(() => ({
    createMutateAsync: vi.fn(),
    deleteMutate: vi.fn(),
    group: {} as Record<string, unknown>,
    updateMutateAsync: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useCreateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.createMutateAsync}),
    useDeleteBuildingRuleMutation: () => ({isPending: false, mutate: hoisted.deleteMutate}),
    useUpdateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.updateMutateAsync}),
    useUserBuildingRuleGroupQuery: () => ({
        data: {userBuildingRuleGroup: hoisted.group},
        error: null,
        isLoading: false,
    }),
}));

const getGroup = (texts: string[]) => ({
    buildingRules: texts.map((text, index) => ({id: `USER-${index}`, scope: BuildingRuleScope.User, text})),
    editable: true,
    scope: BuildingRuleScope.User,
});

const getSection = (name: string) => within(screen.getByRole('region', {name}));

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.createMutateAsync.mockResolvedValue({});
    hoisted.updateMutateAsync.mockResolvedValue({});

    hoisted.group = getGroup(['Name steps in English']);
});

describe('PersonalBuildingRules', () => {
    it('adds a trimmed personal rule and clears the field', async () => {
        render(<PersonalBuildingRules />);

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

        render(<PersonalBuildingRules />);

        const textbox = getSection('Personal').getByRole('textbox', {name: 'New personal rule'});

        await userEvent.type(textbox, 'Add an error handler');
        await userEvent.click(getSection('Personal').getByRole('button', {name: 'Add rule'}));

        expect(textbox).toHaveValue('Add an error handler');
    });

    it('edits a rule in place', async () => {
        render(<PersonalBuildingRules />);

        await userEvent.click(screen.getByRole('button', {name: 'Edit rule: Name steps in English'}));

        const textbox = screen.getByRole('textbox', {name: 'Rule'});

        await userEvent.clear(textbox);
        await userEvent.type(textbox, 'Name steps in German');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateMutateAsync).toHaveBeenCalledWith({id: 'USER-0', text: 'Name steps in German'});
    });

    it('asks before it deletes a rule', async () => {
        render(<PersonalBuildingRules />);

        await userEvent.click(screen.getByRole('button', {name: 'Delete rule: Name steps in English'}));

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();

        await userEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledWith({id: 'USER-0'}, expect.anything());
    });

    it('stops offering new rules once an owner has the most it may have', () => {
        hoisted.group = getGroup(Array.from({length: 20}, (_, index) => `Rule ${index}`));

        render(<PersonalBuildingRules />);

        expect(getSection('Personal').queryByRole('textbox')).not.toBeInTheDocument();
        expect(getSection('Personal').getByText(/at most 20 rules/)).toBeVisible();
    });
});
