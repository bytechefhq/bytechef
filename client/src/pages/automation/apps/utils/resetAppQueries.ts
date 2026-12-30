import {type QueryClient, type QueryKey} from '@tanstack/react-query';

const APP_RESET_QUERY_KEYS: QueryKey[] = [
    ['app'],
    ['appDraft'],
    ['byteChefAppPublishSource'],
    ['byteChefAppSourceDiff'],
];

const APP_LIST_QUERY_KEYS: QueryKey[] = [
    ['appAgents'],
    ['appBindableAgents'],
    ['appInstanceAgents'],
    ['appPreview'],
    ['apps'],
    ['appsLeavingDraftCount'],
    ['appVersions'],
    ['byteChefAppBuilderState'],
    ['byteChefApps'],
    ['projectAppPublishReview'],
    ['projectApps'],
    ['workspaceApps'],
];

export default function resetAppQueries(queryClient: QueryClient) {
    for (const queryKey of APP_RESET_QUERY_KEYS) {
        void queryClient.resetQueries({queryKey});
    }

    for (const queryKey of APP_LIST_QUERY_KEYS) {
        void queryClient.invalidateQueries({queryKey});
    }
}
