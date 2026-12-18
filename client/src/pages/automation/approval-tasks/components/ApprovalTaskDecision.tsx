import Button from '@/components/Button/Button';
import ApprovalForm from '@/shared/components/approval-form/ApprovalForm';
import {
    ApprovalTaskDecisionRoute,
    useApprovalTaskDecisionRouteQuery,
    useDecideApprovalTaskMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';

const NOT_PAUSED_REFETCH_INTERVAL = 3000;

interface ApprovalTaskDecisionProps {
    approvalTaskId: string;
    jobResumeId: string;
    onSubmitted: () => void;
}

const ApprovalTaskDecision = ({approvalTaskId, jobResumeId, onSubmitted}: ApprovalTaskDecisionProps) => {
    const queryClient = useQueryClient();

    const {data, isPending, refetch} = useApprovalTaskDecisionRouteQuery(
        {id: approvalTaskId},
        {
            refetchInterval: (query) =>
                query.state.data?.approvalTask?.decisionRoute === ApprovalTaskDecisionRoute.NotPaused
                    ? NOT_PAUSED_REFETCH_INTERVAL
                    : false,
        }
    );

    const decideApprovalTaskMutation = useDecideApprovalTaskMutation({
        onError: () => {
            void queryClient.invalidateQueries({queryKey: ['approvalTaskDecisionRoute', {id: approvalTaskId}]});
            void queryClient.invalidateQueries({queryKey: ['approvalTasks']});
        },
    });

    if (isPending) {
        return (
            <div className="p-6 text-center text-sm text-muted-foreground" role="status">
                Loading form...
            </div>
        );
    }

    const decisionRoute = data?.approvalTask?.decisionRoute;

    if (!decisionRoute) {
        return (
            <div className="flex flex-col items-start gap-3" role="alert">
                <p className="text-sm text-muted-foreground">This approval could not be loaded.</p>

                <Button label="Try again" onClick={() => void refetch()} size="sm" variant="outline" />
            </div>
        );
    }

    if (decisionRoute === ApprovalTaskDecisionRoute.NotPaused) {
        return (
            <p className="text-sm text-muted-foreground" role="status">
                The run has not paused for this approval yet. It can be decided here as soon as the run pauses.
            </p>
        );
    }

    if (decisionRoute === ApprovalTaskDecisionRoute.Form) {
        return <ApprovalForm id={jobResumeId} onSubmitted={onSubmitted} showHeader={false} />;
    }

    const handleSubmit = async (formData: Record<string, unknown>, approved: boolean) => {
        await decideApprovalTaskMutation.mutateAsync({
            approved,
            comment: typeof formData.comment === 'string' ? formData.comment : null,
            id: approvalTaskId,
        });
    };

    return (
        <ApprovalForm
            approveDisabledReason={
                decisionRoute === ApprovalTaskDecisionRoute.RuleSelfStarted
                    ? 'You started this run, so someone else has to approve it. You can still discard it.'
                    : undefined
            }
            id={jobResumeId}
            onSubmitted={onSubmitted}
            showHeader={false}
            submitHandler={handleSubmit}
        />
    );
};

export default ApprovalTaskDecision;
