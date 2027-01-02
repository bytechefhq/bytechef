import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import AppKindIcon from '@/pages/automation/apps/components/AppKindIcon';
import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import useCanCreateApps from '@/pages/automation/apps/hooks/useCanCreateApps';
import {useProjectsLeftSidebar} from '@/pages/automation/project/components/projects-sidebar/hooks/useProjectsLeftSidebar';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {Project} from '@/shared/middleware/automation/configuration';
import {AppPublishReviewState, useProjectAppPublishReviewQuery, useProjectAppsQuery} from '@/shared/middleware/graphql';
import {AppWindowIcon} from 'lucide-react';
import {useMemo} from 'react';
import {Link} from 'react-router-dom';

const NOT_ACCEPTED_STATES: string[] = [AppPublishReviewState.Changed, AppPublishReviewState.LeftOut];

interface ProjectAppsProps {
    project: Project;
}

const ProjectApps = ({project}: ProjectAppsProps) => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canPublishProject = useHasWorkspaceScope(currentWorkspaceId, 'PROJECT_PUBLISH');

    const canCreateApps = useCanCreateApps(project.workspaceId);

    const {calculateTimeDifference} = useProjectsLeftSidebar();

    const {data, error, isLoading} = useProjectAppsQuery({projectId: String(project.id)});

    const {data: reviewData} = useProjectAppPublishReviewQuery(
        {projectId: String(project.id)},
        {enabled: canPublishProject}
    );

    const notAcceptedAppIds = useMemo(
        () =>
            new Set(
                (canPublishProject ? (reviewData?.projectAppPublishReview ?? []) : [])
                    .filter((review) => NOT_ACCEPTED_STATES.includes(review.state))
                    .map((review) => review.appId)
            ),
        [canPublishProject, reviewData]
    );

    const apps = data?.projectApps ?? [];

    return (
        <PageLoader errors={[error as Error | null]} loading={isLoading}>
            <div>
                {apps.length > 0 ? (
                    <ul className="divide-y divide-stroke-neutral-primary">
                        {apps.map((app) => (
                            <li
                                className="group/row flex items-center justify-between gap-x-6 rounded-md px-3 py-1 hover:bg-surface-neutral-primary-hover"
                                key={app.id}
                            >
                                <Link
                                    aria-label={app.name}
                                    className="flex min-h-9 min-w-0 flex-1 items-center gap-2"
                                    to={`/automation/projects/${project.id}/apps/${app.id}`}
                                >
                                    <span className="w-80 min-w-0 shrink truncate pr-1 text-sm font-semibold underline-offset-4 group-hover/row:text-content-brand-primary group-hover/row:underline">
                                        {app.name}
                                    </span>

                                    <span className="ml-6">
                                        <AppKindIcon kind={app.kind} />
                                    </span>
                                </Link>

                                <span className="text-xs text-content-neutral-secondary">
                                    {`Edited ${calculateTimeDifference(app.lastModifiedDate ?? undefined)}`}

                                    {notAcceptedAppIds.has(app.id) && ', not accepted'}
                                </span>
                            </li>
                        ))}
                    </ul>
                ) : (
                    <div className="flex justify-center py-8">
                        <EmptyList
                            button={
                                canCreateApps ? (
                                    <ProjectAppCreationActions placement="emptyState" project={project} />
                                ) : undefined
                            }
                            icon={<AppWindowIcon className="size-24 text-stroke-neutral-tertiary" />}
                            message={canCreateApps ? 'Get started by creating a new app.' : undefined}
                            title="No apps in this project"
                        />
                    </div>
                )}
            </div>
        </PageLoader>
    );
};

export default ProjectApps;
