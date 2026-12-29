import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import {openSharedChat} from '@/ee/pages/automation/ai-hub/chats/tests/sharedChatFixture';
import {AiHubMessageComponents} from '@/ee/pages/automation/ai-hub/messages/AiHubMessage';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

interface FakeMessageStateI {
    content: unknown[];
    createdAt: Date;
    index?: number;
    metadata?: {custom?: Record<string, unknown>};
}

const CREATED_AT = new Date(2026, 3, 1, 14, 32);

const {messageStateRef, threadStateRef} = vi.hoisted(() => ({
    messageStateRef: {current: {content: [], createdAt: new Date()} as FakeMessageStateI},
    threadStateRef: {current: {messages: [] as Array<{metadata?: {custom?: Record<string, unknown>}; role: string}>}},
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({default: () => undefined}));

vi.mock('@/ee/pages/automation/ai-hub/messages/AiHubMessageContent', () => ({
    default: () => <div data-testid="message-content" />,
}));

vi.mock('@/shared/components/ai-chat/messages/AiChatFeedbackButtons', () => ({default: () => null}));

vi.mock('@assistant-ui/react', () => ({
    ActionBarPrimitive: {
        Copy: ({children}: {children: ReactNode}) => <>{children}</>,
        Edit: ({children}: {children: ReactNode}) => <>{children}</>,
        ExportMarkdown: ({children}: {children: ReactNode}) => <>{children}</>,
        Reload: ({children}: {children: ReactNode}) => <>{children}</>,
        Root: ({children}: {children: ReactNode}) => <div>{children}</div>,
    },
    MessagePrimitive: {
        If: ({children}: {children: ReactNode}) => <>{children}</>,
        Root: ({children}: {children: ReactNode}) => <>{children}</>,
    },
    useAuiState: (
        selector: (state: {
            message: FakeMessageStateI & {index: number};
            thread: {messages: Array<{role: string}>};
        }) => unknown
    ) => selector({message: {index: 0, ...messageStateRef.current}, thread: threadStateRef.current}),
}));

const {AssistantMessage, UserMessage} = AiHubMessageComponents;

beforeEach(() => {
    aiHubChatsStore.getState().reset();
    authenticationStore.setState({account: {id: 1} as never});
    messageStateRef.current = {content: [], createdAt: CREATED_AT};
    threadStateRef.current = {messages: []};
});

describe('AiHubUserMessage', () => {
    it('renders the synthetic tool-approval message as a status line, not a bubble', () => {
        messageStateRef.current = {
            content: [{text: '[tool-approval #1234 approved and executed]', type: 'text'}],
            createdAt: CREATED_AT,
        };

        render(<UserMessage />);

        expect(screen.getByTestId('tool-approval-status-line')).toHaveTextContent(
            'tool-approval #1234 approved and executed'
        );
        expect(screen.queryByTestId('message-content')).not.toBeInTheDocument();
    });

    it('renders the normal bubble for an ordinary user message, with no author label', () => {
        messageStateRef.current = {content: [{text: 'hello there', type: 'text'}], createdAt: CREATED_AT};

        render(<UserMessage />);

        expect(screen.getByTestId('message-content')).toBeInTheDocument();
        expect(screen.queryByTestId('tool-approval-status-line')).not.toBeInTheDocument();
        expect(screen.queryByTestId('message-author')).not.toBeInTheDocument();
    });

    it('shows the resources the message was sent with above the bubble', () => {
        messageStateRef.current = {
            content: [{text: 'rename it', type: 'text'}],
            createdAt: CREATED_AT,
            metadata: {
                custom: {
                    referencedResources: [
                        {id: 'wf-1', kind: 'workflow', name: 'Lead Scoring'},
                        {id: 'wf-2', kind: 'dataTable', name: 'Leads'},
                    ],
                },
            },
        };

        render(<UserMessage />);

        const resources = screen.getByTestId('message-resources');

        expect(resources).toHaveTextContent('Workflow:Lead Scoring');
        expect(resources).toHaveTextContent('Data Table:Leads');
    });

    it('shows no resource row for a message sent without context', () => {
        messageStateRef.current = {content: [{text: 'rename it', type: 'text'}], createdAt: CREATED_AT};

        render(<UserMessage />);

        expect(screen.queryByTestId('message-resources')).not.toBeInTheDocument();
    });

    it('offers copy and edit on an ordinary user message', () => {
        messageStateRef.current = {content: [{text: 'hello there', type: 'text'}], createdAt: CREATED_AT};

        render(<UserMessage />);

        expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Edit'})).toBeInTheDocument();
    });

    it('shows when the message was sent', () => {
        messageStateRef.current = {content: [{text: 'hello there', type: 'text'}], createdAt: CREATED_AT};

        render(<UserMessage />);

        const timestamp = screen.getByText('Apr 1, 2:32 PM');

        expect(timestamp.tagName).toBe('TIME');
        expect(timestamp).toHaveAttribute('dateTime', CREATED_AT.toISOString());
    });

    it('shows only the time for a message sent today', () => {
        const sentToday = new Date();

        sentToday.setHours(9, 5, 0, 0);

        messageStateRef.current = {content: [{text: 'hello there', type: 'text'}], createdAt: sentToday};

        render(<UserMessage />);

        expect(screen.getByText('9:05 AM')).toBeInTheDocument();
    });
});

describe('AiHubAssistantMessage', () => {
    it('shows one action bar per turn, on the last assistant message of the turn', () => {
        threadStateRef.current = {messages: [{role: 'user'}, {role: 'assistant'}, {role: 'assistant'}]};

        messageStateRef.current = {content: [], createdAt: CREATED_AT, index: 1};

        const {unmount} = render(<AssistantMessage />);

        expect(screen.queryByRole('button', {name: 'Copy'})).not.toBeInTheDocument();

        unmount();

        messageStateRef.current = {content: [], createdAt: CREATED_AT, index: 2};

        render(<AssistantMessage />);

        expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
    });

    it('renders the content and the copy / download / refresh action bar with the time', () => {
        render(<AssistantMessage />);

        expect(screen.getByTestId('message-content')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Download as Markdown'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Refresh'})).toBeInTheDocument();
        expect(screen.getByText('Apr 1, 2:32 PM')).toBeInTheDocument();
    });

    describe('in a chat with several people', () => {
        const authoredMessage = (id: string, displayName: string) => ({
            metadata: {custom: {author: {displayName, id}}},
            role: 'user',
        });

        const showUserMessage = (messages: Array<ReturnType<typeof authoredMessage>>, index: number) => {
            threadStateRef.current = {messages};
            messageStateRef.current = {
                content: [{text: 'hello there', type: 'text'}],
                createdAt: CREATED_AT,
                index,
                metadata: messages[index].metadata,
            };

            render(<UserMessage />);
        };

        it('names the author of a message somebody else sent', () => {
            showUserMessage([authoredMessage('2', 'Ana Horvat'), authoredMessage('1', 'Me')], 0);

            expect(screen.getByTestId('message-author')).toHaveTextContent('Ana Horvat');
        });

        it('leaves my own message without a label', () => {
            showUserMessage([authoredMessage('2', 'Ana Horvat'), authoredMessage('1', 'Me')], 1);

            expect(screen.queryByTestId('message-author')).not.toBeInTheDocument();
        });

        it('leaves out the label while the chat has one author', () => {
            showUserMessage([authoredMessage('2', 'Ana Horvat')], 0);

            expect(screen.queryByTestId('message-author')).not.toBeInTheDocument();
        });

        it('offers edit only on my own message of a shared chat', () => {
            openSharedChat();

            showUserMessage([authoredMessage('2', 'Ana Horvat'), authoredMessage('1', 'Me')], 0);

            expect(screen.queryByRole('button', {name: 'Edit'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
        });

        it('offers no refresh of a reply to somebody else', () => {
            openSharedChat();

            threadStateRef.current = {messages: [authoredMessage('2', 'Ana Horvat'), {role: 'assistant'}]};
            messageStateRef.current = {content: [], createdAt: CREATED_AT, index: 1};

            render(<AssistantMessage />);

            expect(screen.queryByRole('button', {name: 'Refresh'})).not.toBeInTheDocument();
        });
    });
});
