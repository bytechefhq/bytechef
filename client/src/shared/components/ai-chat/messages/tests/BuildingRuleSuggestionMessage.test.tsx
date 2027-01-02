import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BuildingRuleSuggestionMessage, {
    BuildingRuleSuggestionDataI,
} from '@/shared/components/ai-chat/messages/BuildingRuleSuggestionMessage';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import {useBuildingRuleSuggestionStore} from '@/shared/components/ai-chat/stores/useBuildingRuleSuggestionStore';
import {BuildingRuleScope} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {DataMessagePartProps} from '@assistant-ui/react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    groups: [] as Array<Record<string, unknown>>,
    groupsQuery: vi.fn(),
    isError: false,
    isProjectError: false,
    isSaveError: false,
    mutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useBuildingRuleGroupsQuery: (variables: {projectId?: string}, {enabled}: {enabled: boolean}) => {
        if (!enabled) {
            return {data: undefined, isError: false};
        }

        hoisted.groupsQuery(variables);

        const isError = hoisted.isError || (hoisted.isProjectError && variables.projectId !== undefined);

        return {data: isError ? undefined : {buildingRuleGroups: hoisted.groups}, isError};
    },
    useCreateBuildingRuleMutation: ({onSuccess}: {onSuccess: () => void}) => ({
        isError: hoisted.isSaveError,
        isPending: false,
        mutate: (variables: unknown) => {
            hoisted.mutate(variables);

            onSuccess();
        },
    }),
}));

const DATA: BuildingRuleSuggestionDataI = {
    kind: 'building-rule-suggestion',
    projectId: 5,
    scope: 'WORKSPACE',
    suggestionId: 'suggestion-1',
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
    hoisted.isProjectError = false;
    hoisted.isSaveError = false;
    hoisted.groups = [
        getGroup(BuildingRuleScope.User, true),
        getGroup(BuildingRuleScope.Project, true),
        getGroup(BuildingRuleScope.Workspace, true),
        getGroup(BuildingRuleScope.Organization, false),
    ];

    useBuildingRuleSuggestionStore.setState({outcomes: {}});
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

    it('explains that the chosen owner has no room for another rule', async () => {
        hoisted.groups = [
            getGroup(BuildingRuleScope.User, true),
            getGroup(
                BuildingRuleScope.Workspace,
                true,
                Array.from({length: 20}, (_, index) => `Rule ${index}`)
            ),
        ];

        renderSuggestion();

        expect(screen.getByText(/There are already 20 rules here/)).toBeVisible();
        expect(screen.getByRole('button', {name: 'Save rule'})).toBeDisabled();

        window.HTMLElement.prototype.hasPointerCapture = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();

        await userEvent.click(screen.getByRole('combobox', {name: 'Applies to'}));
        await userEvent.click(screen.getByRole('option', {name: 'Only me'}));

        expect(screen.queryByText(/There are already 20 rules here/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save rule'})).toBeEnabled();
    });

    it('drops the chosen project when its rules can no longer be loaded', async () => {
        window.HTMLElement.prototype.hasPointerCapture = vi.fn();
        window.HTMLElement.prototype.scrollIntoView = vi.fn();

        renderSuggestion();

        await userEvent.click(screen.getByRole('combobox', {name: 'Applies to'}));
        await userEvent.click(screen.getByRole('option', {name: 'Everybody in this project'}));

        hoisted.isProjectError = true;
        hoisted.groups = [getGroup(BuildingRuleScope.User, true)];

        await userEvent.type(screen.getByRole('textbox', {name: 'Rule'}), '!');
        await userEvent.click(screen.getByRole('button', {name: 'Save rule'}));

        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Post errors to #alerts!', workspaceId: undefined},
        });
    });

    it('says when the rule could not be saved', () => {
        hoisted.isSaveError = true;

        renderSuggestion();

        expect(screen.getByRole('alert')).toHaveTextContent('The rule could not be saved. Try again.');
        expect(screen.getByRole('button', {name: 'Save rule'})).toBeEnabled();
    });

    it('shows the rule as saved when it already exists', () => {
        hoisted.groups = [getGroup(BuildingRuleScope.Workspace, true, ['Post  errors to #alerts'])];

        renderSuggestion();

        expect(screen.getByText(/Rule saved/)).toBeVisible();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it.each([
        [BuildingRuleScope.User, '/automation/account/building-rules'],
        [BuildingRuleScope.Workspace, '/automation/settings/ai/agents/building-rules'],
        [BuildingRuleScope.Organization, '/settings/ai/agents/building-rules'],
    ])('links a saved rule of %s to the page that holds it', (scope, path) => {
        hoisted.groups = [getGroup(scope, true, ['Post errors to #alerts'])];

        renderSuggestion({...DATA, scope});

        expect(screen.getByRole('link', {name: 'Building rules'})).toHaveAttribute('href', path);
    });

    it('still offers the rule when only another owner has it', () => {
        hoisted.groups = [
            getGroup(BuildingRuleScope.User, true, ['Post errors to #alerts']),
            getGroup(BuildingRuleScope.Workspace, true),
        ];

        renderSuggestion();

        expect(screen.getByRole('button', {name: 'Save rule'})).toBeEnabled();
    });

    it('remembers a rule that was edited before it was saved', async () => {
        const {unmount} = renderSuggestion();

        await userEvent.type(screen.getByRole('textbox', {name: 'Rule'}), ' and #ops');
        await userEvent.click(screen.getByRole('button', {name: 'Save rule'}));

        unmount();

        renderSuggestion();

        expect(screen.getByText('Rule saved.')).toBeVisible();
    });

    it('remembers a dismissed suggestion, but offers the next one', async () => {
        const {unmount} = renderSuggestion();

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        unmount();

        const {unmount: unmountAgain} = renderSuggestion();

        expect(screen.getByText('Rule not saved.')).toBeVisible();

        unmountAgain();

        renderSuggestion({...DATA, suggestionId: 'suggestion-2'});

        expect(screen.getByRole('button', {name: 'Save rule'})).toBeEnabled();
    });

    it('can still save the rule when the suggested project cannot be used', async () => {
        hoisted.isProjectError = true;
        hoisted.groups = [getGroup(BuildingRuleScope.User, true)];

        renderSuggestion({...DATA, scope: 'PROJECT'});

        await userEvent.click(screen.getByRole('button', {name: 'Save rule'}));

        expect(hoisted.groupsQuery).toHaveBeenCalledWith({workspaceId: '7'});
        expect(hoisted.mutate).toHaveBeenCalledWith({
            input: {projectId: undefined, scope: 'USER', text: 'Post errors to #alerts', workspaceId: undefined},
        });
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
            '/automation/account/building-rules'
        );
    });

    it('is registered for the chat', () => {
        expect(aiChatDataComponents['building-rule-suggestion']).toBeDefined();
    });
});
