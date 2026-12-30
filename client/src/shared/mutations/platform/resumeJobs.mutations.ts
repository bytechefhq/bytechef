import {
    APPROVER_REQUIRED_TITLE,
    NOT_ALLOWED_TITLE,
    NOT_LISTED_MESSAGE,
    REVIEWER_REQUIRED_MESSAGE,
    getForbiddenMessage,
} from '@/shared/components/ai-chat/approvalResolutionContext';
import {getCookie} from '@/shared/util/cookie-utils';
import {useMutation} from '@tanstack/react-query';

export interface ResumeJobVariablesI {
    approved?: boolean;
    data: Record<string, unknown>;
    id: string;
    signedIn?: boolean;
}

export class SignInRequiredError extends Error {
    constructor() {
        super('Sign in to answer this request.');

        this.name = 'SignInRequiredError';
    }
}

const getSignedInForbiddenMessage = (problemTitle?: string) => {
    if (problemTitle === NOT_ALLOWED_TITLE) {
        return NOT_LISTED_MESSAGE;
    }

    if (problemTitle === APPROVER_REQUIRED_TITLE) {
        return REVIEWER_REQUIRED_MESSAGE;
    }

    return 'Your sign-in could not be confirmed. Reload the page and try again.';
};

const getResponseAddress = (id: string, signedIn?: boolean) =>
    signedIn ? `/api/platform/internal/approval-form/${encodeURIComponent(id)}/responses` : `/job/resume/${id}`;

export const useResumeJobMutation = () =>
    useMutation<void, Error, ResumeJobVariablesI>({
        mutationFn: async ({approved, data, id, signedIn}) => {
            const response = await fetch(getResponseAddress(id, signedIn), {
                body: JSON.stringify(approved === undefined ? data : {...data, approved}),
                headers: {
                    'Content-Type': 'application/json',
                    ...(signedIn && {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''}),
                },
                method: 'POST',
            });

            if (!response.ok) {
                if (signedIn && response.status === 401) {
                    throw new SignInRequiredError();
                }

                if (response.status === 410) {
                    throw new Error(
                        approved === undefined
                            ? 'This request was already answered or has expired.'
                            : 'This approval has expired or was already resolved, and can no longer be submitted.'
                    );
                }

                if (response.status === 409) {
                    throw new Error('Still preparing — try again in a moment.');
                }

                if (response.status === 400) {
                    const problemDetail = await response.json().catch(() => null);

                    if (problemDetail && typeof problemDetail.detail === 'string') {
                        throw new Error(problemDetail.detail);
                    }
                }

                if (response.status === 403) {
                    const problemDetail = await response.json().catch(() => null);

                    throw new Error(
                        signedIn
                            ? getSignedInForbiddenMessage(problemDetail?.title)
                            : getForbiddenMessage(problemDetail?.title)
                    );
                }

                if (response.status === 422) {
                    throw new Error('The workflow failed, so this decision can no longer be applied.');
                }

                throw new Error(`Submission failed (HTTP ${response.status}).`);
            }
        },
    });
