import {createContext, useContext} from 'react';

export const APPROVER_REQUIRED_TITLE = 'Approver required';

export const NOT_ALLOWED_TITLE = 'Not allowed';

export const NOT_ALLOWED_MESSAGE = "You can't answer this here. Open the form and sign in to answer.";

export const NOT_LISTED_MESSAGE = "You can't answer this. Ask the person who set it up for access.";

export const REVIEWER_REQUIRED_MESSAGE =
    'This request needs an identified approver. It is still open: an administrator can approve it under Approval Tasks in ByteChef.';

export const TEST_RUN_ENDED_MESSAGE = 'This test run ended. Send the message again.';

export const getForbiddenMessage = (problemTitle?: string) =>
    problemTitle === NOT_ALLOWED_TITLE ? NOT_ALLOWED_MESSAGE : REVIEWER_REQUIRED_MESSAGE;

const getResumeErrorMessage = (status: number | null, problemTitle?: string) => {
    if (status === 403) {
        return getForbiddenMessage(problemTitle);
    }

    if (status === 410) {
        return 'This approval has expired or was already resolved, and can no longer be submitted.';
    }

    return 'Failed to submit your decision. Please try again.';
};

export class ResumeError extends Error {
    readonly status: number | null;

    constructor(status: number | null, problemTitle?: string) {
        super(getResumeErrorMessage(status, problemTitle));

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
