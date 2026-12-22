import AppStatusSwitch from '@/pages/automation/apps/components/AppStatusSwitch';
import {AppStatus} from '@/shared/middleware/graphql';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    requests: [] as Array<Record<string, unknown>>,
    scopes: {} as Record<string, string[]>,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (_document: unknown, variables: Record<string, string>) => async () => {
        hoisted.requests.push(variables);

        return variables.environment
            ? {myWorkspaceScopes: hoisted.scopes[variables.environment] ?? []}
            : {updateAppStatus: {id: variables.id}};
    },
}));

const DEPLOYMENT_APPS_QUERY_KEY = ['projectDeploymentApps', {projectDeploymentId: '50'}];

const renderSwitch = () => {
    const queryClient = new QueryClient();

    queryClient.setQueryData(DEPLOYMENT_APPS_QUERY_KEY, {projectDeploymentApps: []});

    render(
        <QueryClientProvider client={queryClient}>
            <AppStatusSwitch app={{id: '5', name: 'Requests', status: AppStatus.Active, workspaceId: '7'}} />
        </QueryClientProvider>
    );

    return queryClient;
};

describe('AppStatusSwitch', () => {
    beforeEach(() => {
        hoisted.requests = [];
        hoisted.scopes = {DEVELOPMENT: ['APP_MANAGE'], PRODUCTION: ['APP_MANAGE'], STAGING: ['APP_MANAGE']};
    });

    it('stays off for a person who cannot manage apps in every environment', async () => {
        hoisted.scopes = {DEVELOPMENT: ['APP_MANAGE'], PRODUCTION: ['APP_VIEW'], STAGING: ['APP_MANAGE']};

        renderSwitch();

        await waitFor(() => expect(hoisted.requests).toHaveLength(3));

        expect(screen.getByRole('switch', {name: 'Requests active'})).toBeDisabled();
        expect(screen.getByText('Active')).toBeInTheDocument();
    });

    it('refreshes the apps of open deployments after the status changes', async () => {
        const queryClient = renderSwitch();

        const statusSwitch = screen.getByRole('switch', {name: 'Requests active'});

        await waitFor(() => expect(statusSwitch).toBeEnabled());

        await userEvent.click(statusSwitch);

        await waitFor(() => expect(queryClient.getQueryState(DEPLOYMENT_APPS_QUERY_KEY)?.isInvalidated).toBe(true));

        expect(hoisted.requests).toContainEqual({id: '5', status: 'SUSPENDED'});
    });
});
