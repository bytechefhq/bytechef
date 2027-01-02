import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import BuildingRules, {BuildingRulesLevelType} from '../BuildingRules';

const hoisted = vi.hoisted(() => ({
    createMutateAsync: vi.fn(),
    owners: [] as Array<Record<string, unknown>>,
    rules: [] as Array<Record<string, unknown>>,
    settingMutate: vi.fn(),
    tenantAdmin: false,
    updateMutateAsync: vi.fn(),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleOwnersQuery: () => ({data: {buildingRuleOwners: hoisted.owners}, error: null, isLoading: false}),
    useBuildingRuleSuggestionsEnabledQuery: () => ({data: {buildingRuleSuggestionsEnabled: true}}),
    useBuildingRulesQuery: () => ({data: {buildingRules: hoisted.rules}, error: null, isLoading: false}),
    useCreateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.createMutateAsync}),
    useUpdateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.updateMutateAsync}),
    useUpdateBuildingRuleSuggestionsEnabledMutation: () => ({isPending: false, mutate: hoisted.settingMutate}),
}));

const FINANCE = {workspaceId: '2', workspaceName: 'Finance'};
const MARKETING = {workspaceId: '1', workspaceName: 'Marketing'};

const ORGANIZATION_OWNER = {scope: BuildingRuleScope.Organization};
const PROJECT_OWNER = {...FINANCE, projectId: '5', projectName: 'Invoices', scope: BuildingRuleScope.Project};
const USER_OWNER = {scope: BuildingRuleScope.User};
const WORKSPACE_OWNER = {...MARKETING, scope: BuildingRuleScope.Workspace};

const getRules = (editable: boolean) => [
    {...ORGANIZATION_OWNER, editable, id: '1', text: 'Use the shared connections'},
    {...WORKSPACE_OWNER, editable, id: '2', text: 'Post errors to #alerts'},
    {...PROJECT_OWNER, editable, id: '3', text: 'Amounts are in EUR'},
    {...USER_OWNER, editable: true, id: '4', text: 'Name steps in English'},
];

const renderRules = (level: BuildingRulesLevelType = 'organization') =>
    render(
        <MemoryRouter>
            <BuildingRules level={level} />
        </MemoryRouter>
    );

const getTexts = () => screen.getAllByRole('listitem').map((listItem) => listItem.querySelector('span')?.textContent);

const selectScope = async (name: string) => {
    await userEvent.click(screen.getAllByRole('combobox', {name: 'Scope'}).at(-1)!);
    await userEvent.click(screen.getByRole('option', {name}));
};

const selectFilter = async (filter: string, name: string) => {
    await userEvent.click(screen.getByRole('combobox', {name: filter}));
    await userEvent.click(screen.getByRole('option', {name}));
};

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.scrollIntoView = vi.fn();
});

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.createMutateAsync.mockResolvedValue({});
    hoisted.updateMutateAsync.mockResolvedValue({});

    hoisted.owners = [USER_OWNER, WORKSPACE_OWNER, PROJECT_OWNER, ORGANIZATION_OWNER];
    hoisted.rules = getRules(true);
    hoisted.tenantAdmin = true;

    useWorkspaceStore.setState({currentWorkspaceId: 2});
});

describe('BuildingRules', () => {
    it('lists the rules of every level with their scope', () => {
        renderRules();

        expect(getTexts()).toEqual([
            'Use the shared connections',
            'Post errors to #alerts',
            'Amounts are in EUR',
            'Name steps in English',
        ]);

        const list = within(screen.getByRole('list'));

        expect(list.getByText('Organization')).toBeVisible();
        expect(list.getByText('Workspace: Marketing')).toBeVisible();
        expect(list.getByText('Project: Invoices (Finance)')).toBeVisible();
        expect(list.getByText('Only me')).toBeVisible();
        expect(screen.getByText('4 rules')).toBeVisible();
    });

    it('lets a member change only the rules they have rights to', () => {
        hoisted.owners = [USER_OWNER];
        hoisted.rules = getRules(false);
        hoisted.tenantAdmin = false;

        renderRules();

        expect(screen.getAllByText('Read only')).toHaveLength(3);
        expect(screen.getAllByRole('button', {name: /^Edit rule/})).toHaveLength(1);
        expect(screen.getByRole('button', {name: 'Edit rule: Name steps in English'})).toBeVisible();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
    });

    it('filters by scope', async () => {
        renderRules();

        await selectFilter('Filter by scope', 'Project');

        expect(getTexts()).toEqual(['Amounts are in EUR']);
        expect(screen.getByText('1 rule')).toBeVisible();
    });

    it('keeps the rules that apply everywhere when it filters by workspace', async () => {
        renderRules();

        await selectFilter('Filter by workspace', 'Finance');

        expect(getTexts()).toEqual(['Use the shared connections', 'Amounts are in EUR', 'Name steps in English']);
    });

    it('has no workspace filter and names no workspace of a project when there is only one', () => {
        hoisted.owners = [USER_OWNER, PROJECT_OWNER];
        hoisted.rules = [{...PROJECT_OWNER, editable: true, id: '3', text: 'Amounts are in EUR'}];

        renderRules();

        expect(screen.queryByRole('combobox', {name: 'Filter by workspace'})).not.toBeInTheDocument();
        expect(screen.getByText('Project: Invoices')).toBeVisible();
    });

    it('adds a personal rule unless another scope is chosen', async () => {
        renderRules();

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'Explain each step');
        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Explain each step', workspaceId: undefined},
        });
    });

    it('adds a rule with the chosen scope and shows it by clearing the filters', async () => {
        renderRules();

        await selectFilter('Filter by scope', 'Personal');

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'Round the amounts');
        await selectScope('Project: Invoices (Finance)');
        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: '5', scope: 'PROJECT', text: 'Round the amounts', workspaceId: undefined},
        });
        expect(getTexts()).toHaveLength(4);
    });

    it('changes the scope of a rule', async () => {
        renderRules();

        await userEvent.click(screen.getByRole('button', {name: 'Edit rule: Amounts are in EUR'}));

        expect(screen.getAllByRole('combobox', {name: 'Scope'}).at(-1)).toHaveTextContent('Project: Invoices');

        await selectScope('Workspace: Marketing');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateMutateAsync).toHaveBeenCalledWith({
            id: '3',
            input: {projectId: undefined, scope: 'WORKSPACE', text: 'Amounts are in EUR', workspaceId: '1'},
        });
    });

    it('accepts no new rule for a full scope, but still changes the rules in it', async () => {
        hoisted.rules = Array.from({length: 20}, (_, index) => ({
            ...USER_OWNER,
            editable: true,
            id: String(index),
            text: `Rule ${index}`,
        }));

        renderRules();

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'One more');

        expect(screen.getByRole('alert')).toHaveTextContent('There are already 20 rules with this scope.');
        expect(screen.getByRole('button', {name: 'Add rule'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Edit rule: Rule 3'}));

        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('lets an organization admin turn the suggestions off', async () => {
        renderRules();

        await userEvent.click(screen.getByRole('switch', {name: /Suggest rules in chats/}));

        expect(hoisted.settingMutate).toHaveBeenCalledWith({enabled: false});
    });

    it('shows the rules of the current workspace and, read only, of the organization on the workspace level', async () => {
        renderRules('workspace');

        expect(getTexts()).toEqual(['Use the shared connections', 'Amounts are in EUR']);
        expect(screen.getAllByText('Read only')).toHaveLength(1);
        expect(screen.queryByRole('button', {name: 'Edit rule: Use the shared connections'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Edit rule: Amounts are in EUR'})).toBeVisible();
        expect(screen.getByText('Project: Invoices', {selector: 'li *'})).toBeVisible();
        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox', {name: 'Filter by workspace'})).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'See all rules'})).toHaveAttribute(
            'href',
            '/settings/ai/agents/building-rules'
        );

        await userEvent.click(screen.getByRole('combobox', {name: 'Filter by scope'}));

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
            'All scopes',
            'Project',
            'Workspace',
            'Organization',
        ]);
    });

    it('adds a workspace rule on the workspace level unless another scope is chosen', async () => {
        useWorkspaceStore.setState({currentWorkspaceId: 1});

        renderRules('workspace');

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'Explain each step');

        expect(screen.queryByText('Organization', {selector: 'button *'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'WORKSPACE', text: 'Explain each step', workspaceId: '1'},
        });
    });

    it('preselects no project when there are several', async () => {
        hoisted.owners = [PROJECT_OWNER, {...PROJECT_OWNER, projectId: '6', projectName: 'Payroll'}];

        renderRules('workspace');

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'Round the amounts');

        expect(screen.getByRole('button', {name: 'Add rule'})).toBeDisabled();

        await selectScope('Project: Payroll');

        expect(screen.getByRole('button', {name: 'Add rule'})).toBeEnabled();
    });

    it('shows and adds only personal rules on the personal level', async () => {
        renderRules('personal');

        expect(getTexts()).toEqual(['Name steps in English']);
        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();

        await userEvent.type(screen.getByRole('textbox', {name: 'New rule'}), 'Explain each step');
        await userEvent.click(screen.getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Explain each step', workspaceId: undefined},
        });
    });
});
