import {APP_ENVIRONMENT_ENUMS} from '@/pages/automation/apps/constants';
import {
    MyWorkspaceScopesDocument,
    MyWorkspaceScopesQuery,
    MyWorkspaceScopesQueryVariables,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {useQueries} from '@tanstack/react-query';
import {useCallback} from 'react';

export interface AppWorkspaceScopeTargetI {
    environmentId: string;
    workspaceId: string;
}

const toTargetKey = (workspaceId: string, environmentId: string) => `${workspaceId}:${environmentId}`;

const toUniqueTargets = (targets: AppWorkspaceScopeTargetI[]) => {
    const targetsByKey = new Map<string, AppWorkspaceScopeTargetI>();

    for (const target of targets) {
        targetsByKey.set(toTargetKey(target.workspaceId, target.environmentId), target);
    }

    return [...targetsByKey.values()];
};

export default function useAppWorkspaceScopes(targets: AppWorkspaceScopeTargetI[], scope: string) {
    const scopeQueries = useQueries({
        queries: toUniqueTargets(targets).map((target) => {
            const variables: MyWorkspaceScopesQueryVariables = {
                environment: APP_ENVIRONMENT_ENUMS[Number(target.environmentId)],
                workspaceId: target.workspaceId,
            };

            return {
                queryFn: fetcher<MyWorkspaceScopesQuery, MyWorkspaceScopesQueryVariables>(
                    MyWorkspaceScopesDocument,
                    variables
                ),
                queryKey: ['MyWorkspaceScopes', variables],
            };
        }),
    });

    const permittedTargetKeys = toUniqueTargets(targets)
        .filter((target, index) => (scopeQueries[index]?.data?.myWorkspaceScopes ?? []).includes(scope))
        .map((target) => toTargetKey(target.workspaceId, target.environmentId))
        .join(',');

    return useCallback(
        (workspaceId: string, environmentId: string) =>
            permittedTargetKeys.split(',').includes(toTargetKey(workspaceId, environmentId)),
        [permittedTargetKeys]
    );
}
