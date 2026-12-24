export const ACCESS_DENIED_ERROR_CODE = 'ACCESS_DENIED';

export const INVALID_APPROVAL_INPUT_ERROR_CODE = 'INVALID_APPROVAL_INPUT';

export const TEST_RUN_OWNER_REQUIRED_ERROR_CODE = 'TEST_RUN_OWNER_REQUIRED';

export interface ProblemDetailI {
    detail?: string;
    errorCode?: string;
    title?: string;
}

export async function readProblemDetail(response: Response): Promise<ProblemDetailI | null> {
    try {
        const clonedResponse = response.clone();

        return await clonedResponse.json();
    } catch {
        return null;
    }
}

export function isAccessDeniedProblemDetail(
    problemDetail: ProblemDetailI | null | undefined
): problemDetail is ProblemDetailI {
    return problemDetail?.errorCode === ACCESS_DENIED_ERROR_CODE;
}

export function isTestRunOwnerRequiredProblemDetail(problemDetail: ProblemDetailI | null | undefined): boolean {
    return problemDetail?.errorCode === TEST_RUN_OWNER_REQUIRED_ERROR_CODE;
}
