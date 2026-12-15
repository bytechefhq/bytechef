export type AiHubResourceLoadStateType = 'failed' | 'loaded' | 'loading' | 'missing';

interface AiHubResourceLoadI {
    error: unknown;
    isListed: boolean | undefined;
    isListFetching: boolean | undefined;
    isListLoading: boolean;
    isLoading: boolean;
    isResourceLoaded: boolean;
}

export default function getAiHubResourceLoadState({
    error,
    isListFetching,
    isListLoading,
    isListed,
    isLoading,
    isResourceLoaded,
}: AiHubResourceLoadI): AiHubResourceLoadStateType {
    if (error && isListed === false && !isListFetching) {
        return 'missing';
    }

    if (isResourceLoaded) {
        return 'loaded';
    }

    if (isLoading || isListLoading) {
        return 'loading';
    }

    return error ? 'failed' : 'missing';
}
