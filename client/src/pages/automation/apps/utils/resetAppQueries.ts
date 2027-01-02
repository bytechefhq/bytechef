import {type QueryClient, type QueryKey} from '@tanstack/react-query';

const APP_DRAFT_QUERY_KEYS: QueryKey[] = [['app'], ['appDraft'], ['byteChefAppSourceDiff']];

const APP_LIST_QUERY_KEYS: QueryKey[] = [
    ['appPreview'],
    ['apps'],
    ['appsLeavingDraftCount'],
    ['appVersions'],
    ['projectAppPublishReview'],
    ['projectApps'],
    ['workspaceApps'],
];

export default function resetAppQueries(queryClient: QueryClient) {
    for (const queryKey of APP_DRAFT_QUERY_KEYS) {
        void queryClient.resetQueries({queryKey});
    }

    for (const queryKey of APP_LIST_QUERY_KEYS) {
        void queryClient.invalidateQueries({queryKey});
    }
}
