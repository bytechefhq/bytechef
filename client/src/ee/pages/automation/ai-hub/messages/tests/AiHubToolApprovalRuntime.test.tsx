import {projectToolApprovalParts} from '@/ee/pages/automation/ai-hub/chats/toolApprovalToolCallPart';
import {AiHubToolCallFallback} from '@/ee/pages/automation/ai-hub/messages/AiHubToolCallRenderer';
import {
    AssistantRuntimeProvider,
    MessagePrimitive,
    type RespondToToolApprovalOptions,
    ThreadMessageLike,
    ThreadPrimitive,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

const approvalMessages = (resolvedStatus?: string): ThreadMessageLike[] =>
    projectToolApprovalParts([
        {content: 'delete the old workflow', id: 'user-1', role: 'user'},
        {
            content: [
                {
                    data: {
                        approvalId: 7,
                        arguments: {name: 'Old'},
                        awaitingApproval: true,
                        kind: 'tool-approval-request',
                        resolvedStatus,
                        toolName: 'deleteWorkflow',
                    },
                    type: 'data-tool-approval-request',
                },
            ],
            id: 'assistant-1',
            role: 'assistant',
        },
    ] as ThreadMessageLike[]);

const AssistantMessage = () => (
    <MessagePrimitive.Root>
        <MessagePrimitive.Parts components={{tools: {Fallback: AiHubToolCallFallback}}} />
    </MessagePrimitive.Root>
);

const UserMessage = () => <MessagePrimitive.Root />;

const Harness = ({
    messages,
    onRespondToToolApproval,
}: {
    messages: ThreadMessageLike[];
    onRespondToToolApproval: (options: RespondToToolApprovalOptions) => Promise<void>;
}) => {
    const runtime = useExternalStoreRuntime({
        convertMessage: (message: ThreadMessageLike) => message,
        isRunning: false,
        messages,
        onNew: async () => {},
        onRespondToToolApproval,
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <ThreadPrimitive.Root>
                <ThreadPrimitive.Viewport>
                    <ThreadPrimitive.Messages components={{AssistantMessage, UserMessage}} />
                </ThreadPrimitive.Viewport>
            </ThreadPrimitive.Root>
        </AssistantRuntimeProvider>
    );
};

describe('AI Hub tool approval on the assistant-ui runtime', () => {
    it('renders a pending approval and sends the decision to onRespondToToolApproval', async () => {
        const onRespondToToolApproval = vi.fn().mockResolvedValue(undefined);

        render(<Harness messages={approvalMessages()} onRespondToToolApproval={onRespondToToolApproval} />);

        expect(await screen.findByText('deleteWorkflow')).toBeInTheDocument();

        await userEvent.type(screen.getByLabelText(/Comment/), 'go ahead');
        await userEvent.click(screen.getByRole('button', {name: 'Allow'}));

        await waitFor(() => {
            expect(onRespondToToolApproval).toHaveBeenCalledWith(
                expect.objectContaining({approvalId: '7', approved: true, reason: 'go ahead'})
            );
        });
    });

    it('renders a decided approval as a status line without buttons', async () => {
        render(<Harness messages={approvalMessages('REJECTED')} onRespondToToolApproval={vi.fn()} />);

        expect(await screen.findByRole('status')).toHaveTextContent('Rejected.');
        expect(screen.queryByRole('button', {name: 'Allow'})).not.toBeInTheDocument();
    });
});
