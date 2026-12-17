import AlertDialog from '@/components/AlertDialog';
import ApiCollectionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionDialog';
import ApiCollectionEndpointDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionEndpointDialog';
import ApiCollectionListItemDropDownMenu from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionListItemDropDownMenu';
import ApiCollectionProjectVersionDialog from '@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionProjectVersionDialog';
import {useApiCollectionsEnabledStore} from '@/ee/pages/automation/api-platform/api-collections/stores/useApiCollectionsEnabledStore';
import EnvironmentPromotionDialog from '@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog';
import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {useUpdateApiCollectionTagsMutation} from '@/ee/shared/mutations/automation/apiCollectionTags.mutations';
import {ApiCollectionTagKeys} from '@/ee/shared/mutations/automation/apiCollectionTags.queries';
import {useDeleteApiCollectionMutation} from '@/ee/shared/mutations/automation/apiCollections.mutations';
import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import {PromotionResourceType} from '@/shared/middleware/graphql';
import {useEnableProjectDeploymentMutation} from '@/shared/mutations/automation/projectDeployments.mutations';
import {useQueryClient} from '@tanstack/react-query';
import {useState} from 'react';

const useApiCollectionListItemActions = (apiCollection: ApiCollection, targetListPath: string) => {
    const [showApiEndpointDialog, setShowApiEndpointDialog] = useState(false);
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showProjectVersionDialog, setShowProjectVersionDialog] = useState(false);
    const [showPromotionDialog, setShowPromotionDialog] = useState(false);

    const setApiCollectionEnabled = useApiCollectionsEnabledStore(
        ({setApiCollectionEnabled}) => setApiCollectionEnabled
    );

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

    const apiCollectionTagIds = apiCollection.tags?.map((tag) => tag.id);

    const handleEnabledChange = (value: boolean) => {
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

    const menu = (
        <ApiCollectionListItemDropDownMenu
            apiCollectionId={apiCollection.id!}
            onDeleteClick={() => setShowDeleteDialog(true)}
            onEditClick={() => setShowEditDialog(true)}
            onNewEndpoint={() => setShowApiEndpointDialog(true)}
            onPromoteClick={() => setShowPromotionDialog(true)}
            onUpdateProjectVersionClick={() => setShowProjectVersionDialog(true)}
        />
    );

    const dialogs = (
        <>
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

            {showProjectVersionDialog && (
                <ApiCollectionProjectVersionDialog
                    apiCollection={apiCollection}
                    onClose={() => setShowProjectVersionDialog(false)}
                />
            )}

            {showPromotionDialog && apiCollection.environmentId != null && (
                <EnvironmentPromotionDialog
                    onClose={() => setShowPromotionDialog(false)}
                    onPromoted={() => {
                        void queryClient.invalidateQueries({queryKey: ApiCollectionKeys.apiCollections});
                    }}
                    resourceType={PromotionResourceType.ApiCollection}
                    sourceEnvironmentId={apiCollection.environmentId}
                    sourceId={String(apiCollection.id!)}
                    sourceName={apiCollection.name}
                    targetListPath={targetListPath}
                />
            )}
        </>
    );

    return {
        apiCollectionTagIds,
        dialogs,
        handleEnabledChange,
        isEnablePending: enableProjectDeploymentMutation.isPending,
        menu,
        updateApiCollectionTagsMutation,
    };
};

export default useApiCollectionListItemActions;
