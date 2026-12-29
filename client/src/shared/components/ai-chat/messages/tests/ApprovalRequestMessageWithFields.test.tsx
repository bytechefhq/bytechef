import {
    ApprovalResolutionContext,
    NOT_ALLOWED_MESSAGE,
    ResumeError,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import {fireEvent, render, screen, waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {approvalFormState} = vi.hoisted(() => ({
    approvalFormState: {
        definition: {
            formTitle: 'Approve budget',
            inputs: [{fieldLabel: 'Amount', fieldName: 'amount', fieldType: 6}],
            requestKind: undefined as string | undefined,
        },
    },
}));

vi.mock('@/shared/queries/platform/approvalForms.queries', () => ({
    useGetApprovalFormQuery: () => ({
        data: approvalFormState.definition,
        error: null,
        isLoading: false,
    }),
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/mutations/platform/resumeJobs.mutations')>()),
    useResumeJobMutation: () => ({
        error: null,
        isPending: false,
        isSuccess: false,
        mutateAsync: vi.fn(),
    }),
}));

import ApprovalRequestMessage from '../ApprovalRequestMessage';

const FORM_URL = 'https://example.com/approvals/abc123';

const renderCard = (resumeError: Error, requestKind?: string) =>
    render(
        <MemoryRouter>
            <ApprovalResolutionContext.Provider value={{resolveApproval: vi.fn().mockRejectedValue(resumeError)}}>
                <ApprovalRequestMessage
                    {...({
                        data: {
                            formUrl: FORM_URL,
                            hasInputs: true,
                            kind: 'approval-request',
                            requestKind,
                            resumeId: 'abc123',
                        },
                        // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    } as any)}
                />
            </ApprovalResolutionContext.Provider>
        </MemoryRouter>
    );

describe('ApprovalRequestMessage with form fields', () => {
    beforeEach(() => {
        approvalFormState.definition.requestKind = undefined;
    });

    it('links the form next to the error when the card is not allowed', async () => {
        renderCard(new ResumeError(403, 'Not allowed'));

        expect(screen.queryByRole('link', {name: 'Open the approval form'})).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(NOT_ALLOWED_MESSAGE));

        expect(screen.getByRole('link', {name: 'Open the approval form'})).toHaveAttribute('href', FORM_URL);
    });

    it.each([
        ['FORM', 'Send'],
        ['QUESTION', 'Send answer'],
    ])('links the form when a %s answer is not allowed', async (requestKind, buttonName) => {
        approvalFormState.definition.requestKind = requestKind;

        renderCard(new ResumeError(403, 'Not allowed'), requestKind);

        fireEvent.change(screen.getByLabelText('Amount'), {target: {value: '5'}});
        fireEvent.click(screen.getByRole('button', {name: buttonName}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent(NOT_ALLOWED_MESSAGE));

        expect(screen.getByRole('link', {name: 'Open the approval form'})).toHaveAttribute('href', FORM_URL);
    });

    it('shows no link when the request needs an identified approver', async () => {
        renderCard(new ResumeError(403, 'Reviewer required'));

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('needs an identified approver'));

        expect(screen.queryByRole('link', {name: 'Open the approval form'})).not.toBeInTheDocument();
    });
});
