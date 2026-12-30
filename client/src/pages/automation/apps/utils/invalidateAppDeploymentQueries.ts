import {type QueryClient, type QueryKey} from '@tanstack/react-query';

export const APP_DEPLOYMENT_QUERY_KEYS: QueryKey[] = [
    ['app'],
    ['appBindableAgents'],
    ['appConfirmedNeeds'],
    ['appInstance'],
    ['appInstanceAgents'],
    ['appMissingNeeds'],
    ['appReleases'],
    ['apps'],
    ['projectDeploymentApps'],
];

export default function invalidateAppDeploymentQueries(queryClient: QueryClient) {
    for (const queryKey of APP_DEPLOYMENT_QUERY_KEYS) {
        void queryClient.invalidateQueries({queryKey});
    }
}
