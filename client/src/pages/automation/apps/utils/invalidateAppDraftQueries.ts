import {type QueryClient, type QueryKey} from '@tanstack/react-query';

export const APP_DRAFT_QUERY_KEYS: QueryKey[] = [
    ['appDraft'],
    ['appPreview'],
    ['appVersions'],
    ['byteChefAppBuilderState'],
    ['byteChefAppPublishSource'],
    ['byteChefAppSourceDiff'],
    ['projectAppPublishReview'],
];

export default async function invalidateAppDraftQueries(queryClient: QueryClient): Promise<void> {
    await Promise.all(APP_DRAFT_QUERY_KEYS.map((queryKey) => queryClient.invalidateQueries({queryKey})));
}
