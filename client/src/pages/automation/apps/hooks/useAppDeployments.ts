import {APP_DEPLOYMENT_POLL_INTERVAL_MILLIS, isAppDeploymentInProgress} from '@/pages/automation/apps/constants';
import {AppReleasesQuery, useAppReleasesQuery} from '@/shared/middleware/graphql';
import {keepPreviousData} from '@tanstack/react-query';

export type AppDeploymentItemType = AppReleasesQuery['appReleases'][number];

export const appDeploymentsRefetchInterval = (query: {state: {data?: AppReleasesQuery}}) =>
    (query.state.data?.appReleases ?? []).some((appDeployment) => isAppDeploymentInProgress(appDeployment.status))
        ? APP_DEPLOYMENT_POLL_INTERVAL_MILLIS
        : false;

export default function useAppDeployments(appInstanceId: string, limit: number) {
    const {data, error, isLoading} = useAppReleasesQuery(
        {appInstanceId, limit},
        {placeholderData: keepPreviousData, refetchInterval: appDeploymentsRefetchInterval}
    );

    return {appDeployments: data?.appReleases ?? [], error, isLoading};
}
