import {TooltipProvider} from '@/components/Tooltip/Tooltip';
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

const renderSwitch = (status = AppStatus.Active) => {
    const queryClient = new QueryClient();

    queryClient.setQueryData(DEPLOYMENT_APPS_QUERY_KEY, {projectDeploymentApps: []});

    render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <AppStatusSwitch app={{id: '5', name: 'Requests', status, workspaceId: '7'}} />
            </TooltipProvider>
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

    it.each([
        [AppStatus.Active, 'Active', /it stops in every environment, also in the preview/],
        [AppStatus.Draft, 'Draft', /it can appear in the App Portal/],
    ])('says what the switch does for an app that is %s', async (status, label, hint) => {
        renderSwitch(status);

        await userEvent.hover(screen.getByText(label));

        expect(await screen.findByRole('tooltip')).toHaveTextContent(hint);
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
