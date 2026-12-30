import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {type QueryClient, type QueryKey} from '@tanstack/react-query';

export const APP_DRAFT_QUERY_KEYS: QueryKey[] = [
    ['appAgents'],
    ['appDraft'],
    ['appInstanceAgents'],
    ['appPreview'],
    ['appVersions'],
    ['byteChefAppBuilderState'],
    ['byteChefAppPublishSource'],
    ['byteChefAppSourceDiff'],
    ['projectAppPublishReview'],
];

export default async function invalidateAppDraftQueries(queryClient: QueryClient): Promise<void> {
    await Promise.all(
        [...APP_DRAFT_QUERY_KEYS, ProjectKeys.projects].map((queryKey) => queryClient.invalidateQueries({queryKey}))
    );
}
