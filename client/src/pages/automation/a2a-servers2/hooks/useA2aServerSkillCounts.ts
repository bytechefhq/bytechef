import {
    A2aProjectsByServerIdDocument,
    A2aProjectsByServerIdQuery,
    A2aProjectsByServerIdQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {type QueryObserverResult, useQueries} from '@tanstack/react-query';
import {useCallback, useMemo} from 'react';

export const countA2aSkills = (a2aProjectsData?: A2aProjectsByServerIdQuery) =>
    a2aProjectsData
        ? (a2aProjectsData.a2aProjectsByServerId ?? []).reduce(
              (count, a2aProject) => count + (a2aProject?.workflowIds?.length ?? 0),
              0
          )
        : undefined;

const useA2aServerSkillCounts = (a2aServerIds: string[]) => {
    const a2aServerIdsKey = a2aServerIds.join(',');

    const stableA2aServerIds = useMemo(() => (a2aServerIdsKey ? a2aServerIdsKey.split(',') : []), [a2aServerIdsKey]);

    const combine = useCallback(
        (results: QueryObserverResult<A2aProjectsByServerIdQuery>[]) =>
            new Map(
                stableA2aServerIds.map((a2aServerId, index) => [a2aServerId, countA2aSkills(results[index]?.data)])
            ),
        [stableA2aServerIds]
    );

    return useQueries({
        combine,
        queries: stableA2aServerIds.map((a2aServerId) => ({
            queryFn: fetcher<A2aProjectsByServerIdQuery, A2aProjectsByServerIdQueryVariables>(
                A2aProjectsByServerIdDocument,
                {a2aServerId}
            ),
            queryKey: ['a2aProjectsByServerId', {a2aServerId}],
        })),
    });
};

export default useA2aServerSkillCounts;
