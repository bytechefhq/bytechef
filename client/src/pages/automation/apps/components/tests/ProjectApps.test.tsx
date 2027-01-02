import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {Project} from '@/shared/middleware/automation/configuration';
import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {permissionStore} from '@/shared/stores/usePermissionStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectApps from '../ProjectApps';

const hoisted = vi.hoisted(() => ({
    apps: [] as Array<Record<string, unknown>>,
    canCreateApps: true,
    reviews: [] as Array<Record<string, unknown>>,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useProjectAppPublishReviewQuery: vi.fn(() => ({data: {projectAppPublishReview: hoisted.reviews}})),
    useProjectAppsQuery: vi.fn(() => ({data: {projectApps: hoisted.apps}, error: null, isLoading: false})),
}));

vi.mock('@/pages/automation/apps/hooks/useAppManageScopes', () => ({
    default: () => () => hoisted.canCreateApps,
}));

vi.mock('@/pages/automation/apps/components/AppDialog', () => ({
    default: ({projectId}: {projectId?: string}) => <div role="dialog">{`New app in project ${projectId}`}</div>,
}));

const {useProjectAppPublishReviewQuery, useProjectAppsQuery} = await import('@/shared/middleware/graphql');

const project = {id: 3, name: 'Billing', workspaceId: 7} as Project;

const grantScopes = (scopes: string[]) =>
    permissionStore
        .getState()
        .setWorkspaceScopePermissions(7, environmentStore.getState().currentEnvironmentId, scopes);

const renderProjectApps = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <ProjectApps project={project} />
            </MemoryRouter>
        </TooltipProvider>
    );

describe('ProjectApps', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        applicationInfoStore.setState({application: {edition: EditionType.EE}} as never);
        useWorkspaceStore.setState({currentWorkspaceId: 7});
        permissionStore.getState().clearPermissions();
        grantScopes(['APP_VIEW', 'PROJECT_PUBLISH']);

        hoisted.canCreateApps = true;

        hoisted.apps = [
            {
                id: '5',
                kind: 'BYTECHEF',
                lastModifiedDate: new Date(Date.now() - 10 * 60 * 1000).toISOString(),
                name: 'Invoice approvals',
                projectId: '3',
            },
            {
                id: '6',
                kind: 'STANDALONE',
                lastModifiedDate: new Date().toISOString(),
                name: 'Customer portal',
                projectId: '3',
            },
        ];
        hoisted.reviews = [
            {appId: '5', name: 'Invoice approvals', state: 'CHANGED'},
            {appId: '6', name: 'Customer portal', state: 'PUBLISHED'},
        ];
    });

    it('lists the apps of the project with where they run and whether their draft is accepted', () => {
        renderProjectApps();

        expect(vi.mocked(useProjectAppsQuery)).toHaveBeenCalledWith({projectId: '3'});

        const invoiceApprovals = screen.getByRole('link', {name: 'Invoice approvals'});

        expect(invoiceApprovals).toHaveAttribute('href', '/automation/projects/3/apps/5');
        expect(screen.getByLabelText('Runs in ByteChef')).toBeInTheDocument();
        expect(screen.getByLabelText('Runs on its own host')).toBeInTheDocument();
        expect(screen.getAllByText(/not accepted/)).toHaveLength(1);
        expect(invoiceApprovals.closest('li')).toHaveTextContent('Edited 10 minutes ago, not accepted');
    });

    it('says where an app runs when a person points at its icon', async () => {
        renderProjectApps();

        await userEvent.hover(screen.getByLabelText('Runs in ByteChef'));

        expect(await screen.findByRole('tooltip')).toHaveTextContent('Runs in ByteChef');
    });

    it('counts an app that was never accepted as not accepted', () => {
        hoisted.reviews = [{appId: '6', name: 'Customer portal', state: 'LEFT_OUT'}];

        renderProjectApps();

        expect(screen.getByRole('link', {name: 'Customer portal'}).closest('li')).toHaveTextContent(/not accepted/);
        expect(screen.getByRole('link', {name: 'Invoice approvals'}).closest('li')).not.toHaveTextContent(
            /not accepted/
        );
    });

    it('asks for the publish review only of someone who may publish the project', () => {
        grantScopes(['APP_VIEW']);

        renderProjectApps();

        expect(vi.mocked(useProjectAppPublishReviewQuery)).toHaveBeenCalledWith({projectId: '3'}, {enabled: false});
        expect(screen.queryByText(/not accepted/)).not.toBeInTheDocument();
    });

    it('offers to create the first app in this project', async () => {
        hoisted.apps = [];

        renderProjectApps();

        expect(screen.getByText('No apps in this project')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Create App'}));

        expect(screen.getByRole('dialog')).toHaveTextContent('New app in project 3');
    });

    it('does not ask someone who cannot create apps to create the first one', () => {
        hoisted.apps = [];
        hoisted.canCreateApps = false;

        renderProjectApps();

        expect(screen.getByText('No apps in this project')).toBeInTheDocument();
        expect(screen.queryByText('Get started by creating a new app.')).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Create App'})).not.toBeInTheDocument();
    });
});
