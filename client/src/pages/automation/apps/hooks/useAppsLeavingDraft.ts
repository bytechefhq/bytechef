import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useEeEdition from '@/shared/edition/useEeEdition';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {
    AppVersionsDocument,
    AppVersionsQuery,
    AppVersionsQueryVariables,
    useAppsLeavingDraftCountQuery,
    useProjectAppsQuery,
} from '@/shared/middleware/graphql';
import {fetcher} from '@/shared/middleware/graphqlFetcher';
import {useQueries} from '@tanstack/react-query';
import {useMemo} from 'react';

interface UseAppsLeavingDraftProps {
    enabled: boolean;
    projectId: number;
    projectVersion?: number;
}

export interface AppLeavingDraftI {
    appId: string;
    name: string;
    neverPublished: boolean;
}

interface AppsLeavingDraftI {
    apps: AppLeavingDraftI[];
    error: boolean;
    hiddenAppsCount: number;
    loading: boolean;
}

const useAppsLeavingDraft = ({enabled, projectId, projectVersion}: UseAppsLeavingDraftProps): AppsLeavingDraftI => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const appsEnabled = useEeEdition();

    const canViewApps = useHasWorkspaceScope(currentWorkspaceId, 'APP_VIEW');

    const queriesEnabled = appsEnabled && enabled && projectVersion !== undefined;

    const appsQueryEnabled = queriesEnabled && canViewApps;
    const countQueryEnabled = queriesEnabled && !canViewApps;

    const {
        data: projectAppsData,
        isError: projectAppsError,
        isPending: projectAppsPending,
    } = useProjectAppsQuery({projectId: String(projectId)}, {enabled: appsQueryEnabled});

    const {
        data: countData,
        isError: countError,
        isPending: countPending,
    } = useAppsLeavingDraftCountQuery(
        {projectId: String(projectId), projectVersion: projectVersion ?? 0},
        {enabled: countQueryEnabled}
    );

    const apps = useMemo(
        () => (appsQueryEnabled ? (projectAppsData?.projectApps ?? []) : []),
        [appsQueryEnabled, projectAppsData]
    );

    const appVersionsResults = useQueries({
        queries: apps.map((app) => {
            const variables: AppVersionsQueryVariables = {appId: app.id};

            return {
                queryFn: fetcher<AppVersionsQuery, AppVersionsQueryVariables>(AppVersionsDocument, variables),
                queryKey: ['appVersions', variables],
            };
        }),
    });

    const appsLeavingDraft = useMemo(
        () =>
            apps.flatMap((app, index) => {
                const appVersions = appVersionsResults[index]?.data?.appVersions;

                if (!appVersions || appVersions.some((appVersion) => appVersion.projectVersion === projectVersion)) {
                    return [];
                }

                return [{appId: app.id, name: app.name, neverPublished: appVersions.length === 0}];
            }),
        [appVersionsResults, apps, projectVersion]
    );

    const error =
        (countQueryEnabled && countError) ||
        (appsQueryEnabled &&
            (projectAppsError || appVersionsResults.some((appVersionsResult) => appVersionsResult.isError)));

    const loading =
        (countQueryEnabled && countPending) ||
        (appsQueryEnabled &&
            (projectAppsPending || appVersionsResults.some((appVersionsResult) => appVersionsResult.isPending)));

    return {
        apps: appsLeavingDraft,
        error,
        hiddenAppsCount: countQueryEnabled ? (countData?.appsLeavingDraftCount ?? 0) : 0,
        loading,
    };
};

export default useAppsLeavingDraft;
