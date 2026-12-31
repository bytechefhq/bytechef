import '@/shared/styles/dropdownMenu.css';
import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu';
import ApiCollectionEndpointDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpointDialog';
import {getApiCollectionEndpointPath} from '@/ee/pages/automation/api-platform/api-collections/utils/getApiCollectionEndpointPath';
import {ApiCollectionEndpoint} from '@/ee/shared/middleware/automation/api-platform';
import {useDeleteApiCollectionEndpointMutation} from '@/ee/shared/mutations/automation/apiCollectionEndpoints.mutations';
import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import ProjectDeploymentEditWorkflowDialog from '@/pages/automation/project-deployments/components/ProjectDeploymentEditWorkflowDialog';
import useOpenInProject from '@/pages/automation/project-deployments/hooks/useOpenInProject';
import useProjectDeploymentWorkflowSheetStore from '@/pages/automation/project-deployments/stores/useProjectDeploymentWorkflowSheetStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import OpenInButton from '@/shared/components/OpenInButton';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {ProjectDeploymentWorkflow, Workflow} from '@/shared/middleware/automation/configuration';
import {useEnableProjectDeploymentWorkflowMutation} from '@/shared/mutations/automation/projectDeploymentWorkflows.mutations';
import {handleActivationKeyDown} from '@/shared/util/keyboard-utils';
import {useQueryClient} from '@tanstack/react-query';
import {
    CloudDownloadIcon,
    EditIcon,
    EllipsisVerticalIcon,
    FolderSyncIcon,
    SendToBackIcon,
    Trash2Icon,
    UploadIcon,
} from 'lucide-react';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

const ApiCollectionEndpointListItem = ({
    apiCollectionEndpoint,
    collectionVersion,
    contextPath,
    projectDeploymentId,
    projectDeploymentWorkflow,
    projectId,
    projectVersion,
    workflows,
}: {
    apiCollectionEndpoint: ApiCollectionEndpoint;
    collectionVersion: number;
    contextPath: string;
    projectId: number;
    projectDeploymentId: number;
    projectDeploymentWorkflow: ProjectDeploymentWorkflow;
    projectVersion: number;
    workflows: Workflow[];
}) => {
    const [showEditApiCollectionEndpointDialog, setShowEditApiCollectionEndpointDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditWorkflowDialog, setShowEditWorkflowDialog] = useState(false);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canEditApiCollection = useHasWorkspaceScope(currentWorkspaceId, 'API_PLATFORM_EDIT');
    const canEditDeployment = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_EDIT');

    const {openProjectWorkflow} = useOpenInProject();

    const openProjectDeploymentWorkflowSheet = useProjectDeploymentWorkflowSheetStore(
        (state) => state.openProjectDeploymentWorkflowSheet
    );

    const workflow = workflows.filter((workflow) => workflow.workflowUuid === apiCollectionEndpoint.workflowUuid)[0];

    const queryClient = useQueryClient();

    const deleteApiCollectionEndpoint = useDeleteApiCollectionEndpointMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            });

            setShowDeleteDialog(false);
        },
    });

    const enableProjectDeploymentWorkflowMutation = useEnableProjectDeploymentWorkflowMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            });
        },
    });

    const handleApiCollectionEndpointEnable = () => {
        enableProjectDeploymentWorkflowMutation.mutate(
            {
                enable: !apiCollectionEndpoint.enabled,
                id: projectDeploymentId,
                workflowId: workflow.id!,
            },
            {
                onSuccess: () => {
                    apiCollectionEndpoint = {
                        ...apiCollectionEndpoint,
                        enabled: !apiCollectionEndpoint?.enabled,
                    };
                },
            }
        );
    };

    const handleWorkflowClick = () => {
        if (workflow) {
            openProjectDeploymentWorkflowSheet({projectDeploymentId, projectId, projectVersion, workflow});
        }
    };

    const handleOpenInProjectClick = () => {
        void openProjectWorkflow(projectId, workflow.workflowUuid);
    };

    const method = apiCollectionEndpoint.httpMethod;

    const httpMethodStyles = useMemo(() => {
        switch (method) {
            case 'GET':
                return {
                    colorClassName: 'bg-surface-brand-secondary text-content-brand-primary',
                    icon: <CloudDownloadIcon className="size-3" />,
                };
            case 'POST':
                return {
                    colorClassName: 'bg-surface-success-secondary text-content-success-primary',
                    icon: <UploadIcon className="size-3" />,
                };
            case 'PUT':
                return {
                    colorClassName: 'bg-surface-warning-secondary text-content-warning-primary',
                    icon: <SendToBackIcon className="size-3" />,
                };
            case 'PATCH':
                return {
                    colorClassName: 'bg-orange-50 text-orange-700 dark:bg-orange-950 dark:text-orange-400',
                    icon: <FolderSyncIcon className="size-3" />,
                };
            case 'DELETE':
                return {
                    colorClassName: 'bg-surface-destructive-secondary text-content-destructive-primary',
                    icon: <Trash2Icon className="size-3" />,
                };
            default:
                return {
                    colorClassName: '',
                    icon: undefined,
                };
        }
    }, [method]);

    const {colorClassName, icon} = httpMethodStyles;

    return (
        <>
            <div
                className="flex flex-1 items-center"
                onClick={handleWorkflowClick}
                onKeyDown={handleActivationKeyDown}
                role="button"
                tabIndex={0}
            >
                <Badge
                    className={twMerge('mr-4 w-20', colorClassName)}
                    icon={icon}
                    label={method}
                    styleType="secondary-filled"
                    weight="semibold"
                />

                <div className="flex flex-1 cursor-pointer items-center">
                    <div className="flex w-4/12 items-center gap-2 text-sm">
                        {apiCollectionEndpoint.name}

                        {workflow && <OpenInButton label="Open in project" onClick={handleOpenInProjectClick} />}
                    </div>

                    <div className="w-4/12 text-sm font-semibold">
                        {getApiCollectionEndpointPath(collectionVersion, contextPath, apiCollectionEndpoint.path)}
                    </div>
                </div>
            </div>

            <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                {apiCollectionEndpoint?.lastExecutionDate ? (
                    <Tooltip>
                        <TooltipTrigger className="flex items-center justify-end text-sm text-content-neutral-secondary">
                            <span className="text-xs">
                                {`Executed at ${apiCollectionEndpoint.lastExecutionDate?.toLocaleDateString()} ${apiCollectionEndpoint.lastExecutionDate?.toLocaleTimeString()}`}
                            </span>
                        </TooltipTrigger>

                        <TooltipContent side="left">Last Execution Date</TooltipContent>
                    </Tooltip>
                ) : (
                    <span className="text-xs">No executions</span>
                )}

                <Switch
                    aria-label="Enable API Endpoint"
                    checked={apiCollectionEndpoint.enabled}
                    disabled={!canEditDeployment}
                    onCheckedChange={handleApiCollectionEndpointEnable}
                />

                {(canEditApiCollection || canEditDeployment) && (
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label="API Endpoint actions"
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end" className="p-0">
                            {canEditApiCollection && (
                                <DropdownMenuItem
                                    className="dropdown-menu-item"
                                    onClick={() => setShowEditApiCollectionEndpointDialog(true)}
                                >
                                    <EditIcon /> Edit Endpoint
                                </DropdownMenuItem>
                            )}

                            {canEditDeployment && (
                                <DropdownMenuItem
                                    className="dropdown-menu-item"
                                    onClick={() => setShowEditWorkflowDialog(true)}
                                >
                                    <EditIcon /> Edit Workflow
                                </DropdownMenuItem>
                            )}

                            {canEditApiCollection && (
                                <>
                                    <DropdownMenuSeparator className="m-0" />

                                    <DropdownMenuItem
                                        className="dropdown-menu-item-destructive"
                                        onClick={() => setShowDeleteDialog(true)}
                                        variant="destructive"
                                    >
                                        <Trash2Icon /> Delete
                                    </DropdownMenuItem>
                                </>
                            )}
                        </DropdownMenuContent>
                    </DropdownMenu>
                )}
            </div>

            {showDeleteDialog && (
                <AlertDialog
                    isPending={deleteApiCollectionEndpoint.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => deleteApiCollectionEndpoint.mutate(apiCollectionEndpoint.id!)}
                    open={showDeleteDialog}
                />
            )}

            {showEditApiCollectionEndpointDialog && (
                <ApiCollectionEndpointDialog
                    apiCollectionId={apiCollectionEndpoint.apiCollectionId!}
                    apiEndpoint={apiCollectionEndpoint}
                    collectionVersion={collectionVersion}
                    contextPath={contextPath}
                    onClose={() => setShowEditApiCollectionEndpointDialog(false)}
                    projectId={projectId}
                    projectVersion={projectVersion}
                />
            )}

            {showEditWorkflowDialog && projectDeploymentWorkflow && (
                <ProjectDeploymentEditWorkflowDialog
                    onClose={() => setShowEditWorkflowDialog(false)}
                    projectDeploymentWorkflow={projectDeploymentWorkflow}
                    workflow={workflow}
                />
            )}
        </>
    );
};

export default ApiCollectionEndpointListItem;
