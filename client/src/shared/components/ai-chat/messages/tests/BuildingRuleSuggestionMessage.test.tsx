import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BuildingRuleSuggestionMessage, {
    BuildingRuleSuggestionDataI,
} from '@/shared/components/ai-chat/messages/BuildingRuleSuggestionMessage';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {DataMessagePartProps} from '@assistant-ui/react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    groups: [] as Array<Record<string, unknown>>,
    groupsQuery: vi.fn(),
    isError: false,
    isSuccess: false,
    mutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleGroupsQuery: (variables: unknown) => {
        hoisted.groupsQuery(variables);

        return {data: hoisted.isError ? undefined : {buildingRuleGroups: hoisted.groups}, isError: hoisted.isError};
    },
    useCreateBuildingRuleMutation: () => ({isPending: false, isSuccess: hoisted.isSuccess, mutate: hoisted.mutate}),
}));

const DATA: BuildingRuleSuggestionDataI = {
    kind: 'building-rule-suggestion',
    projectId: 5,
    scope: 'WORKSPACE',
    text: 'Post errors to #alerts',
};

const getGroup = (scope: BuildingRuleScope, editable: boolean, texts: string[] = []) => ({
    buildingRules: texts.map((text, index) => ({id: String(index), scope, text})),
    editable,
    scope,
});

const renderSuggestion = (data = DATA) =>
    render(
        <MemoryRouter>
            <BuildingRuleSuggestionMessage {...({data} as DataMessagePartProps<BuildingRuleSuggestionDataI>)} />
        </MemoryRouter>
    );

beforeEach(() => {
    vi.clearAllMocks();

    hoisted.isError = false;
    hoisted.isSuccess = false;
    hoisted.groups = [
        getGroup(BuildingRuleScope.User, true),
        getGroup(BuildingRuleScope.Project, true),
        getGroup(BuildingRuleScope.Workspace, true),
        getGroup(BuildingRuleScope.Organization, false),
    ];

    useWorkspaceStore.setState({currentWorkspaceId: 7});
});

describe('BuildingRuleSuggestionMessage', () => {
    it('saves the edited rule for the suggested owner', async () => {
        renderSuggestion();

        const textbox = screen.getByRole('textbox', {name: 'Rule'});

        await userEvent.clear(textbox);
        await userEvent.type(textbox, 'Post errors to #ops');
        await userEvent.click(screen.getByRole('button', {name: 'Save rule'}));

        expect(hoisted.groupsQuery).toHaveBeenCalledWith({projectId: '5', workspaceId: '7'});
        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'WORKSPACE', text: 'Post errors to #ops', workspaceId: '7'},
        });
    });

    it('falls back to a personal rule when the user may not change the suggested owner', async () => {
        hoisted.groups = [getGroup(BuildingRuleScope.User, true), getGroup(BuildingRuleScope.Workspace, false)];

        renderSuggestion();

        expect(screen.queryByRole('combobox')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save rule'}));

        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Post errors to #alerts', workspaceId: undefined},
        });
    });

    it('shows the rule as saved when it already exists', () => {
        hoisted.groups = [getGroup(BuildingRuleScope.User, true, ['Post  errors to #alerts'])];

        renderSuggestion();

        expect(screen.getByText(/Rule saved/)).toBeVisible();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it('saves nothing when the suggestion is dismissed', async () => {
        renderSuggestion();

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        expect(screen.getByText('Rule not saved.')).toBeVisible();
        expect(hoisted.mutate).not.toHaveBeenCalled();
    });

    it('points to the settings when the rules could not be loaded', () => {
        hoisted.isError = true;

        renderSuggestion();

        expect(screen.getByRole('button', {name: 'Save rule'})).toBeDisabled();
        expect(screen.getByRole('link', {name: 'Building rules'})).toHaveAttribute(
            'href',
            '/automation/settings/ai/agents/building-rules'
        );
    });

    it('is registered for the chat', () => {
        expect(aiChatDataComponents['building-rule-suggestion']).toBeDefined();
    });
});
