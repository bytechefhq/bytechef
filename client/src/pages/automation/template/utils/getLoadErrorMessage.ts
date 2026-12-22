import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';

const CONNECTION_HINT = 'Check your connection and try again.';

export const getLoadErrorMessage = (error: unknown): string | undefined => {
    if (error instanceof GraphQLResponseError) {
        return error.message || undefined;
    }

    const errorMessage = error instanceof Error ? error.message.replace(/\.$/, '') : '';

    return errorMessage ? `${errorMessage}. ${CONNECTION_HINT}` : CONNECTION_HINT;
};
