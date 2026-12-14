import {fireEvent, render, screen, waitFor} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskDecision from '../ApprovalTaskDecision';

const {decideMock, refetchMock, ruleApprovalQuery} = vi.hoisted(() => ({
    decideMock: vi.fn(),
    refetchMock: vi.fn(),
    ruleApprovalQuery: {
        data: undefined as unknown,
        isError: false,
        isPending: false,
    },
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useApprovalTaskRuleApprovalQuery: () => ({...ruleApprovalQuery, refetch: refetchMock}),
    useDecideApprovalTaskMutation: () => ({mutateAsync: decideMock}),
}));

vi.mock('@/shared/components/approval-form/ApprovalForm', () => ({
    default: ({
        approveDisabledReason,
        id,
        submitHandler,
    }: {
        approveDisabledReason?: string;
        id: string;
        submitHandler?: (data: Record<string, unknown>, approved: boolean) => Promise<void>;
    }) => (
        <div>
            <span>{`Form ${id}`}</span>

            <span>{approveDisabledReason}</span>

            {submitHandler ? (
                <button onClick={() => void submitHandler({comment: 'Looks fine'}, true)}>Authenticated approve</button>
            ) : (
                <span>Hosted form</span>
            )}
        </div>
    ),
}));

const renderDecision = () =>
    render(<ApprovalTaskDecision approvalTaskId="5" jobResumeId="token" onSubmitted={vi.fn()} />);

describe('ApprovalTaskDecision', () => {
    beforeEach(() => {
        decideMock.mockReset();
        refetchMock.mockReset();

        ruleApprovalQuery.data = undefined;
        ruleApprovalQuery.isError = false;
        ruleApprovalQuery.isPending = false;
    });

    it('decides a rule approval as the signed-in user', async () => {
        ruleApprovalQuery.data = {approvalTask: {id: '5', ruleApproval: {triggeredByCurrentUser: false}}};

        renderDecision();

        fireEvent.click(screen.getByRole('button', {name: 'Authenticated approve'}));

        await waitFor(() => expect(decideMock).toHaveBeenCalledWith({approved: true, comment: 'Looks fine', id: '5'}));
    });

    it('tells the user who started the run that someone else has to approve', () => {
        ruleApprovalQuery.data = {approvalTask: {id: '5', ruleApproval: {triggeredByCurrentUser: true}}};

        renderDecision();

        expect(screen.getByText(/You started this run/)).toBeInTheDocument();
    });

    it('keeps the hosted form for an approval no rule raised', () => {
        ruleApprovalQuery.data = {approvalTask: {id: '5', ruleApproval: null}};

        renderDecision();

        expect(screen.getByText('Hosted form')).toBeInTheDocument();
    });

    it('never falls back to the hosted form while the kind of approval is unknown', () => {
        ruleApprovalQuery.isPending = true;

        const {unmount} = renderDecision();

        expect(screen.queryByText('Form token')).not.toBeInTheDocument();

        unmount();

        ruleApprovalQuery.isPending = false;
        ruleApprovalQuery.isError = true;

        renderDecision();

        expect(screen.queryByText('Form token')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(refetchMock).toHaveBeenCalled();
    });
});
