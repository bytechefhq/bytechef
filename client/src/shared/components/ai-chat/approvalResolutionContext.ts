import {createContext, useContext} from 'react';

export const REVIEWER_REQUIRED_MESSAGE =
    'This request needs an identified approver. It is still open: an administrator can approve it under Approval Tasks in ByteChef.';

export const TEST_RUN_ENDED_MESSAGE = 'This test run ended. Send the message again.';

const getResumeErrorMessage = (status: number | null) => {
    if (status === 403) {
        return REVIEWER_REQUIRED_MESSAGE;
    }

    if (status === 410) {
        return 'This approval has expired or was already resolved, and can no longer be submitted.';
    }

    return 'Failed to submit your decision. Please try again.';
};

export class ResumeError extends Error {
    readonly status: number | null;

    constructor(status: number | null) {
        super(getResumeErrorMessage(status));

        this.name = 'ResumeError';
        this.status = status;
    }
}

export interface ApprovalResolutionContextI {
    isTestRunActive?: (resumeId: string) => boolean;
    resolveApproval?: (resumeId: string, payload: Record<string, unknown>) => Promise<void>;
}

export const ApprovalResolutionContext = createContext<ApprovalResolutionContextI | null>(null);

export const useApprovalResolution = () => useContext(ApprovalResolutionContext);
