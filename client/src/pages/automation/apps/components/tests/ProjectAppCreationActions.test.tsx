import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import {Project} from '@/shared/middleware/automation/configuration';
import {render, screen, waitFor} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    requestScopes: vi.fn(),
    scopes: {} as Record<string, string[]>,
}));

vi.mock('@/shared/middleware/graphqlFetcher', () => ({
    fetcher: (_document: unknown, variables: {environment: string; workspaceId: string}) => async () => {
        hoisted.requestScopes(variables);

        return {myWorkspaceScopes: hoisted.scopes[variables.environment] ?? []};
    },
}));

const project: Project = {id: 3, name: 'Billing', workspaceId: 7};

const renderActions = (placement: 'emptyState' | 'sidebar' | 'tabRow') =>
    render(
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <ProjectAppCreationActions placement={placement} project={project} />
            </MemoryRouter>
        </QueryClientProvider>
    );

describe('ProjectAppCreationActions', () => {
    beforeEach(() => {
        hoisted.requestScopes.mockClear();
        hoisted.scopes = {};
    });

    it.each([
        ['emptyState', 'Create App'],
        ['sidebar', 'New App'],
        ['tabRow', 'New App'],
    ] as const)('offers the %s button to a person who can manage apps in Development', async (placement, label) => {
        hoisted.scopes = {DEVELOPMENT: ['APP_MANAGE']};

        renderActions(placement);

        expect(await screen.findByRole('button', {name: label})).toBeInTheDocument();
        expect(hoisted.requestScopes).toHaveBeenCalledWith({environment: 'DEVELOPMENT', workspaceId: '7'});
    });

    it.each(['emptyState', 'sidebar', 'tabRow'] as const)(
        'offers no %s button to a person who can manage apps only in other environments',
        async (placement) => {
            hoisted.scopes = {DEVELOPMENT: ['APP_VIEW'], PRODUCTION: ['APP_MANAGE'], STAGING: ['APP_MANAGE']};

            renderActions(placement);

            await waitFor(() => expect(hoisted.requestScopes).toHaveBeenCalled());

            expect(screen.queryByRole('button')).not.toBeInTheDocument();
        }
    );
});
