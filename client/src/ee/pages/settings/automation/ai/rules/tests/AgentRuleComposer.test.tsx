import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {
    act,
    createTestQueryClientWrapper,
    render,
    resetAll,
    screen,
    userEvent,
    waitFor,
} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentRuleComposer from '../AgentRuleComposer';
import {AGENT_RULES_PATHS, type AgentRulesLevelType} from '../utils/agentRulesLevel';

vi.mock('@/shared/components/copilot/CopilotPanelImpl', () => ({
    CopilotPanelContent: ({source}: {source?: string}) => (
        <div data-source={source} data-testid="composer-conversation" />
    ),
}));

const renderComposer = (level: AgentRulesLevelType) => {
    const QueryClientWrapper = createTestQueryClientWrapper();
    const listPath = AGENT_RULES_PATHS[level];

    return render(
        <QueryClientWrapper>
            <TooltipProvider>
                <MemoryRouter initialEntries={[`${listPath}/new`]}>
                    <Routes>
                        <Route element={<AgentRuleComposer level={level} />} path={`${listPath}/new`} />

                        <Route element={<div data-testid="agent-rules-list" />} path={listPath} />
                    </Routes>
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientWrapper>
    );
};

const setCopilotEnabled = (enabled: boolean) => {
    applicationInfoStore.setState((state) => ({
        ai: {...state.ai, copilot: {...state.ai.copilot, enabled}},
    }));
};

const waitForComposerConversation = async () => {
    await waitFor(() => expect(screen.getByTestId('composer-conversation')).toBeInTheDocument(), {
        interval: 5,
        timeout: 5000,
    });
};

const finishTurn = (toolResult: unknown) => {
    act(() => {
        useCopilotToolResultHandlerRegistry.getState().runFor('createComponentRule', JSON.stringify(toolResult));
        useCopilotPostTurnRegistry.getState().runFor(Source.COMPONENT_RULE);
    });
};

describe('AgentRuleComposer', () => {
    beforeEach(() => {
        setCopilotEnabled(true);

        useWorkspaceStore.setState({currentWorkspaceId: 2});
        useCopilotPostTurnRegistry.setState({callbacks: {}});
        useCopilotToolResultHandlerRegistry.setState({handlers: {}});
    });

    afterEach(() => {
        setCopilotEnabled(false);
        resetAll();
    });

    it.each([
        ['organization' as const, 'ORGANIZATION'],
        ['workspace' as const, 'WORKSPACE'],
    ])('starts a build conversation for the rules of the %s level', async (level, ruleLevel) => {
        renderComposer(level);

        await waitForComposerConversation();

        expect(useCopilotStore.getState().context).toEqual({
            mode: MODE.BUILD,
            parameters: {ruleLevel},
            source: Source.COMPONENT_RULE,
        });
    });

    it('keeps the level and the build mode after the messages are cleaned', async () => {
        renderComposer('organization');

        await waitForComposerConversation();

        await userEvent.click(screen.getByRole('button', {name: 'Clean messages'}));

        expect(useCopilotStore.getState().context).toMatchObject({
            mode: MODE.BUILD,
            parameters: {ruleLevel: 'ORGANIZATION'},
        });
    });

    it('returns to the rules once the turn that created a rule ends', async () => {
        renderComposer('organization');

        await waitForComposerConversation();

        finishTurn({appliesTo: 'EVERY_WORKSPACE', componentRuleId: 1060});

        expect(screen.getByTestId('agent-rules-list')).toBeInTheDocument();
    });

    it('stays in the conversation after a turn that created no rule', async () => {
        renderComposer('workspace');

        await waitForComposerConversation();

        finishTurn({error: 'condition is required'});

        expect(screen.getByTestId('composer-conversation')).toBeInTheDocument();
    });

    it('waits for the workspace before starting a conversation about its rules', () => {
        useWorkspaceStore.setState({currentWorkspaceId: undefined});

        renderComposer('workspace');

        expect(screen.queryByTestId('composer-conversation')).not.toBeInTheDocument();
    });

    it('redirects to the rules when Copilot is disabled', () => {
        setCopilotEnabled(false);

        renderComposer('workspace');

        expect(screen.getByTestId('agent-rules-list')).toBeInTheDocument();
    });
});
