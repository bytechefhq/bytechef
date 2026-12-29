import {ApprovalForm, ApprovalFormApi, ResponseError} from '@/shared/middleware/platform/workflow/execution';
import {useQuery} from '@tanstack/react-query';

export const ApprovalFormKeys = {
    approvalForm: (id: string) => [...ApprovalFormKeys.approvalForms, id],
    approvalForms: ['approvalForms'] as const,
};

const FAST_RETRY_COUNT = 4;
const FAST_RETRY_DELAY = 500;
const SLOW_RETRY_DELAY = 3000;

const isNotYetPausedError = (error: Error | null) => error instanceof ResponseError && error.response.status === 409;

export const isApprovalPauseDelayed = (failureCount: number, failureReason: Error | null) =>
    failureCount > FAST_RETRY_COUNT && isNotYetPausedError(failureReason);

export const useGetApprovalFormQuery = (id: string, enabled?: boolean) =>
    useQuery<ApprovalForm, Error>({
        enabled: enabled === undefined ? !!id : enabled && !!id,
        queryFn: () => new ApprovalFormApi().getApprovalForm({id}),
        queryKey: ApprovalFormKeys.approvalForm(id),
        retry: (_failureCount, error) => isNotYetPausedError(error),
        retryDelay: (failureCount) => (failureCount < FAST_RETRY_COUNT ? FAST_RETRY_DELAY : SLOW_RETRY_DELAY),
    });
