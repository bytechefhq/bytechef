import AlertDialog from '@/components/AlertDialog';
import LoadingIcon from '@/components/LoadingIcon';
import Switch from '@/components/Switch/Switch';
import EnvironmentPromotionDialogLoader from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialogLoader';
import useProjectDeploymentApps from '@/pages/automation/apps/hooks/useProjectDeploymentApps';
import ProjectDeploymentListItemDropdownMenu from '@/pages/automation/project-deployments/components/project-deployment-list/ProjectDeploymentListItemDropdownMenu';
import {useProjectDeploymentsEnabledStore} from '@/pages/automation/project-deployments/stores/useProjectDeploymentsEnabledStore';
import invalidateDeployedContentQueries from '@/pages/automation/project-deployments/utils/invalidateDeployedContentQueries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {useUpdateProjectDeploymentTagsMutation} from '@/shared/mutations/automation/projectDeploymentTags.mutations';
import {
    useDeleteProjectDeploymentMutation,
    useEnableProjectDeploymentMutation,
} from '@/shared/mutations/automation/projectDeployments.mutations';
import {ProjectDeploymentTagKeys} from '@/shared/queries/automation/projectDeploymentTags.queries';
import {ProjectDeploymentKeys} from '@/shared/queries/automation/projectDeployments.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useQueryClient} from '@tanstack/react-query';
import {ReactNode, useState} from 'react';

import ProjectDeploymentDialog from '../project-deployment-dialog/ProjectDeploymentDialog';

interface ProjectDeploymentListItemActionsI {
    dialogs: ReactNode;
    enabledSwitch: ReactNode;
    menu: ReactNode;
    openChangeProjectVersion: (initialProjectVersion?: number) => void;
    openEdit: () => void;
    updateProjectDeploymentTagsMutation: ReturnType<typeof useUpdateProjectDeploymentTagsMutation>;
}

export const useProjectDeploymentListItemActions = (
    projectDeployment: ProjectDeployment,
    onChanged?: () => void
): ProjectDeploymentListItemActionsI => {
    const [initialProjectVersion, setInitialProjectVersion] = useState<number | undefined>();
    const [showChangeProjectVersionDialog, setShowChangeProjectVersionDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const setProjectDeploymentEnabled = useProjectDeploymentsEnabledStore(
        ({setProjectDeploymentEnabled}) => setProjectDeploymentEnabled
    );
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {captureProjectDeploymentEnabled} = useAnalytics();

    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const queryClient = useQueryClient();

    const hasEnabledWorkflow =
        projectDeployment.projectDeploymentWorkflows?.some((workflow) => workflow.enabled) ?? false;

    const {appInstances} = useProjectDeploymentApps(
        projectDeployment,
        !hasEnabledWorkflow && !projectDeployment.enabled
    );

    const deleteProjectDeploymentMutation = useDeleteProjectDeploymentMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            invalidateDeployedContentQueries(queryClient);
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            onChanged?.();
        },
    });

    const updateProjectDeploymentTagsMutation = useUpdateProjectDeploymentTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            void queryClient.invalidateQueries({queryKey: ProjectDeploymentTagKeys.projectDeploymentTags});
        },
    });

    const enableProjectDeploymentMutation = useEnableProjectDeploymentMutation({
        onSuccess: (_, variables) => {
            if (variables.enable) {
                captureProjectDeploymentEnabled();
            }

            void queryClient.invalidateQueries({queryKey: ProjectDeploymentKeys.projectDeployments});
            invalidateDeployedContentQueries(queryClient);
        },
    });

    const handleOnCheckedChange = (value: boolean) => {
        enableProjectDeploymentMutation.mutate(
            {enable: value, id: projectDeployment.id!},
            {
                onSuccess: () => {
                    setProjectDeploymentEnabled(projectDeployment.id!, !projectDeployment.enabled);
                    projectDeployment!.enabled = !projectDeployment.enabled;

                    onChanged?.();
                },
            }
        );
    };

    const openChangeProjectVersion = (projectVersion?: number) => {
        setInitialProjectVersion(projectVersion);
        setShowChangeProjectVersionDialog(true);
    };

    const hasSomethingToRun = hasEnabledWorkflow || appInstances.some((appInstance) => appInstance.inVersion);

    const isDeploymentSwitchDisabled =
        !canEditDeployment ||
        enableProjectDeploymentMutation.isPending ||
        (!hasSomethingToRun && !projectDeployment.enabled);

    const enabledSwitch = (
        <div className="flex items-center">
            {enableProjectDeploymentMutation.isPending && <LoadingIcon />}

            <Switch
                aria-label={`Enable ${projectDeployment.name}`}
                checked={projectDeployment.enabled}
                disabled={isDeploymentSwitchDisabled}
                onCheckedChange={handleOnCheckedChange}
                onClick={(event) => event.stopPropagation()}
            />
        </div>
    );

    const menu = (
        <ProjectDeploymentListItemDropdownMenu
            onChangeProjectVersionClick={() => openChangeProjectVersion()}
            onDeleteClick={() => setShowDeleteDialog(true)}
            onEditClick={() => setShowEditDialog(true)}
            onPromoteClick={() => setShowPromotionDialog(true)}
        />
    );

    const dialogs = (
        <>
            {showDeleteDialog && (
                <AlertDialog
                    description="This action cannot be undone. This will permanently delete the deployment. The project and its workflows are not affected."
                    isPending={deleteProjectDeploymentMutation.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => {
                        if (projectDeployment.id) {
                            deleteProjectDeploymentMutation.mutate(projectDeployment.id);
                        }
                    }}
                    open
                />
            )}

            {showEditDialog && (
                <ProjectDeploymentDialog
                    onClose={() => setShowEditDialog(false)}
                    onSuccess={onChanged ? () => onChanged() : undefined}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showChangeProjectVersionDialog && (
                <ProjectDeploymentDialog
                    changeProjectVersion={true}
                    initialProjectVersion={initialProjectVersion}
                    onClose={() => setShowChangeProjectVersionDialog(false)}
                    onSuccess={onChanged ? () => onChanged() : undefined}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showPromotionDialog && projectDeployment.id != null && projectDeployment.environmentId != null && (
                <EnvironmentPromotionDialogLoader
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({
                            queryKey: ProjectDeploymentKeys.projectDeployments,
                        });
                        invalidateDeployedContentQueries(queryClient);

                        onChanged?.();
                    }}
                    resourceType={PromotionResourceType.ProjectDeployment}
                    sourceEnvironmentId={projectDeployment.environmentId}
                    sourceId={String(projectDeployment.id)}
                    sourceName={projectDeployment.name}
                    targetListPath={`/automation/deployments?projectId=${projectDeployment.projectId}`}
                />
            )}
        </>
    );

    return {
        dialogs,
        enabledSwitch,
        menu,
        openChangeProjectVersion,
        openEdit: () => setShowEditDialog(true),
        updateProjectDeploymentTagsMutation,
    };
};
