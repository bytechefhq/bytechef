import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import WorkflowTestChatPanel from '@/pages/platform/workflow-editor/components/workflow-test-chat/WorkflowTestChatPanel';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {Ref, useImperativeHandle} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    reset: vi.fn(),
}));

vi.mock('@/components/assistant-ui/thread', () => ({
    Thread: ({dataComponents}: {dataComponents?: Record<string, unknown>}) => (
        <div data-testid="thread">{Object.keys(dataComponents ?? {}).join(' ')}</div>
    ),
}));

vi.mock(
    '@/pages/platform/workflow-editor/components/workflow-test-chat/runtime-providers/WorkflowTestChatRuntimeProvider',
    () => ({
        WorkflowTestChatRuntimeProvider: ({
            children,
            ref,
        }: {
            children: React.ReactNode;
            ref?: Ref<{reset: () => void}>;
        }) => {
            useImperativeHandle(ref, () => ({reset: hoisted.reset}));

            return <div>{children}</div>;
        },
    })
);

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({
    default: () => false,
}));

const renderPanel = () =>
    render(
        <TooltipProvider>
            <WorkflowTestChatPanel />
        </TooltipProvider>
    );

beforeEach(() => {
    windowResizeObserver();

    useWorkflowTestChatStore.setState({
        conversationId: undefined,
        messages: [],
        workflowTestChatPanelOpen: true,
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('WorkflowTestChatPanel', () => {
    it('renders nothing while the panel is closed', () => {
        useWorkflowTestChatStore.setState({workflowTestChatPanelOpen: false});

        renderPanel();

        expect(screen.queryByText('Playground')).not.toBeInTheDocument();
    });

    it('clears the conversation and starts a new one when reset', async () => {
        renderPanel();

        useWorkflowTestChatStore.setState({messages: [{content: 'Hello', role: 'user'}]});

        const conversationIdBeforeReset = useWorkflowTestChatStore.getState().conversationId;

        await userEvent.click(screen.getByRole('button', {name: 'Reset the conversation'}));

        const state = useWorkflowTestChatStore.getState();

        expect(state.messages).toEqual([]);
        expect(state.conversationId).not.toBe(conversationIdBeforeReset);
    });

    it('stops a paused run before it clears the conversation', async () => {
        renderPanel();

        useWorkflowTestChatStore.setState({messages: [{content: 'Hello', role: 'user'}]});

        const messageCounts: number[] = [];

        hoisted.reset.mockImplementationOnce(() => {
            messageCounts.push(useWorkflowTestChatStore.getState().messages.length);
        });

        await userEvent.click(screen.getByRole('button', {name: 'Reset the conversation'}));

        expect(messageCounts).toEqual([1]);
        expect(useWorkflowTestChatStore.getState().messages).toEqual([]);
    });

    it('gives the thread the renderer of the approval card', () => {
        renderPanel();

        expect(screen.getByTestId('thread')).toHaveTextContent('approval-request');
    });

    it('closes the panel', async () => {
        renderPanel();

        await userEvent.click(screen.getByRole('button', {name: 'Close the playground panel'}));

        expect(useWorkflowTestChatStore.getState().workflowTestChatPanelOpen).toBe(false);
    });
});
