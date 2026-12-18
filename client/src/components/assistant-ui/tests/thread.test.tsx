import {Thread} from '@/components/assistant-ui/thread';
import AiChatFeedbackButtons from '@/shared/components/ai-chat/messages/AiChatFeedbackButtons';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {AssistantRuntimeProvider, type ExternalStoreAdapter, ThreadMessageLike, useExternalStoreRuntime} from '@assistant-ui/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const MESSAGES: ThreadMessageLike[] = [
    {content: 'Hello', role: 'user'},
    {content: 'Hi there', role: 'assistant'},
];

type RuntimeCallbacksType = Pick<ExternalStoreAdapter<ThreadMessageLike>, 'adapters' | 'onEdit' | 'onReload'> &
    Partial<Pick<ExternalStoreAdapter<ThreadMessageLike>, 'onNew'>>;

const TestRuntimeProvider = ({
    assistantMessageActions,
    callbacks,
}: {
    assistantMessageActions?: ReactNode;
    callbacks: RuntimeCallbacksType;
}) => {
    const runtime = useExternalStoreRuntime<ThreadMessageLike>({
        convertMessage: (message) => message,
        isRunning: false,
        messages: MESSAGES,
        onNew: vi.fn(),
        ...callbacks,
    });

    return (
        <AssistantRuntimeProvider runtime={runtime}>
            <Thread assistantMessageActions={assistantMessageActions} />
        </AssistantRuntimeProvider>
    );
};

beforeEach(() => {
    windowResizeObserver();
});

describe('Thread', () => {
    it('should hide Edit and Refresh when the runtime supports neither editing nor reloading', async () => {
        render(<TestRuntimeProvider callbacks={{}} />);

        expect(await screen.findByText('Hi there')).toBeInTheDocument();

        await userEvent.hover(screen.getByText('Hello'));

        expect(screen.queryByRole('button', {name: 'Edit'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Refresh'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Copy'})).toBeInTheDocument();
    });

    it('should show Edit and Refresh when the runtime supports editing and reloading', async () => {
        render(<TestRuntimeProvider callbacks={{onEdit: vi.fn(), onReload: vi.fn()}} />);

        expect(await screen.findByText('Hi there')).toBeInTheDocument();

        await userEvent.hover(screen.getByText('Hello'));

        expect(screen.getByRole('button', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Refresh'})).toBeInTheDocument();
    });

    it('should offer a problem report after a bad response', async () => {
        applicationInfoStore.setState((state) => ({
            analytics: {enabled: true, postHog: {apiKey: 'test-key', host: 'https://posthog.test'}},
            docs: {...state.docs, reportBugUrl: 'https://github.com/bytechefhq/bytechef/issues'},
        }));

        const onNew = vi.fn();

        render(
            <TestRuntimeProvider
                assistantMessageActions={<AiChatFeedbackButtons />}
                callbacks={{adapters: {feedback: {submit: vi.fn()}}, onNew}}
            />
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Bad response'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Report a problem'}));

        await waitFor(() => expect(onNew).toHaveBeenCalledTimes(1));

        expect(onNew.mock.calls[0][0].content[0].text).toContain('reportProblem');
    });
});
