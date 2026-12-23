import {ResponseError} from '@/shared/middleware/automation/configuration';
import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';

export const APP_DRAFT_NOT_ACCEPTED_ERROR_KEY = 180;

export const APP_WORKFLOW_UNAVAILABLE_ERROR_KEY = 119;

export const APP_SOURCE_UNREAD_ERROR_KEY = 191;

const APP_PUBLISH_REFUSAL_ERROR_KEYS = [
    APP_DRAFT_NOT_ACCEPTED_ERROR_KEY,
    APP_SOURCE_UNREAD_ERROR_KEY,
    APP_WORKFLOW_UNAVAILABLE_ERROR_KEY,
];

export const isAppPublishRefusal = async (error: unknown): Promise<boolean> => {
    if (!(error instanceof ResponseError)) {
        return false;
    }

    try {
        const problem = await error.response.clone().json();

        return problem?.entityClass === 'App' && APP_PUBLISH_REFUSAL_ERROR_KEYS.includes(Number(problem.errorKey));
    } catch {
        return false;
    }
};

export const APP_SOURCE_CHANGED_ERROR_KEY = 174;

export const isAppDraftChangedError = (error: unknown): boolean =>
    error instanceof GraphQLResponseError &&
    error.extensions?.entityClass === 'App' &&
    Number(error.extensions?.errorKey) === APP_SOURCE_CHANGED_ERROR_KEY;
