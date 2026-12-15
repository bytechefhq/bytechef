import ProblemReportMessage, {ProblemReportDataI} from '@/shared/components/ai-chat/messages/ProblemReportMessage';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {DataMessagePartProps} from '@assistant-ui/react';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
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

describe('ProblemReportMessage', () => {
    const openMock = vi.fn();
    const writeTextMock = vi.fn();

    beforeEach(() => {
        openMock.mockReset();
        writeTextMock.mockReset();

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

    it('copies a report that is too long for a link', async () => {
        renderReport();

        fireEvent.change(screen.getByLabelText('What happened'), {target: {value: 'x'.repeat(8000)}});
        fireEvent.click(screen.getByRole('button', {name: 'Open GitHub issue'}));

        await waitFor(() => expect(openMock).toHaveBeenCalledTimes(1));

        expect(writeTextMock.mock.calls[0][0]).toContain('x'.repeat(8000));
        expect(new URL(openMock.mock.calls[0][0]).searchParams.has('description')).toBe(false);
    });

    it('offers no GitHub button without a GitHub issues address', () => {
        setReportBugUrl(undefined);

        renderReport();

        expect(screen.queryByRole('button', {name: 'Open GitHub issue'})).not.toBeInTheDocument();
    });
});
