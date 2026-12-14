import {ApprovalTaskDecisionRoute} from '@/shared/middleware/graphql';
import {fireEvent, render, screen, waitFor} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskDecision from '../ApprovalTaskDecision';

type RefetchIntervalType = (query: {state: {data: unknown}}) => number | false;

const {decideMock, decisionRouteQuery, refetchIntervalRef, refetchMock} = vi.hoisted(() => ({
    decideMock: vi.fn(),
    decisionRouteQuery: {
        data: undefined as unknown,
        isPending: false,
    },
    refetchIntervalRef: {current: undefined as RefetchIntervalType | undefined},
    refetchMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useApprovalTaskDecisionRouteQuery: (_variables: unknown, options: {refetchInterval: RefetchIntervalType}) => {
        refetchIntervalRef.current = options.refetchInterval;

        return {...decisionRouteQuery, refetch: refetchMock};
    },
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

const setDecisionRoute = (decisionRoute: ApprovalTaskDecisionRoute) => {
    decisionRouteQuery.data = {approvalTask: {decisionRoute, id: '5'}};
};

const renderDecision = () =>
    render(<ApprovalTaskDecision approvalTaskId="5" jobResumeId="token" onSubmitted={vi.fn()} />);

describe('ApprovalTaskDecision', () => {
    beforeEach(() => {
        decideMock.mockReset();
        refetchMock.mockReset();

        decisionRouteQuery.data = undefined;
        decisionRouteQuery.isPending = false;
    });

    it('decides a rule approval as the signed-in user', async () => {
        setDecisionRoute(ApprovalTaskDecisionRoute.Rule);

        renderDecision();

        fireEvent.click(screen.getByRole('button', {name: 'Authenticated approve'}));

        await waitFor(() => expect(decideMock).toHaveBeenCalledWith({approved: true, comment: 'Looks fine', id: '5'}));
    });

    it('tells the user who started the run that someone else has to approve', () => {
        setDecisionRoute(ApprovalTaskDecisionRoute.RuleSelfStarted);

        renderDecision();

        expect(screen.getByText(/You started this run/)).toBeInTheDocument();
    });

    it('keeps the hosted form for an approval no rule raised', () => {
        setDecisionRoute(ApprovalTaskDecisionRoute.Form);

        renderDecision();

        expect(screen.getByText('Hosted form')).toBeInTheDocument();
    });

    it('waits for a run that has not paused yet instead of showing a form', () => {
        setDecisionRoute(ApprovalTaskDecisionRoute.NotPaused);

        renderDecision();

        expect(screen.getByText(/has not paused for this approval yet/)).toBeInTheDocument();
        expect(screen.queryByText('Form token')).not.toBeInTheDocument();
        expect(refetchIntervalRef.current?.({state: {data: decisionRouteQuery.data}})).toBeGreaterThan(0);

        setDecisionRoute(ApprovalTaskDecisionRoute.Rule);

        expect(refetchIntervalRef.current?.({state: {data: decisionRouteQuery.data}})).toBe(false);
    });

    it('never falls back to the hosted form while the kind of approval is unknown', () => {
        decisionRouteQuery.isPending = true;

        const {unmount} = renderDecision();

        expect(screen.queryByText('Form token')).not.toBeInTheDocument();

        unmount();

        decisionRouteQuery.isPending = false;

        renderDecision();

        expect(screen.queryByText('Form token')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Try again'}));

        expect(refetchMock).toHaveBeenCalled();
    });
});
