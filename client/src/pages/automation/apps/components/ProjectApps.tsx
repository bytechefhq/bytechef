import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import ProjectAppCreationActions from '@/pages/automation/apps/components/ProjectAppCreationActions';
import {APP_KIND_LABELS} from '@/pages/automation/apps/constants';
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
            <div className="pt-3">
                {apps.length > 0 ? (
                    <ul className="divide-y divide-stroke-neutral-primary">
                        {apps.map((app) => (
                            <li
                                className="group flex items-center justify-between rounded-md px-3 py-2 hover:bg-surface-neutral-primary-hover"
                                key={app.id}
                            >
                                <Link
                                    className="min-w-0 flex-1 truncate text-sm font-semibold"
                                    to={`/automation/projects/${project.id}/apps/${app.id}`}
                                >
                                    {app.name}
                                </Link>

                                <div className="flex items-center gap-x-6 text-sm text-content-neutral-secondary">
                                    <span>{APP_KIND_LABELS[app.kind]}</span>

                                    <span>
                                        {`Edited ${calculateTimeDifference(app.lastModifiedDate ?? undefined)}`}

                                        {notAcceptedAppIds.has(app.id) && ', not accepted'}
                                    </span>
                                </div>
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
