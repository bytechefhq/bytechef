import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import BuildingRules from '../BuildingRules';

const hoisted = vi.hoisted(() => ({
    createMutateAsync: vi.fn(),
    groups: [] as Array<Record<string, unknown>>,
    tenantAdmin: false,
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => hoisted.tenantAdmin}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({data: [{id: 5, name: 'Invoices'}]}),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleGroupsQuery: () => ({data: {buildingRuleGroups: hoisted.groups}, error: null, isLoading: false}),
    useCreateBuildingRuleMutation: () => ({isPending: false, mutateAsync: hoisted.createMutateAsync}),
}));

const getGroup = (scope: BuildingRuleScope, editable: boolean, texts: string[] = []) => ({
    buildingRules: texts.map((text, index) => ({id: `${scope}-${index}`, scope, text})),
    editable,
    scope,
});

const renderPage = () =>
    render(
        <MemoryRouter>
            <BuildingRules />
        </MemoryRouter>
    );

const getSection = (name: string) => within(screen.getByRole('region', {name}));

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.createMutateAsync.mockResolvedValue({});

    hoisted.tenantAdmin = false;
    hoisted.groups = [
        getGroup(BuildingRuleScope.User, true, ['Name steps in English']),
        getGroup(BuildingRuleScope.Workspace, false, ['Post errors to #alerts']),
        getGroup(BuildingRuleScope.Organization, false),
    ];

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

describe('BuildingRules', () => {
    it('shows a member the workspace and organization rules without a way to change them', () => {
        renderPage();

        expect(getSection('Workspace').getByText('Post errors to #alerts')).toBeVisible();
        expect(getSection('Workspace').queryByRole('button')).not.toBeInTheDocument();
        expect(getSection('Workspace').queryByRole('textbox')).not.toBeInTheDocument();
        expect(getSection('Organization').getByText('No rules yet.')).toBeVisible();
        expect(getSection('Organization').queryByRole('link')).not.toBeInTheDocument();
    });

    it('lets a workspace admin add a rule for the current workspace', async () => {
        hoisted.groups = [getGroup(BuildingRuleScope.Workspace, true)];

        renderPage();

        await userEvent.type(getSection('Workspace').getByRole('textbox'), 'Add an error handler');
        await userEvent.click(getSection('Workspace').getByRole('button', {name: 'Add rule'}));

        expect(hoisted.createMutateAsync).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'WORKSPACE', text: 'Add an error handler', workspaceId: '7'},
        });
    });

    it('links to the account page for the personal rules instead of listing them', () => {
        renderPage();

        expect(screen.queryByText('Name steps in English')).not.toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'your account'})).toHaveAttribute(
            'href',
            '/automation/account/building-rules'
        );
    });

    it('sends an organization admin to the organization settings to change those rules', () => {
        hoisted.tenantAdmin = true;
        hoisted.groups = [getGroup(BuildingRuleScope.Organization, true, ['Use the shared connections'])];

        renderPage();

        const section = getSection('Organization');

        expect(section.getByText('Use the shared connections')).toBeVisible();
        expect(section.queryByRole('button')).not.toBeInTheDocument();
        expect(section.queryByRole('textbox')).not.toBeInTheDocument();
        expect(section.getByRole('link')).toHaveAttribute('href', '/settings/ai/agents/building-rules');
    });
});
