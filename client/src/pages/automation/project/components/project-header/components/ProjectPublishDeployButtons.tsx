import {ButtonGroup} from '@/components/ui/button-group';
import invalidateAgentQueries from '@/pages/automation/agents/utils/invalidateAgentQueries';
import ProjectAppPublishReview, {
    SOURCE_REVIEW_POPOVER_CLASS_NAME,
} from '@/pages/automation/apps/components/ProjectAppPublishReview';
import useProjectAppPublishReview from '@/pages/automation/apps/hooks/useProjectAppPublishReview';
import invalidateAppDraftQueries from '@/pages/automation/apps/utils/invalidateAppDraftQueries';
import invalidateDataSyncQueries from '@/pages/automation/data-syncs/utils/invalidateDataSyncQueries';
import useOpenSavedProjectDeployment from '@/pages/automation/project-deployments/hooks/useOpenSavedProjectDeployment';
import ProjectDeploymentsSheet, {
    type ProjectDeploymentsSheetStateI,
} from '@/pages/automation/project/components/ProjectDeploymentsSheet';
import DeployButton from '@/pages/automation/project/components/project-header/components/DeployButton';
import ProjectDeploymentsButton from '@/pages/automation/project/components/project-header/components/ProjectDeploymentsButton';
import PublishPopover from '@/shared/components/PublishPopover';
import {Project} from '@/shared/middleware/automation/configuration';
import {usePublishProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {ProjectVersionKeys} from '@/shared/queries/automation/projectVersions.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useState} from 'react';
import {toast} from 'sonner';

interface ProjectPublishDeployButtonsProps {
    onBeforePublish?: () => Promise<boolean>;
    project: Project;
}

const ProjectPublishDeployButtons = ({onBeforePublish, project}: ProjectPublishDeployButtonsProps) => {
    const [deploymentsSheetState, setDeploymentsSheetState] = useState<ProjectDeploymentsSheetStateI | undefined>();
    const [preparingPublish, setPreparingPublish] = useState(false);
    const [publishPopoverOpen, setPublishPopoverOpen] = useState(false);

    const {
        acknowledgedContentKeys,
        acknowledgedUnreadKeys,
        blocked,
        handlePublishError,
        reviewFailed,
        reviews,
        toggleContentKey,
        unreadSources,
    } = useProjectAppPublishReview(project.id, publishPopoverOpen);

    const queryClient = useQueryClient();

    const handleDevelopmentDeploymentSaved = useCallback(
        (projectDeploymentId: number) => setDeploymentsSheetState({expandedProjectDeploymentId: projectDeploymentId}),
        []
    );

    const openSavedProjectDeployment = useOpenSavedProjectDeployment({
        onDevelopmentDeploymentSaved: handleDevelopmentDeploymentSaved,
        projectId: project.id,
    });

    const publishProjectMutation = usePublishProjectMutation({
        onError: (error) => void handlePublishError(error),
        onSuccess: () => {
            invalidateAgentQueries(queryClient);
            invalidateDataSyncQueries(queryClient, {projects: true});

            void queryClient.invalidateQueries({queryKey: ProjectKeys.project(project.id!)});
            void queryClient.invalidateQueries({queryKey: ProjectVersionKeys.projectProjectVersions(project.id!)});
            void queryClient.invalidateQueries({queryKey: ['projectApps']});
            void invalidateAppDraftQueries(queryClient);

            toast.success('The project has been published.');
        },
    });

    const handlePublishSubmit = async ({description, onSuccess}: {description?: string; onSuccess: () => void}) => {
        if (onBeforePublish) {
            setPreparingPublish(true);

            const prepared = await onBeforePublish();

            setPreparingPublish(false);

            if (!prepared) {
                return;
            }
        }

        publishProjectMutation.mutate(
            {
                id: project.id!,
                publishProjectRequest: {
                    ...(acknowledgedContentKeys.length > 0 ? {acknowledgedContentKeys} : {}),
                    ...(acknowledgedUnreadKeys.length > 0 ? {acknowledgedUnreadKeys} : {}),
                    description,
                },
            },
            {onSuccess}
        );
    };

    return (
        <>
            <ButtonGroup>
                <PublishPopover
                    contentClassName={unreadSources && SOURCE_REVIEW_POPOVER_CLASS_NAME}
                    disabled={project.unpublishedChanges === false}
                    isPending={preparingPublish || publishProjectMutation.isPending}
                    onOpenChange={setPublishPopoverOpen}
                    onPublishSubmit={handlePublishSubmit}
                    submitDisabled={blocked}
                    title="Publish Project"
                    tooltip="Publishes every workflow, agent, data sync and accepted app in this project."
                >
                    <ProjectAppPublishReview
                        acknowledgedContentKeys={acknowledgedContentKeys}
                        onContentKeyChange={toggleContentKey}
                        reviewFailed={reviewFailed}
                        reviews={reviews}
                        unreadSources={unreadSources}
                    />
                </PublishPopover>

                <DeployButton onDeploymentSaved={openSavedProjectDeployment} project={project} />

                <ProjectDeploymentsButton onClick={() => setDeploymentsSheetState({})} />
            </ButtonGroup>

            {deploymentsSheetState && (
                <ProjectDeploymentsSheet
                    expandedProjectDeploymentId={deploymentsSheetState.expandedProjectDeploymentId}
                    onSheetOpenChange={(open) => !open && setDeploymentsSheetState(undefined)}
                    project={project}
                    sheetOpen
                />
            )}
        </>
    );
};

export default ProjectPublishDeployButtons;
