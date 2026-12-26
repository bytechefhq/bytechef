import {QueryClient} from '@tanstack/react-query';
import {describe, expect, it} from 'vitest';

import invalidateDeployedContentQueries from '../invalidateDeployedContentQueries';

describe('invalidateDeployedContentQueries', () => {
    it.each([
        ['the agents', ['aiAgentDeployments', {workspaceId: '7'}]],
        ['the data syncs', ['dataSyncDeployments', {workspaceId: '7'}]],
        ['the apps', ['projectDeploymentApps', {projectDeploymentId: '50'}]],
        ['the missing needs of an app', ['appMissingNeeds', {appInstanceId: '11', projectVersion: 7}]],
        ['the confirmed needs of an app', ['appConfirmedNeeds', {appInstanceId: '11'}]],
        ['the releases of an app', ['appReleases', {appInstanceId: '11', limit: 10}]],
    ])('refreshes %s of an open deployment after the deployment changes', (_, queryKey) => {
        const queryClient = new QueryClient();

        queryClient.setQueryData(queryKey, {cached: true});

        invalidateDeployedContentQueries(queryClient);

        expect(queryClient.getQueryState(queryKey)?.isInvalidated).toBe(true);
    });
});
