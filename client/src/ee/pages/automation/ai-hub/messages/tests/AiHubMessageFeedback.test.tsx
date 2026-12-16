import {TooltipProvider} from '@/components/ui/tooltip';
import {AiHubMessageComponents} from '@/ee/pages/automation/ai-hub/messages/AiHubMessage';
import {AiHubChatKind} from '@/shared/middleware/graphql';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {
    AppendMessage,
    AssistantRuntimeProvider,
    type FeedbackAdapter,
    ThreadMessageLike,
    ThreadPrimitive,
    useExternalStoreRuntime,
} from '@assistant-ui/react';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/ee/pages/automation/ai-hub/messages/AiHubMessageContent', () => ({
    default: () => <div data-testid="message-content" />,
}));

const currentChatMock = vi.hoisted(() => vi.fn());

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({default: currentChatMock}));

const MESSAGES: ThreadMessageLike[] = [
    {content: 'what does this workflow do?', id: 'user-1', role: 'user'},
    {content: 'It posts new issues to Slack.', id: 'assistant-1', role: 'assistant'},
];

const Harness = ({
    feedback,
    messages = MESSAGES,
    onNew = async () => {},
}: {
    feedback?: FeedbackAdapter;
    messages?: ThreadMessageLike[];
    onNew?: (message: AppendMessage) => Promise<void>;
}) => {
    const runtime = useExternalStoreRuntime({
        adapters: feedback ? {feedback} : undefined,
        convertMessage: (message: ThreadMessageLike) => message,
        isRunning: false,
        messages,
        onNew,
    });

    return (
        <TooltipProvider>
            <AssistantRuntimeProvider runtime={runtime}>
                <ThreadPrimitive.Messages components={AiHubMessageComponents} />
            </AssistantRuntimeProvider>
        </TooltipProvider>
    );
};

const setAnalyticsEnabled = (enabled: boolean) =>
    applicationInfoStore.setState({
        analytics: {
            enabled,
            postHog: enabled
                ? {apiKey: 'test-key', host: 'https://posthog.test'}
                : {apiKey: undefined, host: undefined},
        },
    });

const setReportBugUrl = (reportBugUrl: string | undefined) =>
    applicationInfoStore.setState((state) => ({docs: {...state.docs, reportBugUrl}}));

describe('AI Hub message feedback', () => {
    beforeEach(() => {
        currentChatMock.mockReturnValue(undefined);

        setAnalyticsEnabled(true);
        setReportBugUrl(undefined);
    });

    it('submits a positive rating for the reply and marks the button pressed', async () => {
        const submit = vi.fn();

        render(<Harness feedback={{submit}} />);

        const goodResponseButton = screen.getByRole('button', {name: 'Good response'});

        await userEvent.click(goodResponseButton);

        expect(submit).toHaveBeenCalledWith(
            expect.objectContaining({message: expect.objectContaining({id: 'assistant-1'}), type: 'positive'})
        );

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Good response'})).toHaveAttribute('aria-pressed', 'true')
        );
    });

    it('submits a negative rating for the reply', async () => {
        const submit = vi.fn();

        render(<Harness feedback={{submit}} />);

        await userEvent.click(screen.getByRole('button', {name: 'Bad response'}));

        expect(submit).toHaveBeenCalledWith(expect.objectContaining({type: 'negative'}));
    });

    it('offers to report a problem after a negative rating', async () => {
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        const onNew = vi.fn();

        render(<Harness feedback={{submit: vi.fn()}} onNew={onNew} />);

        expect(screen.queryByRole('button', {name: 'Report a problem'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Bad response'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Report a problem'}));

        await waitFor(() => expect(onNew).toHaveBeenCalledTimes(1));

        expect(onNew.mock.calls[0][0].content[0].text).toContain('reportProblem');
        expect(onNew.mock.calls[0][0].content[0].text).toContain('Your last answer was not right.');
    });

    it('reports an earlier answer by its opening words', async () => {
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        const onNew = vi.fn();

        render(
            <Harness
                feedback={{submit: vi.fn()}}
                messages={[
                    ...MESSAGES,
                    {content: 'and the other one?', id: 'user-2', role: 'user'},
                    {content: 'It sends a daily summary.', id: 'assistant-2', role: 'assistant'},
                ]}
                onNew={onNew}
            />
        );

        await userEvent.hover(screen.getAllByTestId('message-content')[1]);
        await userEvent.click(screen.getAllByRole('button', {name: 'Bad response'})[0]);
        await userEvent.click(await screen.findByRole('button', {name: 'Report a problem'}));

        await waitFor(() => expect(onNew).toHaveBeenCalledTimes(1));

        const prompt = onNew.mock.calls[0][0].content[0].text;

        expect(prompt).toContain('Your earlier answer that starts with "It posts new issues to Slack." was not right.');
        expect(prompt).toContain('reportProblem');
        expect(prompt).not.toContain('It sends a daily summary.');
    });

    it('shortens a long earlier answer in the report prompt', async () => {
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        const onNew = vi.fn();

        render(
            <Harness
                feedback={{submit: vi.fn()}}
                messages={[
                    {content: 'what does this workflow do?', id: 'user-1', role: 'user'},
                    {content: 'a'.repeat(201), id: 'assistant-1', role: 'assistant'},
                    {content: 'and the other one?', id: 'user-2', role: 'user'},
                    {content: 'It sends a daily summary.', id: 'assistant-2', role: 'assistant'},
                ]}
                onNew={onNew}
            />
        );

        await userEvent.hover(screen.getAllByTestId('message-content')[1]);
        await userEvent.click(screen.getAllByRole('button', {name: 'Bad response'})[0]);
        await userEvent.click(await screen.findByRole('button', {name: 'Report a problem'}));

        await waitFor(() => expect(onNew).toHaveBeenCalledTimes(1));

        expect(onNew.mock.calls[0][0].content[0].text).toContain(`starts with "${'a'.repeat(200)}..." was not right.`);
    });

    it('offers no report on an earlier answer without text', async () => {
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        render(
            <Harness
                feedback={{submit: vi.fn()}}
                messages={[
                    {content: 'list my projects', id: 'user-1', role: 'user'},
                    {
                        content: [
                            {args: {}, result: '[]', toolCallId: 'call-1', toolName: 'listProjects', type: 'tool-call'},
                        ],
                        id: 'assistant-1',
                        role: 'assistant',
                    },
                    {content: 'and the other one?', id: 'user-2', role: 'user'},
                    {content: 'It sends a daily summary.', id: 'assistant-2', role: 'assistant'},
                ]}
            />
        );

        await userEvent.hover(screen.getAllByTestId('message-content')[1]);

        const badResponseButtons = screen.getAllByRole('button', {name: 'Bad response'});

        expect(badResponseButtons).toHaveLength(2);

        await userEvent.click(badResponseButtons[0]);

        await waitFor(() =>
            expect(screen.getAllByRole('button', {name: 'Bad response'})[0]).toHaveAttribute('aria-pressed', 'true')
        );

        expect(screen.queryByRole('button', {name: 'Report a problem'})).not.toBeInTheDocument();
    });

    it('offers no report after a positive rating', async () => {
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        render(<Harness feedback={{submit: vi.fn()}} />);

        await userEvent.click(screen.getByRole('button', {name: 'Good response'}));

        expect(screen.queryByRole('button', {name: 'Report a problem'})).not.toBeInTheDocument();
    });

    it('offers no report when problems cannot be reported on GitHub', async () => {
        setReportBugUrl('https://support.example.com');

        render(<Harness feedback={{submit: vi.fn()}} />);

        await userEvent.click(screen.getByRole('button', {name: 'Bad response'}));

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Bad response'})).toHaveAttribute('aria-pressed', 'true')
        );

        expect(screen.queryByRole('button', {name: 'Report a problem'})).not.toBeInTheDocument();
    });

    it('offers no report in a workflow chat, which no assistant answers', async () => {
        currentChatMock.mockReturnValue({kind: AiHubChatKind.WorkflowChat});

        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        render(<Harness feedback={{submit: vi.fn()}} />);

        await userEvent.click(screen.getByRole('button', {name: 'Bad response'}));

        await waitFor(() =>
            expect(screen.getByRole('button', {name: 'Bad response'})).toHaveAttribute('aria-pressed', 'true')
        );

        expect(screen.queryByRole('button', {name: 'Report a problem'})).not.toBeInTheDocument();
    });

    it('offers no rating buttons when analytics is off', () => {
        setAnalyticsEnabled(false);
        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');

        render(<Harness />);

        expect(screen.queryByRole('button', {name: 'Good response'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Bad response'})).not.toBeInTheDocument();
    });
});
