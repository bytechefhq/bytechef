import ProblemReportMessage, {ProblemReportDataI} from '@/shared/components/ai-chat/messages/ProblemReportMessage';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {DataMessagePartProps} from '@assistant-ui/react';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {toast} from 'sonner';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const DATA: ProblemReportDataI = {
    additionalContext: 'Edition: CE',
    description: 'Request: add a step',
    expectedResult: 'Column B',
    kind: 'problem-report',
    operatingSystem: 'Linux amd64',
    stepsToReproduce: '1. Create a workflow',
    title: 'Wrong column',
    version: '1.2.3',
};

const renderReport = () =>
    render(<ProblemReportMessage {...({data: DATA} as DataMessagePartProps<ProblemReportDataI>)} />);

const setReportBugUrl = (reportBugUrl: string | undefined) =>
    applicationInfoStore.setState((state) => ({docs: {...state.docs, reportBugUrl}}));

vi.mock('sonner', () => ({toast: {error: vi.fn(), info: vi.fn()}}));

describe('ProblemReportMessage', () => {
    const openMock = vi.fn();
    const writeTextMock = vi.fn();

    beforeEach(() => {
        openMock.mockReset();
        writeTextMock.mockReset();

        vi.mocked(toast.error).mockReset();
        vi.mocked(toast.info).mockReset();

        vi.stubGlobal('open', openMock);

        Object.defineProperty(navigator, 'clipboard', {configurable: true, value: {writeText: writeTextMock}});

        setReportBugUrl('https://github.com/bytechefhq/bytechef/issues');
    });

    it('opens the GitHub form with the edited report', async () => {
        renderReport();

        fireEvent.change(screen.getByLabelText('What happened'), {target: {value: 'Edited & checked'}});
        fireEvent.click(screen.getByRole('button', {name: 'Open GitHub issue'}));

        await waitFor(() => expect(openMock).toHaveBeenCalledTimes(1));

        const url = new URL(openMock.mock.calls[0][0]);

        expect(`${url.origin}${url.pathname}`).toBe('https://github.com/bytechefhq/bytechef/issues/new');
        expect(Object.fromEntries(url.searchParams)).toEqual({
            context: 'Edition: CE',
            description: 'Edited & checked',
            expected: 'Column B',
            os: 'Linux amd64',
            steps: '1. Create a workflow',
            template: 'bug-report.yaml',
            title: '[bug]: Wrong column',
            version: '1.2.3',
        });
        expect(writeTextMock).not.toHaveBeenCalled();
    });

    it('copies a report that is too long for a link and then offers the form', async () => {
        renderReport();

        fireEvent.change(screen.getByLabelText('What happened'), {target: {value: 'x'.repeat(8000)}});
        fireEvent.click(screen.getByRole('button', {name: 'Open GitHub issue'}));

        await waitFor(() => expect(toast.info).toHaveBeenCalledTimes(1));

        const copiedText = writeTextMock.mock.calls[0][0];

        expect(copiedText).toContain('x'.repeat(8000));
        expect(copiedText).toContain('1. Create a workflow');
        expect(copiedText).toContain('Column B');
        expect(copiedText).toContain('Edition: CE');
        expect(openMock).not.toHaveBeenCalled();

        const {action} = vi.mocked(toast.info).mock.calls[0][1] as unknown as {action: {onClick: () => void}};

        action.onClick();

        expect(Object.fromEntries(new URL(openMock.mock.calls[0][0]).searchParams)).toEqual({
            os: 'Linux amd64',
            template: 'bug-report.yaml',
            title: '[bug]: Wrong column',
            version: '1.2.3',
        });
    });

    it('measures the link as GitHub re-encodes it for signed-out users', async () => {
        renderReport();

        fireEvent.change(screen.getByLabelText('What happened'), {target: {value: '漢'.repeat(600)}});
        fireEvent.click(screen.getByRole('button', {name: 'Open GitHub issue'}));

        await waitFor(() => expect(writeTextMock).toHaveBeenCalledTimes(1));
    });

    it('opens no form when a report that is too long cannot be copied', async () => {
        writeTextMock.mockRejectedValue(new Error('denied'));

        renderReport();

        fireEvent.change(screen.getByLabelText('What happened'), {target: {value: 'x'.repeat(8000)}});
        fireEvent.click(screen.getByRole('button', {name: 'Open GitHub issue'}));

        await waitFor(() => expect(toast.error).toHaveBeenCalledTimes(1));

        expect(openMock).not.toHaveBeenCalled();
        expect(toast.info).not.toHaveBeenCalled();
    });

    it('asks for a title before it opens the form', () => {
        renderReport();

        fireEvent.change(screen.getByLabelText('Title'), {target: {value: ' '}});

        expect(screen.getByText('Enter a title to continue.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Open GitHub issue'})).toBeDisabled();
    });

    it.each([undefined, 'https://support.example.com', 'https://github.com/bytechefhq'])(
        'offers no GitHub button when the address is %s',
        (reportBugUrl) => {
            setReportBugUrl(reportBugUrl);

            renderReport();

            expect(screen.queryByRole('button', {name: 'Open GitHub issue'})).not.toBeInTheDocument();
            expect(screen.getByText('Reporting is not configured on this server.')).toBeInTheDocument();
        }
    );

    it('is the card that chats show for a problem report', () => {
        const ProblemReport = aiChatDataComponents['problem-report'];

        render(<ProblemReport {...({data: DATA} as DataMessagePartProps<ProblemReportDataI>)} />);

        expect(screen.getByLabelText('Title')).toHaveValue('Wrong column');
    });
});
