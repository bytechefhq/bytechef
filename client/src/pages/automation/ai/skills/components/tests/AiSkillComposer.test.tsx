import useAiSkills from '@/pages/automation/ai/skills/hooks/useAiSkills';
import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {act, createTestQueryClientWrapper, render, resetAll, screen, waitFor} from '@/shared/util/test-utils';
import {ThreadMessageLike} from '@assistant-ui/react';
import {MemoryRouter, Route, Routes, useParams} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillComposer from '../AiSkillComposer';

vi.mock('@/pages/automation/ai/skills/utils/invalidateSkillQueries', () => ({default: vi.fn()}));

vi.mock('@/shared/components/copilot/CopilotPanelImpl', () => ({
    CopilotPanelContent: ({
        onClose,
        source,
        suggestions,
    }: {
        onClose?: () => void;
        source?: string;
        suggestions?: {title: string}[];
    }) => (
        <div data-source={source} data-testid="composer-conversation">
            {suggestions?.map((suggestion) => (
                <span key={suggestion.title}>{suggestion.title}</span>
            ))}

            <button onClick={onClose} type="button">
                Close composer
            </button>
        </div>
    ),
}));

const LIST_PATH = '/settings/ai/skills';

const SIDEBAR_MESSAGES: ThreadMessageLike[] = [{content: 'Explain my workflow', id: 'sidebar-1', role: 'user'}];

const SIDEBAR_CONTEXT = {mode: MODE.ASK, parameters: {}, source: Source.WORKFLOW_EDITOR};

const ComposerPage = () => {
    useAiSkills();

    return <AiSkillComposer />;
};

const SkillDetailStub = () => {
    const {skillId} = useParams<{skillId: string}>();

    return <div data-testid="skill-detail">{skillId}</div>;
};

const renderComposerRoute = () => {
    const QueryClientWrapper = createTestQueryClientWrapper();

    return render(
        <QueryClientWrapper>
            <MemoryRouter initialEntries={[`${LIST_PATH}/new`]}>
                <Routes>
                    <Route element={<ComposerPage />} path={`${LIST_PATH}/new`} />

                    <Route element={<SkillDetailStub />} path={`${LIST_PATH}/:skillId`} />

                    <Route element={<div data-testid="skills-list" />} path={LIST_PATH} />
                </Routes>
            </MemoryRouter>
        </QueryClientWrapper>
    );
};

const waitForComposerConversation = async () => {
    await waitFor(() => expect(screen.getByTestId('composer-conversation')).toBeInTheDocument(), {
        interval: 5,
        timeout: 5000,
    });
};

describe('AiSkillComposer', () => {
    beforeEach(() => {
        useAiSkillsStore.setState({composerCreatedSkillId: null, selectedSkillId: null, skillsView: 'list'});

        useCopilotPanelStore.setState({copilotPanelOpen: false});

        useCopilotStore.setState({
            composerPlaceholder: undefined,
            context: SIDEBAR_CONTEXT,
            conversationId: 'sidebar-conversation',
            conversationStack: [],
            globalPanelConversationToken: null,
            keepConversationOnNavigation: false,
            messages: SIDEBAR_MESSAGES,
        });

        useCopilotPostTurnRegistry.setState({callbacks: {}});
        useCopilotToolResultHandlerRegistry.setState({handlers: {}});
    });

    afterEach(() => {
        resetAll();
    });

    it('opens an inline Skills Copilot conversation in build mode', async () => {
        renderComposerRoute();

        await waitForComposerConversation();

        const {composerPlaceholder, context, conversationId, conversationStack, messages} = useCopilotStore.getState();

        expect(screen.getByTestId('composer-conversation')).toHaveAttribute('data-source', Source.SKILLS);
        expect(screen.getByText('Summarize support tickets')).toBeInTheDocument();
        expect(context).toEqual({mode: MODE.BUILD, parameters: {intent: 'createSkill'}, source: Source.SKILLS});
        expect(composerPlaceholder).toBe('Describe the skill you want to create...');
        expect(conversationId).not.toBe('sidebar-conversation');
        expect(messages).toEqual([]);
        expect(conversationStack).toHaveLength(1);
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
    });

    it('opens the created skill once the turn that created it ends', async () => {
        renderComposerRoute();

        await waitForComposerConversation();

        act(() => {
            useCopilotToolResultHandlerRegistry.getState().runFor('createAiSkill', JSON.stringify({id: 1060}));
        });

        expect(screen.getByTestId('composer-conversation')).toBeInTheDocument();

        act(() => {
            useCopilotPostTurnRegistry.getState().runFor(Source.SKILLS);
        });

        expect(screen.getByTestId('skill-detail')).toHaveTextContent('1060');
        expect(screen.queryByTestId('composer-conversation')).not.toBeInTheDocument();
        expect(useAiSkillsStore.getState().composerCreatedSkillId).toBeNull();
    });

    it('stays in the conversation after a turn that created no skill', async () => {
        renderComposerRoute();

        await waitForComposerConversation();

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor('createAiSkill', JSON.stringify({error: 'A skill with this name already exists'}));
            useCopilotPostTurnRegistry.getState().runFor(Source.SKILLS);
        });

        expect(screen.getByTestId('composer-conversation')).toBeInTheDocument();
    });

    it('leaves the sidebar conversation and panel untouched after the skill opens', async () => {
        renderComposerRoute();

        await waitForComposerConversation();

        act(() => {
            useCopilotToolResultHandlerRegistry.getState().runFor('createAiSkill', JSON.stringify({id: 1060}));
            useCopilotPostTurnRegistry.getState().runFor(Source.SKILLS);
        });

        const {context, conversationId, conversationStack, keepConversationOnNavigation, messages} =
            useCopilotStore.getState();

        expect(context).toEqual(SIDEBAR_CONTEXT);
        expect(conversationId).toBe('sidebar-conversation');
        expect(messages).toEqual(SIDEBAR_MESSAGES);
        expect(conversationStack).toHaveLength(0);
        expect(keepConversationOnNavigation).toBe(false);
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
    });

    it('returns to the skills list and restores the sidebar conversation when closed', async () => {
        renderComposerRoute();

        await waitForComposerConversation();

        act(() => screen.getByText('Close composer').click());

        expect(screen.getByTestId('skills-list')).toBeInTheDocument();
        expect(useCopilotStore.getState().messages).toEqual(SIDEBAR_MESSAGES);
        expect(useCopilotStore.getState().context).toEqual(SIDEBAR_CONTEXT);
    });
});
