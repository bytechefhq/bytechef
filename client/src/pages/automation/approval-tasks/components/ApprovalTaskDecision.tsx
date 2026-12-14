import Button from '@/components/Button/Button';
import ApprovalForm from '@/shared/components/approval-form/ApprovalForm';
import {useApprovalTaskRuleApprovalQuery, useDecideApprovalTaskMutation} from '@/shared/middleware/graphql';

interface ApprovalTaskDecisionProps {
    approvalTaskId: string;
    jobResumeId: string;
    onSubmitted: () => void;
}

const ApprovalTaskDecision = ({approvalTaskId, jobResumeId, onSubmitted}: ApprovalTaskDecisionProps) => {
    const {data, isError, isPending, refetch} = useApprovalTaskRuleApprovalQuery({id: approvalTaskId});

    const decideApprovalTaskMutation = useDecideApprovalTaskMutation();

    if (isPending) {
        return (
            <div className="p-6 text-center text-sm text-muted-foreground" role="status">
                Loading form...
            </div>
        );
    }

    if (isError) {
        return (
            <div className="flex flex-col items-start gap-3" role="alert">
                <p className="text-sm text-muted-foreground">This approval could not be loaded.</p>

                <Button label="Try again" onClick={() => void refetch()} size="sm" variant="outline" />
            </div>
        );
    }

    const ruleApproval = data.approvalTask?.ruleApproval;

    if (!ruleApproval) {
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
                ruleApproval.triggeredByCurrentUser
                    ? 'You started this run, so another admin has to approve it. You can still discard it.'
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
