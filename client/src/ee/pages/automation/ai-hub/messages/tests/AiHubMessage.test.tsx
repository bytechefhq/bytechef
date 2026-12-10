import {AiHubMessageComponents} from '@/ee/pages/automation/ai-hub/messages/AiHubMessage';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

interface FakeMessageStateI {
    content: unknown[];
    createdAt: Date;
    metadata?: {custom?: Record<string, unknown>};
}

const CREATED_AT = new Date(2026, 3, 1, 14, 32);

const {messageStateRef} = vi.hoisted(() => ({
    messageStateRef: {current: {content: [], createdAt: new Date()} as FakeMessageStateI},
}));

vi.mock('@/ee/pages/automation/ai-hub/messages/AiHubMessageContent', () => ({
    default: () => <div data-testid="message-content" />,
}));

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
    useAuiState: (selector: (state: {message: FakeMessageStateI}) => unknown) =>
        selector({message: messageStateRef.current}),
}));

const {AssistantMessage, UserMessage} = AiHubMessageComponents;

beforeEach(() => {
    messageStateRef.current = {content: [], createdAt: CREATED_AT};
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
    it('renders the content and the copy / download / refresh action bar with the time', () => {
        render(<AssistantMessage />);

        expect(screen.getByTestId('message-content')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Download as Markdown'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Refresh'})).toBeInTheDocument();
        expect(screen.getByText('Apr 1, 2:32 PM')).toBeInTheDocument();
    });
});
