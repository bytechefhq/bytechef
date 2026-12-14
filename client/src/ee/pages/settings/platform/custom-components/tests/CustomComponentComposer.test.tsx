import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {act, createTestQueryClientWrapper, render, resetAll, screen, waitFor} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {MemoryRouter, Route, Routes, useParams} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import CustomComponentComposer from '../CustomComponentComposer';

vi.mock('@/shared/components/copilot/CopilotPanelImpl', () => ({
    CopilotPanelContent: ({source}: {source?: string}) => (
        <div data-source={source} data-testid="composer-conversation" />
    ),
}));

const LIST_PATH = '/settings/components/custom';

const SIDEBAR_CONTEXT = {mode: MODE.ASK, parameters: {}, source: Source.WORKFLOW_EDITOR};

const CustomComponentDetailStub = () => {
    const {id} = useParams<{id: string}>();

    return <div data-testid="custom-component-detail">{id}</div>;
};

const renderComposer = () => {
    const QueryClientWrapper = createTestQueryClientWrapper();

    return render(
        <QueryClientWrapper>
            <TooltipProvider>
                <MemoryRouter initialEntries={[`${LIST_PATH}/new`]}>
                    <Routes>
                        <Route element={<CustomComponentComposer />} path={`${LIST_PATH}/new`} />

                        <Route element={<CustomComponentDetailStub />} path={`${LIST_PATH}/:id`} />

                        <Route element={<div data-testid="custom-components-list" />} path={LIST_PATH} />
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

describe('CustomComponentComposer', () => {
    beforeEach(() => {
        setCopilotEnabled(true);

        useCopilotStore.setState({
            composerPlaceholder: undefined,
            context: SIDEBAR_CONTEXT,
            conversationId: 'sidebar-conversation',
            conversationStack: [],
            messages: [],
        });

        useCopilotPostTurnRegistry.setState({callbacks: {}});
        useCopilotToolResultHandlerRegistry.setState({handlers: {}});
    });

    afterEach(() => {
        setCopilotEnabled(false);
        resetAll();
    });

    it('opens a custom component conversation in build mode', async () => {
        renderComposer();

        await waitForComposerConversation();

        const {composerPlaceholder, context, conversationId} = useCopilotStore.getState();

        expect(screen.getByTestId('composer-conversation')).toHaveAttribute('data-source', Source.CUSTOM_COMPONENT);
        expect(context).toMatchObject({mode: MODE.BUILD, parameters: {}, source: Source.CUSTOM_COMPONENT});
        expect(composerPlaceholder).toBe('Describe the component you want to create...');
        expect(conversationId).not.toBe('sidebar-conversation');
    });

    it('opens the created component once the turn that created it ends', async () => {
        renderComposer();

        await waitForComposerConversation();

        act(() => {
            useCopilotToolResultHandlerRegistry.getState().runFor('createCustomComponent', JSON.stringify({id: 1060}));
        });

        expect(screen.getByTestId('composer-conversation')).toBeInTheDocument();

        act(() => {
            useCopilotPostTurnRegistry.getState().runFor(Source.CUSTOM_COMPONENT);
        });

        expect(screen.getByTestId('custom-component-detail')).toHaveTextContent('1060');
        expect(useCopilotStore.getState().context).toEqual(SIDEBAR_CONTEXT);
        expect(useCopilotStore.getState().conversationId).toBe('sidebar-conversation');
    });

    it('stays in the conversation after a turn that created no component', async () => {
        renderComposer();

        await waitForComposerConversation();

        act(() => {
            useCopilotToolResultHandlerRegistry
                .getState()
                .runFor('createCustomComponent', JSON.stringify({error: 'The name is already used'}));
            useCopilotPostTurnRegistry.getState().runFor(Source.CUSTOM_COMPONENT);
        });

        expect(screen.getByTestId('composer-conversation')).toBeInTheDocument();
    });

    it('returns to the custom components list', async () => {
        const user = userEvent.setup();

        renderComposer();

        await waitForComposerConversation();

        await user.click(screen.getByRole('button', {name: 'Back to custom components'}));

        expect(screen.getByTestId('custom-components-list')).toBeInTheDocument();
    });

    it('redirects to the list when Copilot is disabled', () => {
        setCopilotEnabled(false);

        renderComposer();

        expect(screen.getByTestId('custom-components-list')).toBeInTheDocument();
    });
});
