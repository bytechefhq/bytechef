import {refreshOrganizationTemplateQueries} from '@/ee/shared/components/organization-templates/organizationTemplateUtils';
import {useOrganizationTemplateDetails} from '@/ee/shared/components/organization-templates/useOrganizationTemplateDetails';
import {
    OrganizationTemplateType,
    useOrganizationTemplateBySourceQuery,
    useOrganizationTemplatePublishRefusalQuery,
    usePublishProjectOrganizationTemplateMutation,
    usePublishWorkflowOrganizationTemplateMutation,
    useRepublishOrganizationTemplateMutation,
    useUnpublishOrganizationTemplateMutation,
    useUpdateOrganizationTemplateMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useState} from 'react';

interface UseOrganizationTemplatePublishDialogProps {
    defaultName: string;
    projectId: number;
    type: OrganizationTemplateType;
    workflowUuid?: string;
}

export const useOrganizationTemplatePublishDialog = ({
    defaultName,
    projectId,
    type,
    workflowUuid,
}: UseOrganizationTemplatePublishDialogProps) => {
    const [showUnpublishAlertDialog, setShowUnpublishAlertDialog] = useState(false);

    const queryClient = useQueryClient();

    const source = {projectId: String(projectId), type, workflowUuid};

    const {
        data: organizationTemplateData,
        isError: isOrganizationTemplateError,
        isFetching: isOrganizationTemplateFetching,
        isPending: isOrganizationTemplatePending,
        refetch: refetchOrganizationTemplate,
    } = useOrganizationTemplateBySourceQuery(source, {gcTime: 0, retry: 1});

    const {data: publishRefusalData, isPending: isPublishRefusalPending} = useOrganizationTemplatePublishRefusalQuery(
        source,
        {gcTime: 0, retry: 1}
    );

    const organizationTemplate = organizationTemplateData?.organizationTemplateBySource ?? undefined;
    const publishRefusalReason = publishRefusalData?.organizationTemplatePublishRefusal ?? undefined;

    const {
        categoryOptions,
        details,
        handleDetailsChange,
        hasUnsavedDetails,
        isDetailsValid,
        isNameTooLong,
        resetDetails,
    } = useOrganizationTemplateDetails({defaultName, organizationTemplate});

    const refreshQueries = (uuid?: string) => refreshOrganizationTemplateQueries(queryClient, uuid);

    const handleDetailsSaved = async (uuid: string) => {
        await refreshQueries(uuid);

        resetDetails();
    };

    const publishProjectMutation = usePublishProjectOrganizationTemplateMutation({
        onError: () => refreshQueries(),
        onSuccess: ({publishProjectOrganizationTemplate}) => handleDetailsSaved(publishProjectOrganizationTemplate),
    });

    const publishWorkflowMutation = usePublishWorkflowOrganizationTemplateMutation({
        onError: () => refreshQueries(),
        onSuccess: ({publishWorkflowOrganizationTemplate}) => handleDetailsSaved(publishWorkflowOrganizationTemplate),
    });

    const republishMutation = useRepublishOrganizationTemplateMutation({
        onSettled: (_data, _error, {uuid}) => refreshQueries(uuid),
    });

    const unpublishMutation = useUnpublishOrganizationTemplateMutation({
        onSettled: async (_data, error, {uuid}) => {
            await refreshQueries(uuid);

            setShowUnpublishAlertDialog(false);

            if (!error) {
                resetDetails();
            }
        },
    });

    const updateMutation = useUpdateOrganizationTemplateMutation({
        onError: (_error, {uuid}) => refreshQueries(uuid),
        onSuccess: (_data, {uuid}) => handleDetailsSaved(uuid),
    });

    const isPublishPending = publishProjectMutation.isPending || publishWorkflowMutation.isPending;
    const isRepublishPending = republishMutation.isPending;
    const isUnpublishPending = unpublishMutation.isPending;
    const isUpdatePending = updateMutation.isPending;

    const isMutationPending = isPublishPending || isRepublishPending || isUnpublishPending || isUpdatePending;

    const isSourcePublishable = !isPublishRefusalPending && !publishRefusalReason;

    const handlePublishClick = () => {
        if (type === OrganizationTemplateType.Project) {
            publishProjectMutation.mutate({...details, projectId: source.projectId});
        } else if (workflowUuid) {
            publishWorkflowMutation.mutate({...details, projectId: source.projectId, workflowUuid});
        }
    };

    const handleRepublishClick = () => {
        if (organizationTemplate) {
            republishMutation.mutate({uuid: organizationTemplate.uuid});
        }
    };

    const handleSaveDetailsClick = () => {
        if (organizationTemplate) {
            updateMutation.mutate({...details, uuid: organizationTemplate.uuid});
        }
    };

    const handleUnpublishConfirm = () => {
        if (organizationTemplate) {
            unpublishMutation.mutate({uuid: organizationTemplate.uuid});
        }
    };

    useEffect(() => {
        if (isOrganizationTemplateError) {
            setShowUnpublishAlertDialog(false);
        }
    }, [isOrganizationTemplateError]);

    return {
        canPublish: isSourcePublishable && isDetailsValid && !isMutationPending,
        canRepublish:
            isSourcePublishable && !!organizationTemplate?.republishable && !hasUnsavedDetails && !isMutationPending,
        canSaveDetails: hasUnsavedDetails && isDetailsValid && !isMutationPending,
        categoryOptions,
        details,
        handleDetailsChange,
        handlePublishClick,
        handleRepublishClick,
        handleSaveDetailsClick,
        handleTryAgainClick: () => void refetchOrganizationTemplate(),
        handleUnpublishConfirm,
        hasUnsavedDetails,
        isLoadError: isOrganizationTemplateError,
        isLoading: isOrganizationTemplatePending,
        isMutationPending,
        isNameTooLong,
        isPublishPending,
        isRepublishPending,
        isTryAgainPending: isOrganizationTemplateError && isOrganizationTemplateFetching,
        isUnpublishPending,
        isUpdatePending,
        organizationTemplate,
        publishRefusalReason,
        setShowUnpublishAlertDialog,
        showUnpublishAlertDialog,
    };
};
