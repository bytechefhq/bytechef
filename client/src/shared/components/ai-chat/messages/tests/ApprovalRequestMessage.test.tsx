import {
    ApprovalResolutionContext,
    ResumeError,
    TEST_RUN_ENDED_MESSAGE,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {mutateAsyncMock} = vi.hoisted(() => ({
    mutateAsyncMock: vi.fn(),
}));

vi.mock('@/shared/components/approval-form/ApprovalForm', () => ({
    default: ({
        approvalForm,
        disabled,
        id,
        submitHandler,
    }: {
        approvalForm?: {inputs?: {fieldLabel?: string}[]};
        disabled?: boolean;
        id: string | undefined;
        submitHandler?: (data: Record<string, unknown>, approved: boolean) => Promise<void>;
    }) => (
        <div data-testid="approval-form">
            {id}

            {approvalForm?.inputs?.map(({fieldLabel}) => (
                <span key={fieldLabel}>{fieldLabel}</span>
            ))}

            {submitHandler && (
                <button disabled={disabled} onClick={() => submitHandler({amount: 5}, false)} type="button">
                    Submit form
                </button>
            )}
        </div>
    ),
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', () => ({
    useResumeJobMutation: () => ({mutateAsync: mutateAsyncMock}),
}));

import ApprovalRequestMessage, {ApprovalRequestDataI} from '../ApprovalRequestMessage';

const withResolution = (resolveApproval: (id: string, payload: Record<string, unknown>) => Promise<void>) =>
    function Wrapper({children}: {children: ReactNode}) {
        return (
            <ApprovalResolutionContext.Provider value={{resolveApproval}}>
                {children}
            </ApprovalResolutionContext.Provider>
        );
    };

describe('ApprovalRequestMessage', () => {
    beforeEach(() => {
        mutateAsyncMock.mockReset();
    });

    it.each([
        [undefined, 'Approval required'],
        ['QUESTION', 'Question'],
        ['FORM', 'Form'],
    ])('names a %s request in its header', (requestKind, header) => {
        render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {kind: 'approval-request', requestKind, resumeId: 'abc123'}} as any)}
            />
        );

        expect(screen.getByText(header)).toBeInTheDocument();
    });

    it('shows an answered form without its form or buttons', () => {
        const data = {answered: true, hasInputs: true, kind: 'approval-request', requestKind: 'FORM', resumeId: 'abc'};

        render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data} as any)}
            />
        );

        expect(screen.getByRole('status')).toHaveTextContent('Answered. The workflow is continuing.');
        expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
        expect(screen.queryByRole('button')).not.toBeInTheDocument();
    });

    it.each([
        ['that a closed request is closed', {closed: true}, 'This request is closed.'],
        [
            'that the run ended without an answer',
            {closed: true, closedRun: 'ENDED'},
            'This request is closed. The run ended without an answer.',
        ],
        ['that the run finished', {closed: true, closedRun: 'FINISHED'}, 'This request is closed. The run finished.'],
        ['that the agent is working', {working: true}, 'This request is closed. The agent is working.'],
        [
            'that a request is closed after the agent worked on it',
            {closed: true, working: true},
            'This request is closed.',
        ],
    ])('says %s and offers no answer', (_name, closing, text) => {
        for (const hasInputs of [false, true]) {
            const {unmount} = render(
                <ApprovalRequestMessage
                    {...({
                        data: {
                            expiresAt: '2099-01-01T00:00:00Z',
                            formTitle: 'Send the report?',
                            formUrl: 'https://bytechef.example.com/resume/abc123',
                            hasInputs,
                            kind: 'approval-request',
                            resumeId: 'abc123',
                            ...closing,
                        },
                        // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    } as any)}
                />
            );

            expect(screen.getByRole('status').textContent).toBe(text);
            expect(screen.getByText('Send the report?')).toBeInTheDocument();
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
            expect(screen.queryByRole('link')).not.toBeInTheDocument();
            expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
            expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
            expect(screen.queryByText(/Expires/)).not.toBeInTheDocument();

            unmount();
        }
    });

    it('can be decided again once its submitted decision turns out not to have arrived', async () => {
        const resolveApproval = vi.fn().mockResolvedValue(undefined);

        const toCard = (approved?: boolean | null) => (
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {approved, kind: 'approval-request', resumeId: 'abc123'}} as any)}
            />
        );

        const {rerender} = render(toCard(), {wrapper: withResolution(resolveApproval)});

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        expect(await screen.findByRole('status')).toHaveTextContent('Approved');

        rerender(toCard(null));

        expect(screen.queryByRole('status')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        await waitFor(() => expect(resolveApproval).toHaveBeenLastCalledWith('abc123', {approved: false}));
    });

    it('renders a self-contained approve/discard card for field-less approvals', () => {
        render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {formTitle: 'Approve tool call', kind: 'approval-request', resumeId: 'abc123'}} as any)}
            />
        );

        expect(screen.getByText('Approval required')).toBeInTheDocument();
        expect(screen.getByText('Approve tool call')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
        expect(screen.getByRole('button', {name: 'Discard'})).toBeEnabled();
        expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
    });

    it.each([
        {approved: true, hasInputs: false, text: 'Approved — the workflow is continuing.'},
        {approved: false, hasInputs: false, text: 'Discarded.'},
        {approved: true, hasInputs: true, text: 'Approved — the workflow is continuing.'},
    ])(
        'shows a decided approval without its buttons or form ($approved, $hasInputs)',
        ({approved, hasInputs, text}) => {
            render(
                <ApprovalRequestMessage
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    {...({data: {approved, hasInputs, kind: 'approval-request', resumeId: 'abc123'}} as any)}
                />
            );

            expect(screen.getByRole('status')).toHaveTextContent(text);
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
            expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
        }
    );

    it('embeds the approval form when the approval carries form fields', () => {
        render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {hasInputs: true, kind: 'approval-request', resumeId: 'abc123'}} as any)}
            />
        );

        expect(screen.getByTestId('approval-form')).toHaveTextContent('abc123');
        expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
    });

    it('renders nothing without a resume id', () => {
        const {container} = render(
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            <ApprovalRequestMessage {...({data: {kind: 'approval-request', resumeId: ''}} as any)} />
        );

        expect(container).toBeEmptyDOMElement();
    });

    it('shows the continuing state only after a successful resolution', async () => {
        const resolveApproval = vi.fn().mockResolvedValue(undefined);

        render(
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            <ApprovalRequestMessage {...({data: {kind: 'approval-request', resumeId: 'abc123'}} as any)} />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() => expect(screen.getByText('Approved — the workflow is continuing.')).toBeInTheDocument());
        expect(resolveApproval).toHaveBeenCalledWith('abc123', {approved: true});
    });

    it('does NOT claim success when the resolution fails, and surfaces the expiry error', async () => {
        const resolveApproval = vi.fn().mockRejectedValue(new ResumeError(410));

        render(
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            <ApprovalRequestMessage {...({data: {kind: 'approval-request', resumeId: 'abc123'}} as any)} />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('expired'));

        expect(screen.queryByText('Approved — the workflow is continuing.')).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
    });

    it('keeps a request that needs an identified approver open and still lets the person discard it', async () => {
        const resolveApproval = vi.fn().mockRejectedValueOnce(new ResumeError(403)).mockResolvedValueOnce(undefined);

        render(
            <ApprovalRequestMessage
                {...({
                    data: {
                        formUrl: 'https://example.com/approvals/abc123',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('needs an identified approver'));

        expect(screen.queryByRole('link', {name: 'Open the approval form'})).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Discarded.'));
        expect(resolveApproval).toHaveBeenLastCalledWith('abc123', {approved: false});
    });

    it('says to open the form and sign in when the card is not allowed', async () => {
        const resolveApproval = vi.fn().mockRejectedValue(new ResumeError(403, 'Not allowed'));

        render(
            <ApprovalRequestMessage
                {...({
                    data: {
                        formUrl: 'https://example.com/approvals/abc123',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() =>
            expect(screen.getByRole('alert')).toHaveTextContent(
                "You can't answer this here. Open the form and sign in to answer."
            )
        );

        expect(screen.getByRole('link', {name: 'Open the approval form'})).toHaveAttribute(
            'href',
            'https://example.com/approvals/abc123'
        );
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
    });

    it('keeps the approver-required message for REVIEWER_REQUIRED', async () => {
        const resolveApproval = vi.fn().mockRejectedValue(new ResumeError(403, 'Reviewer required'));

        render(
            <ApprovalRequestMessage
                {...({
                    data: {
                        formUrl: 'https://example.com/approvals/abc123',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('needs an identified approver'));

        expect(screen.queryByRole('link', {name: 'Open the approval form'})).not.toBeInTheDocument();
    });

    it('resumes the job directly with the trimmed comment when no resolution context is present', async () => {
        mutateAsyncMock.mockResolvedValue(undefined);

        render(
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            <ApprovalRequestMessage {...({data: {kind: 'approval-request', resumeId: 'abc123'}} as any)} />
        );

        fireEvent.change(screen.getByLabelText('Comment (optional)'), {target: {value: '  not this quarter  '}});
        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Discarded.'));
        expect(mutateAsyncMock).toHaveBeenCalledWith({
            approved: false,
            data: {comment: 'not this quarter'},
            id: 'abc123',
        });
    });

    it('shows the expiry until the approval is resolved and ignores an unparseable one', async () => {
        mutateAsyncMock.mockResolvedValue(undefined);

        const {rerender} = render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {expiresAt: 'soon', kind: 'approval-request', resumeId: 'abc123'}} as any)}
            />
        );

        expect(screen.queryByText(/^Expires /)).not.toBeInTheDocument();

        rerender(
            <ApprovalRequestMessage
                {...({
                    data: {expiresAt: '2026-10-20T10:00:00Z', kind: 'approval-request', resumeId: 'abc123'},
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />
        );

        expect(screen.getByText(/^Expires /)).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() => expect(screen.getByRole('status')).toBeInTheDocument());
        expect(screen.queryByText(/^Expires /)).not.toBeInTheDocument();
    });

    it('falls back to a generic error and links the approval form when submitting fails', async () => {
        mutateAsyncMock.mockRejectedValue('network down');

        render(
            <ApprovalRequestMessage
                {...({
                    data: {
                        formDescription: 'Refund over limit',
                        formUrl: 'https://example.com/approvals/abc123',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />
        );

        expect(screen.getByText('Approval requested')).toBeInTheDocument();
        expect(screen.getByText('Refund over limit')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() =>
            expect(screen.getByRole('alert')).toHaveTextContent('Failed to submit your decision. Please try again.')
        );
        expect(screen.getByRole('link', {name: 'Open the approval form'})).toHaveAttribute(
            'href',
            'https://example.com/approvals/abc123'
        );
    });

    it('routes an embedded form submission through the resolution context', async () => {
        const resolveApproval = vi.fn().mockResolvedValue(undefined);

        render(
            <ApprovalRequestMessage
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                {...({data: {hasInputs: true, kind: 'approval-request', resumeId: 'abc123'}} as any)}
            />,
            {wrapper: withResolution(resolveApproval)}
        );

        fireEvent.click(screen.getByRole('button', {name: 'Submit form'}));

        await waitFor(() => expect(resolveApproval).toHaveBeenCalledWith('abc123', {amount: 5, approved: false}));
        expect(mutateAsyncMock).not.toHaveBeenCalled();
    });

    describe('when someone else has to approve', () => {
        const FORM_URL = 'https://bytechef.example.com/resume/abc123';

        const toCard = (data: Partial<ApprovalRequestDataI>) => (
            <ApprovalRequestMessage
                {...({
                    data: {
                        formDescription: 'It goes to all customers.',
                        formTitle: 'Send the report?',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                        ...data,
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />
        );

        it('says that the people who can were asked', () => {
            render(toCard({formUrl: FORM_URL, respondentsAsked: true}));

            expect(
                screen.getByText(
                    'Someone else has to approve this. The people who can were asked on their Approval Tasks page.'
                )
            ).toBeInTheDocument();
            expect(screen.queryByRole('link')).not.toBeInTheDocument();
        });

        it('gives the link when nobody could be asked', () => {
            render(toCard({formUrl: FORM_URL, respondentsAsked: false}));

            expect(
                screen.getByText('Someone else has to approve this. Send this link to someone who can approve:')
            ).toBeInTheDocument();
            expect(screen.getByRole('link', {name: FORM_URL})).toHaveAttribute('href', FORM_URL);
        });

        it('says only that someone else has to approve without a link', () => {
            render(toCard({respondentsAsked: false}));

            expect(screen.getByText('Someone else has to approve this.')).toBeInTheDocument();
            expect(screen.queryByRole('link')).not.toBeInTheDocument();
        });

        it('offers the buttons when nothing is known about others', () => {
            render(toCard({formUrl: FORM_URL}));

            expect(screen.getByRole('button', {name: 'Approve'})).toBeInTheDocument();
            expect(screen.queryByText(/Someone else has to approve/)).not.toBeInTheDocument();
        });

        it.each([
            [true, false],
            [true, true],
            [false, false],
            [false, true],
        ])(
            'shows no buttons and no form when someone else has to approve (asked: %s, inputs: %s)',
            (respondentsAsked, hasInputs) => {
                render(toCard({formUrl: FORM_URL, hasInputs, respondentsAsked}));

                expect(screen.getByText('Send the report?')).toBeInTheDocument();
                expect(screen.getByText('It goes to all customers.')).toBeInTheDocument();
                expect(screen.queryByRole('button')).not.toBeInTheDocument();
                expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
                expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
            }
        );

        it.each([
            [
                'APPROVAL_TASKS',
                undefined,
                'This approval was asked under Approval Tasks. The workflow continues here after the decision.',
            ],
            [
                'ELSEWHERE',
                undefined,
                'This approval was asked outside this chat. The workflow continues here after the decision.',
            ],
            [
                'ELSEWHERE',
                'QUESTION',
                'This question was asked outside this chat. The workflow continues here after someone answers it.',
            ],
        ] as const)(
            'says where a request that did not come to the chat was asked (%s, %s)',
            (askedIn, requestKind, text) => {
                render(toCard({askedIn, expiresAt: '2099-01-01T00:00:00Z', hasInputs: true, requestKind}));

                expect(screen.getByRole('status')).toHaveTextContent(text);
                expect(screen.getByText('Send the report?')).toBeInTheDocument();
                expect(screen.getByText(/^Expires /)).toBeInTheDocument();
                expect(screen.queryByRole('button')).not.toBeInTheDocument();
                expect(screen.queryByRole('link')).not.toBeInTheDocument();
                expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
            }
        );

        it('says that a request asked elsewhere was closed', () => {
            render(toCard({askedIn: 'APPROVAL_TASKS', working: true}));

            expect(screen.getByRole('status')).toHaveTextContent('This request is closed. The agent is working.');
        });

        it.each([true, false])('says when the request expires (inputs: %s)', (hasInputs) => {
            render(toCard({expiresAt: '2099-01-01T00:00:00Z', hasInputs, respondentsAsked: false}));

            expect(screen.getByText(/^Expires /)).toBeInTheDocument();
        });

        it.each([
            [{closed: true}, 'This request is closed.'],
            [{working: true}, 'This request is closed. The agent is working.'],
            [{answered: true}, 'Answered. The workflow is continuing.'],
            [{approved: true}, 'Approved — the workflow is continuing.'],
        ])('says that a request was closed also when others were asked (%j)', (closing, text) => {
            render(toCard({respondentsAsked: true, ...closing}));

            expect(screen.getByRole('status')).toHaveTextContent(text);
            expect(screen.queryByText(/Someone else has to approve/)).not.toBeInTheDocument();
        });
    });

    describe('in a test run', () => {
        const INPUTS = [{fieldLabel: 'Amount', fieldName: 'amount', fieldType: 9}];

        const CHAT_CHANNEL = {clusterElementName: 'chat', componentName: 'chat', label: 'Chat'};
        const GMAIL_CHANNEL = {clusterElementName: 'gmail', componentName: 'googleMail', label: 'Gmail'};
        const SLACK_CHANNEL = {clusterElementName: 'slack', componentName: 'slack', label: 'Slack'};
        const SMS_CHANNEL = {clusterElementName: 'sms', componentName: 'twilio', label: 'Twilio SMS'};

        const toTestRunCard = (data: Partial<ApprovalRequestDataI> = {}) => (
            <ApprovalRequestMessage
                {...({
                    data: {
                        channels: [CHAT_CHANNEL, SLACK_CHANNEL, GMAIL_CHANNEL],
                        expiresAt: '2026-12-31T10:00:00Z',
                        formDescription: '{"to": "a@example.com"}',
                        formTitle: 'Send email: approve tool call GMAIL_SEND',
                        jobId: '7',
                        kind: 'approval-request',
                        resumeId: 'abc123',
                        ...data,
                    },
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                } as any)}
            />
        );

        const toResolution = (active: boolean, resolveApproval = vi.fn().mockResolvedValue(undefined)) =>
            function Resolution({children}: {children: ReactNode}) {
                return (
                    <ApprovalResolutionContext.Provider value={{isTestRunActive: () => active, resolveApproval}}>
                        {children}
                    </ApprovalResolutionContext.Provider>
                );
            };

        it('shows the notes between the description and the comment, without the expiry', () => {
            render(toTestRunCard(), {wrapper: toResolution(true)});

            const elements = [
                screen.getByText('Send email: approve tool call GMAIL_SEND'),
                screen.getByText('{"to": "a@example.com"}'),
                screen.getByText('In a deployed run, this request also goes to Slack and Gmail.'),
                screen.getByLabelText('Comment (optional)'),
                screen.getByRole('button', {name: 'Approve'}),
            ];

            for (let index = 1; index < elements.length; index++) {
                expect(elements[index - 1].compareDocumentPosition(elements[index])).toBe(
                    Node.DOCUMENT_POSITION_FOLLOWING
                );
            }

            expect(screen.queryByText(/^Expires /)).not.toBeInTheDocument();
            expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
            expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
        });

        it.each([
            {channels: undefined, note: null},
            {channels: [CHAT_CHANNEL], note: null},
            {channels: [CHAT_CHANNEL, SLACK_CHANNEL], note: 'Slack'},
            {channels: [SLACK_CHANNEL, {...SLACK_CHANNEL, clusterElementName: 'slack_2'}], note: 'Slack'},
            {
                channels: [SLACK_CHANNEL, GMAIL_CHANNEL, {...SLACK_CHANNEL, clusterElementName: 'slack_2'}],
                note: 'Slack and Gmail',
            },
            {channels: [SLACK_CHANNEL, GMAIL_CHANNEL, SMS_CHANNEL], note: 'Slack, Gmail and Twilio SMS'},
        ])('names the other channels of a deployed run: $note', ({channels, note}) => {
            render(toTestRunCard({channels}), {wrapper: toResolution(true)});

            if (note) {
                expect(screen.getByText(`In a deployed run, this request also goes to ${note}.`)).toBeInTheDocument();
            } else {
                expect(screen.queryByText(/^In a deployed run/)).not.toBeInTheDocument();
            }
        });

        it('shows the form of an approval with inputs after the notes', async () => {
            const resolveApproval = vi.fn().mockResolvedValue(undefined);

            render(toTestRunCard({inputs: INPUTS, workflowLabel: 'Refund customer'}), {
                wrapper: toResolution(true, resolveApproval),
            });

            const form = screen.getByTestId('approval-form');

            expect(form).toHaveTextContent('Amount');
            expect(screen.getByText(/^In a deployed run/).compareDocumentPosition(form)).toBe(
                Node.DOCUMENT_POSITION_FOLLOWING
            );
            expect(screen.getByText(/^Asked by the called workflow/)).toBeInTheDocument();
            expect(screen.queryByLabelText('Comment (optional)')).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();

            fireEvent.click(screen.getByRole('button', {name: 'Submit form'}));

            expect(await screen.findByRole('status')).toHaveTextContent('Discarded.');
            expect(resolveApproval).toHaveBeenCalledWith('abc123', {amount: 5, approved: false});
            expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
        });

        it('disables the form of an ended run', () => {
            render(toTestRunCard({inputs: INPUTS}), {wrapper: toResolution(false)});

            expect(screen.getByRole('button', {name: 'Submit form'})).toBeDisabled();
            expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
        });

        it('shows no form when the list of inputs is empty', () => {
            render(toTestRunCard({hasInputs: true, inputs: []}), {wrapper: toResolution(true)});

            expect(screen.queryByTestId('approval-form')).not.toBeInTheDocument();
            expect(screen.getByLabelText('Comment (optional)')).toBeEnabled();
        });

        it('names the called workflow that asks', () => {
            render(toTestRunCard({workflowLabel: 'Refund customer'}), {wrapper: toResolution(true)});

            expect(screen.getByText('Asked by the called workflow \u201cRefund customer\u201d.')).toBeInTheDocument();
        });

        it('names no called workflow when the run itself asks', () => {
            render(toTestRunCard({}), {wrapper: toResolution(true)});

            expect(screen.queryByText(/^Asked by the called workflow/)).not.toBeInTheDocument();
        });

        it('renders without a title and a description', () => {
            render(toTestRunCard({formDescription: undefined, formTitle: undefined}), {wrapper: toResolution(true)});

            expect(screen.getByText('Approval requested')).toBeInTheDocument();
        });

        it('shows only the decision once it is resolved', async () => {
            render(toTestRunCard(), {wrapper: toResolution(true)});

            fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

            expect(await screen.findByRole('status')).toHaveTextContent('Approved');
            expect(screen.queryByText(/^In a deployed run/)).not.toBeInTheDocument();
        });

        it('disables the card of an ended run and keeps its notes', () => {
            render(toTestRunCard(), {wrapper: toResolution(false)});

            const approveButton = screen.getByRole('button', {name: 'Approve'});
            const endedText = screen.getByText(TEST_RUN_ENDED_MESSAGE);

            expect(approveButton).toBeDisabled();
            expect(screen.getByRole('button', {name: 'Discard'})).toBeDisabled();
            expect(screen.getByLabelText('Comment (optional)')).toBeDisabled();
            expect(screen.getByText(/^In a deployed run/)).toBeInTheDocument();
            expect(approveButton.compareDocumentPosition(endedText)).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
        });

        it('keeps showing the decision of a run that is no longer active', () => {
            render(toTestRunCard({approved: false}), {wrapper: toResolution(false)});

            expect(screen.getByRole('status')).toHaveTextContent('Discarded.');
            expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
        });

        it('says once that the run ended while its decision was being sent', async () => {
            const resolveApproval = vi.fn().mockRejectedValue(new Error(TEST_RUN_ENDED_MESSAGE));

            let active = true;

            const Wrapper = ({children}: {children: ReactNode}) => (
                <ApprovalResolutionContext.Provider value={{isTestRunActive: () => active, resolveApproval}}>
                    {children}
                </ApprovalResolutionContext.Provider>
            );

            const {rerender} = render(<Wrapper>{toTestRunCard()}</Wrapper>);

            fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

            active = false;

            rerender(<Wrapper>{toTestRunCard()}</Wrapper>);

            await waitFor(() => expect(screen.queryByText('Submitting…')).not.toBeInTheDocument());

            expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();

            expect(screen.getAllByText(TEST_RUN_ENDED_MESSAGE)).toHaveLength(1);
        });

        it('shows why a decision was refused', async () => {
            const resolveApproval = vi
                .fn()
                .mockRejectedValue(new Error('This test run has ended or expired. Send the message again.'));

            render(toTestRunCard(), {wrapper: toResolution(true, resolveApproval)});

            fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

            expect(await screen.findByRole('alert')).toHaveTextContent(
                'This test run has ended or expired. Send the message again.'
            );
        });

        it('is not used for a card that carries a form link', () => {
            render(toTestRunCard({formUrl: 'https://example.com/approvals/abc123'}), {wrapper: toResolution(false)});

            expect(screen.getByText(/^Expires /)).toBeInTheDocument();
            expect(screen.queryByText(/^In a deployed run/)).not.toBeInTheDocument();
            expect(screen.queryByText(TEST_RUN_ENDED_MESSAGE)).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
        });
    });
});
