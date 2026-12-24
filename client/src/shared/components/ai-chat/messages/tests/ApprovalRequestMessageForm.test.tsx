import {
    ApprovalResolutionContext,
    ResumeError,
    TEST_RUN_ENDED_MESSAGE,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalRequestMessage from '../ApprovalRequestMessage';

const resolveApproval = vi.fn();

const DATA = {
    formTitle: 'Approve refund',
    inputs: [
        {defaultValue: null, fieldLabel: 'Reason', fieldName: 'reason', fieldType: 6, required: true},
        {fieldLabel: 'Amount', fieldName: 'amount', fieldType: 9},
    ],
    jobId: '7',
    kind: 'approval-request',
    resumeId: 'abc123',
};

const toCard = (active = true, data: Record<string, unknown> = DATA) => (
    <MemoryRouter>
        <QueryClientProvider client={new QueryClient()}>
            <ApprovalResolutionContext.Provider value={{isTestRunActive: () => active, resolveApproval}}>
                <ApprovalRequestMessage
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    {...({data} as any)}
                />
            </ApprovalResolutionContext.Provider>
        </QueryClientProvider>
    </MemoryRouter>
);

describe('ApprovalRequestMessage with the form of a test run', () => {
    beforeEach(() => {
        resolveApproval.mockReset();
        resolveApproval.mockResolvedValue(undefined);
    });

    it('approves only once the required input is filled in', async () => {
        render(toCard());

        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        expect(await screen.findByText('This field is required')).toBeInTheDocument();
        expect(resolveApproval).not.toHaveBeenCalled();

        fireEvent.change(screen.getByLabelText(/^Reason/), {target: {value: 'Damaged'}});
        fireEvent.change(screen.getByLabelText(/^Amount/), {target: {value: '12'}});
        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        await waitFor(() =>
            expect(resolveApproval).toHaveBeenCalledExactlyOnceWith('abc123', {
                amount: 12,
                approved: true,
                reason: 'Damaged',
            })
        );

        expect(await screen.findByRole('status')).toHaveTextContent('Approved');
    });

    it('discards without the required input', async () => {
        render(toCard());

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        expect(await screen.findByRole('status')).toHaveTextContent('Discarded.');
        expect(resolveApproval.mock.lastCall?.[1]).toMatchObject({approved: false});
    });

    it('keeps the values and shows why the server refused them', async () => {
        resolveApproval.mockRejectedValueOnce(new Error("The approval form is incomplete: 'Reason' is too vague."));

        render(toCard());

        fireEvent.change(screen.getByLabelText(/^Reason/), {target: {value: 'Damaged'}});
        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));

        expect(await screen.findByRole('alert')).toHaveTextContent("'Reason' is too vague.");
        expect(screen.getByLabelText(/^Reason/)).toHaveValue('Damaged');
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
    });

    it('disables the form once the run ended', () => {
        render(toCard(false));

        expect(screen.getByLabelText(/^Reason/)).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();
        expect(screen.getByRole('button', {name: 'Discard'})).toBeDisabled();
        expect(screen.getByText(TEST_RUN_ENDED_MESSAGE)).toBeInTheDocument();
    });

    it('sends the form of an Ask and Wait step without a decision', async () => {
        render(toCard(true, {...DATA, requestKind: 'FORM'}));

        expect(screen.getByText('Form')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Discard'})).not.toBeInTheDocument();

        fireEvent.change(screen.getByLabelText(/^Reason/), {target: {value: 'Snow'}});
        fireEvent.click(screen.getByRole('button', {name: 'Send'}));

        await waitFor(() => expect(resolveApproval).toHaveBeenCalledExactlyOnceWith('abc123', {reason: 'Snow'}));

        expect(await screen.findByRole('status')).toHaveTextContent('Answered. The workflow is continuing.');
    });

    it('keeps the form of an Ask and Wait step open when the server refuses the answer', async () => {
        resolveApproval.mockRejectedValueOnce(new Error("'Reason' is too vague."));

        render(toCard(true, {...DATA, requestKind: 'FORM'}));

        fireEvent.change(screen.getByLabelText(/^Reason/), {target: {value: 'Snow'}});
        fireEvent.click(screen.getByRole('button', {name: 'Send'}));

        expect(await screen.findByRole('alert')).toHaveTextContent("'Reason' is too vague.");
        expect(screen.getByLabelText(/^Reason/)).toHaveValue('Snow');
        expect(screen.getByRole('button', {name: 'Send'})).toBeEnabled();
    });
});

describe('ApprovalRequestMessage with a form to answer', () => {
    const fetchMock = vi.fn();

    beforeEach(() => {
        fetchMock.mockReset();
        fetchMock.mockImplementation(
            async () =>
                new Response(JSON.stringify({formTitle: 'Delivery', inputs: DATA.inputs, requestKind: 'FORM'}), {
                    headers: {'Content-Type': 'application/json'},
                    status: 200,
                })
        );

        resolveApproval.mockReset();

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    const renderForm = async () => {
        const data = {hasInputs: true, kind: 'approval-request', requestKind: 'FORM', resumeId: 'abc123'};

        render(
            <MemoryRouter>
                <QueryClientProvider client={new QueryClient()}>
                    <ApprovalResolutionContext.Provider value={{resolveApproval}}>
                        <ApprovalRequestMessage
                            // eslint-disable-next-line @typescript-eslint/no-explicit-any
                            {...({data} as any)}
                        />
                    </ApprovalResolutionContext.Provider>
                </QueryClientProvider>
            </MemoryRouter>
        );

        fireEvent.change(await screen.findByLabelText(/^Reason/), {target: {value: 'Snow'}});
        fireEvent.click(screen.getByRole('button', {name: 'Send'}));
    };

    it('answers through the chat without a decision', async () => {
        resolveApproval.mockResolvedValue(undefined);

        await renderForm();

        expect(await screen.findByText('Your response has been sent.')).toBeInTheDocument();
        expect(resolveApproval).toHaveBeenCalledExactlyOnceWith('abc123', {reason: 'Snow'});
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it.each([
        [410, 'This request was already answered or has expired.'],
        [500, 'Failed to send your answer. Please try again.'],
        [null, 'Failed to send your answer. Please try again.'],
    ])('explains a refused answer (%s)', async (status, text) => {
        resolveApproval.mockRejectedValue(new ResumeError(status));

        await renderForm();

        expect(await screen.findByRole('alert')).toHaveTextContent(text);
    });
});

describe('ApprovalRequestMessage with the form of a deployed run', () => {
    const fetchMock = vi.fn();

    const toDeployedCard = () => (
        <MemoryRouter>
            <QueryClientProvider client={new QueryClient()}>
                <ApprovalRequestMessage
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    {...({data: {hasInputs: true, kind: 'approval-request', resumeId: 'abc123'}} as any)}
                />
            </QueryClientProvider>
        </MemoryRouter>
    );

    const toResponse = (status: number, body: object = {}) =>
        new Response(JSON.stringify(body), {headers: {'Content-Type': 'application/json'}, status});

    beforeEach(() => {
        fetchMock.mockReset();

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('shows the form when the card arrives before the run has paused', async () => {
        fetchMock.mockResolvedValueOnce(toResponse(409));
        fetchMock.mockResolvedValueOnce(toResponse(200, {formTitle: 'Approve refund', inputs: DATA.inputs}));

        render(toDeployedCard());

        expect(await screen.findByLabelText(/^Reason/, {}, {timeout: 5000})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeEnabled();
    });

    it('says right away that a closed request is no longer available', async () => {
        fetchMock.mockImplementation(async () => toResponse(404));

        render(toDeployedCard());

        expect(await screen.findByText('Form no longer available')).toBeInTheDocument();
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });
});
