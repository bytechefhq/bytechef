import {useAiChatId} from '@/shared/components/ai-chat/aiChatIdContext';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {act, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import {CopilotRuntimeProvider} from '../CopilotRuntimeProvider';

vi.mock('@assistant-ui/react', () => ({
    AssistantRuntimeProvider: ({children}: {children: ReactNode}) => <div>{children}</div>,
    AuiConfig: vi.fn(),
    Suggestions: vi.fn(),
    useExternalStoreRuntime: vi.fn(() => ({})),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAiProviderCatalogQuery: vi.fn(() => ({data: undefined})),
}));

const ChatId = () => <span>{useAiChatId()}</span>;

describe('CopilotRuntimeProvider chat id', () => {
    it('gives its messages the id of the conversation they belong to', () => {
        useCopilotStore.setState({
            context: {mode: MODE.BUILD, parameters: {}, source: Source.WORKFLOW_EDITOR},
            conversationId: 'conversation-1',
            messages: [],
        });

        render(
            <CopilotRuntimeProvider>
                <ChatId />
            </CopilotRuntimeProvider>
        );

        expect(screen.getByText('conversation-1')).toBeInTheDocument();

        act(() => useCopilotStore.setState({conversationId: 'conversation-2'}));

        expect(screen.getByText('conversation-2')).toBeInTheDocument();
    });
});
