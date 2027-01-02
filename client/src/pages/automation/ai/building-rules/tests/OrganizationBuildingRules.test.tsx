import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import OrganizationBuildingRules from '../OrganizationBuildingRules';

const hoisted = vi.hoisted(() => ({
    createMutateAsync: vi.fn(),
    settingMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleSuggestionsEnabledQuery: () => ({data: {buildingRuleSuggestionsEnabled: true}}),
    useCreateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.createMutateAsync}),
    useOrganizationBuildingRuleGroupQuery: () => ({
        data: {
            organizationBuildingRuleGroup: {
                buildingRules: [{id: '1', scope: BuildingRuleScope.Organization, text: 'Use the shared connections'}],
                editable: true,
                scope: BuildingRuleScope.Organization,
            },
        },
        error: null,
        isLoading: false,
    }),
    useUpdateBuildingRuleSuggestionsEnabledMutation: () => ({isPending: false, mutate: hoisted.settingMutate}),
}));

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.createMutateAsync.mockResolvedValue({});
});

describe('OrganizationBuildingRules', () => {
    it('adds a rule for the whole organization without a workspace', async () => {
        render(<OrganizationBuildingRules />);

        const section = within(screen.getByRole('region', {name: 'Organization'}));

        expect(section.getByRole('button', {name: 'Edit rule: Use the shared connections'})).toBeVisible();

        await userEvent.type(section.getByRole('textbox', {name: 'New organization rule'}), 'Name steps in English');
        await userEvent.click(section.getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {
                projectId: undefined,
                scope: 'ORGANIZATION',
                text: 'Name steps in English',
                workspaceId: undefined,
            },
        });
    });

    it('turns the suggestions off', async () => {
        render(<OrganizationBuildingRules />);

        await userEvent.click(screen.getByRole('switch', {name: /Suggest rules in chats/}));

        expect(hoisted.settingMutate).toHaveBeenCalledWith({enabled: false});
    });
});
