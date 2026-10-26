import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Switch from '@/components/Switch/Switch';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import ApiCollectionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog';
import ApiCollectionEndpointDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpointDialog';
import ApiCollectionListItemDropDownMenu from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionListItemDropDownMenu';
import {useApiCollectionsEnabledStore} from '@/ee/pages/automation/api-platform/api-collections/stores/useApiCollectionsEnabledStore';
import EnvironmentPromotionDialog from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog';
import {ApiCollection, Tag} from '@/ee/shared/middleware/automation/api-platform';
import {useUpdateApiCollectionTagsMutation} from '@/ee/shared/mutations/automation/apiCollectionTags.mutations';
import {ApiCollectionTagKeys} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useDeleteApiCollectionMutation} from '@/ee/shared/mutations/automation/apiCollections.mutations';
import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import ProjectDeploymentDialog from '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import TagList from '@/shared/components/TagList';
import {PromotionResourceType, useEnvironmentsQuery} from '@/shared/middleware/graphql';
import {useEnableProjectDeploymentMutation} from '@/shared/mutations/automation/projectDeployments.mutations';
import {useGetProjectDeploymentQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {useQueryClient} from '@tanstack/react-query';
import {ChevronDownIcon} from 'lucide-react';
import {useCallback, useMemo, useRef, useState} from 'react';

interface ApiCollectionListItemProps {
    apiCollection: ApiCollection;
    tags?: Tag[];
}

const ApiCollectionListItem = ({apiCollection, tags}: ApiCollectionListItemProps) => {
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showApiEndpointDialog, setShowApiEndpointDialog] = useState(false);
    const [showChangeProjectVersionDialog, setShowChangeProjectVersionDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const setApiCollectionEnabled = useApiCollectionsEnabledStore(
        ({setApiCollectionEnabled}) => setApiCollectionEnabled
    );

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const endpointsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const apiCollectionTagIds = apiCollection.tags?.map((tag) => tag.id);

    const {data: projectDeployment} = useGetProjectDeploymentQuery(apiCollection.projectDeploymentId!);

    const environmentsQuery = useEnvironmentsQuery();

    const queryClient = useQueryClient();

    const updateApiCollectionTagsMutation = useUpdateApiCollectionTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            });
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionTagKeys.apiCollectionTags,
            });
        },
    });

    const deleteApiCollection = useDeleteApiCollectionMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            });

            setShowDeleteDialog(false);
        },
    });

    const enableProjectDeploymentMutation = useEnableProjectDeploymentMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            });
        },
    });

    const handleApiCollectionListItemClick = useCallback((event: React.MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '.dropdown-menu-item',
            '[data-radix-dropdown-menu-item]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
            'button',
            'input',
            'svg',
        ].join(', ');

        if (target.closest(interactiveSelectors)) {
            return;
        }

        if (endpointsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        endpointsCollapsibleTriggerRef.current?.click();
    }, []);

    const handleOnCheckedChange = (value: boolean) => {
        enableProjectDeploymentMutation.mutate(
            {
                enable: value,
                id: apiCollection.projectDeploymentId!,
            },
            {
                onSuccess: () => {
                    setApiCollectionEnabled(apiCollection.projectDeploymentId!, !apiCollection.enabled);
                    apiCollection!.enabled = !apiCollection.enabled;
                },
            }
        );
    };

    const endpointWorkflowUuids = useMemo(
        () => [...new Set(apiCollection.endpoints?.map((endpoint) => endpoint.workflowUuid) || [])],
        [apiCollection.endpoints]
    );

    const showPromoteToEnvironment = (environmentsQuery.data?.environments?.length ?? 0) >= 2;

    const handleOnProjectDeploymentDialogClose = () => {
        void queryClient
            .invalidateQueries({
                queryKey: ApiCollectionKeys.apiCollections,
            })
            .then(() => setShowChangeProjectVersionDialog(false));
    };

    return (
        <>
            <div
                className="flex w-full cursor-pointer items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover"
                onClick={(event) => handleApiCollectionListItemClick(event)}
                role="presentation"
            >
                <div className="flex flex-1 items-center py-3 group-data-[state='open']:border-none">
                    <div className="flex-1">
                        <div className="flex items-center justify-between">
                            <div className="flex w-full items-center justify-between">
                                {apiCollection.description ? (
                                    <Tooltip>
                                        <TooltipTrigger>
                                            <span className="mr-2 text-base font-semibold">{apiCollection.name}</span>
                                        </TooltipTrigger>

                                        <TooltipContent>{apiCollection.description}</TooltipContent>
                                    </Tooltip>
                                ) : (
                                    <span className="mr-2 text-base font-semibold">{apiCollection.name}</span>
                                )}
                            </div>
                        </div>

                        <div className="mt-2 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center">
                                <CollapsibleTrigger
                                    className="group mr-4 flex text-xs font-semibold text-content-neutral-secondary"
                                    ref={endpointsCollapsibleTriggerRef}
                                >
                                    <span className="mr-1">
                                        {apiCollection.endpoints?.length === 1
                                            ? `1 endpoint`
                                            : `${apiCollection.endpoints?.length} endpoints`}
                                    </span>

                                    <ChevronDownIcon className="size-4 duration-300 group-data-[state=open]:rotate-180" />
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    {apiCollection.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={apiCollection.id!}
                                            remainingTags={tags?.filter(
                                                (tag) => !apiCollectionTagIds?.includes(tag.id)
                                            )}
                                            tags={apiCollection.tags ?? []}
                                            updateTagsMutation={updateApiCollectionTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    className="flex space-x-1"
                                    label={`V${apiCollection.projectVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The project version</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-4">
                            <Switch checked={apiCollection.enabled} onCheckedChange={handleOnCheckedChange} />

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {apiCollection.lastModifiedDate ? (
                                        <span className="text-xs">
                                            {`Modified at ${apiCollection.lastModifiedDate?.toLocaleDateString()} ${apiCollection.lastModifiedDate?.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        '-'
                                    )}
                                </TooltipTrigger>

                                <TooltipContent>Last Updated Date</TooltipContent>
                            </Tooltip>
                        </div>

                        <ApiCollectionListItemDropDownMenu
                            apiCollectionId={apiCollection.id!}
                            onChangeProjectVersionClick={() => setShowChangeProjectVersionDialog(true)}
                            onDeleteClick={() => setShowDeleteDialog(true)}
                            onEditClick={() => setShowEditDialog(true)}
                            onNewEndpoint={() => setShowApiEndpointDialog(true)}
                            onPromoteClick={() => setShowPromotionDialog(true)}
                            showPromoteToEnvironment={showPromoteToEnvironment}
                        />
                    </div>
                </div>
            </div>

            {showDeleteDialog && (
                <AlertDialog
                    isPending={deleteApiCollection.isPending}
                    onCancel={() => setShowDeleteDialog(false)}
                    onConfirm={() => deleteApiCollection.mutate(apiCollection.id!)}
                    open={showDeleteDialog}
                />
            )}

            {showEditDialog && (
                <ApiCollectionDialog apiCollection={apiCollection} onClose={() => setShowEditDialog(false)} />
            )}

            {showApiEndpointDialog && !!apiCollection.id && (
                <ApiCollectionEndpointDialog
                    apiCollectionId={apiCollection.id!}
                    collectionVersion={apiCollection.collectionVersion!}
                    contextPath={apiCollection.contextPath!}
                    onClose={() => setShowApiEndpointDialog(false)}
                    projectId={apiCollection.projectId}
                    projectVersion={apiCollection.projectVersion}
                />
            )}

            {showChangeProjectVersionDialog && (
                <ProjectDeploymentDialog
                    changeProjectVersion={true}
                    filterWorkflowUuids={endpointWorkflowUuids}
                    onClose={handleOnProjectDeploymentDialogClose}
                    projectDeployment={projectDeployment}
                    redirectOnSubmit={false}
                />
            )}

            {showPromotionDialog && apiCollection.environmentId != null && (
                <EnvironmentPromotionDialog
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        queryClient.invalidateQueries({queryKey: ApiCollectionKeys.apiCollections});
                    }}
                    resourceType={PromotionResourceType.ApiCollection}
                    sourceEnvironmentId={apiCollection.environmentId}
                    sourceId={String(apiCollection.id!)}
                    sourceName={apiCollection.name}
                    workspaceId={currentWorkspaceId!}
                />
            )}
        </>
    );
};

export default ApiCollectionListItem;
