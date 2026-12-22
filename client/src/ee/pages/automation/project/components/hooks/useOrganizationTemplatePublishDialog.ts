import {TEMPLATE_CATEGORIES} from '@/pages/automation/templates/constants/templateCategories';
import {
    OrganizationTemplateType,
    TemplateSource,
    useOrganizationTemplateBySourceQuery,
    useOrganizationTemplatePublishRefusalQuery,
    usePublishProjectOrganizationTemplateMutation,
    usePublishWorkflowOrganizationTemplateMutation,
    useRepublishOrganizationTemplateMutation,
    useUnpublishOrganizationTemplateMutation,
    useUpdateOrganizationTemplateMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useMemo, useState} from 'react';

const MAX_NAME_LENGTH = 256;

interface TemplateDetailsI {
    categories: string[];
    description: string;
    name: string;
}

interface UseOrganizationTemplatePublishDialogProps {
    defaultName: string;
    projectId: number;
    type: OrganizationTemplateType;
    workflowUuid?: string;
}

const hasSameCategories = (categories: string[], otherCategories: string[]) =>
    categories.length === otherCategories.length && categories.every((category) => otherCategories.includes(category));

export const useOrganizationTemplatePublishDialog = ({
    defaultName,
    projectId,
    type,
    workflowUuid,
}: UseOrganizationTemplatePublishDialogProps) => {
    const [editedDetails, setEditedDetails] = useState<Partial<TemplateDetailsI>>({});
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

    const refreshQueries = (uuid?: string) => {
        const queryKeys: unknown[][] = [
            ['organizationTemplateBySource'],
            ['organizationTemplatePublishRefusal'],
            ['organizationTemplates'],
        ];

        if (uuid) {
            queryKeys.push(
                ['organizationTemplate', {uuid}],
                ['projectTemplate', {id: uuid, source: TemplateSource.Organization}],
                ['workflowTemplate', {id: uuid, source: TemplateSource.Organization}]
            );
        }

        return Promise.all(queryKeys.map((queryKey) => queryClient.invalidateQueries({queryKey})));
    };

    const handleDetailsSaved = async (uuid: string) => {
        await refreshQueries(uuid);

        setEditedDetails({});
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
                setEditedDetails({});
            }
        },
    });

    const updateMutation = useUpdateOrganizationTemplateMutation({
        onError: (_error, {uuid}) => refreshQueries(uuid),
        onSuccess: (_data, {uuid}) => handleDetailsSaved(uuid),
    });

    const organizationTemplate = organizationTemplateData?.organizationTemplateBySource ?? undefined;
    const publishRefusalReason = publishRefusalData?.organizationTemplatePublishRefusal ?? undefined;

    const details: TemplateDetailsI = {
        categories: editedDetails.categories ?? organizationTemplate?.categories ?? [],
        description: editedDetails.description ?? organizationTemplate?.description ?? '',
        name: editedDetails.name ?? organizationTemplate?.name ?? defaultName,
    };

    const isNameTooLong = details.name.length > MAX_NAME_LENGTH;
    const isDetailsValid = !!details.name.trim() && !isNameTooLong && !!details.description.trim();

    const hasUnsavedDetails =
        !!organizationTemplate &&
        (details.name !== organizationTemplate.name ||
            details.description !== organizationTemplate.description ||
            !hasSameCategories(details.categories, organizationTemplate.categories));

    const isPublishPending = publishProjectMutation.isPending || publishWorkflowMutation.isPending;
    const isRepublishPending = republishMutation.isPending;
    const isUnpublishPending = unpublishMutation.isPending;
    const isUpdatePending = updateMutation.isPending;

    const isMutationPending = isPublishPending || isRepublishPending || isUnpublishPending || isUpdatePending;

    const isSourcePublishable = !isPublishRefusalPending && !publishRefusalReason;

    const templateCategories = organizationTemplate?.categories;

    const categoryOptions = useMemo(() => {
        const options = TEMPLATE_CATEGORIES.filter(({id}) => id !== 'all').map(({id, label}) => ({label, value: id}));

        const unknownCategories = (templateCategories ?? []).filter(
            (category) => !options.some(({value}) => value === category)
        );

        return [...options, ...unknownCategories.map((category) => ({label: category, value: category}))];
    }, [templateCategories]);

    const handleDetailsChange = (changedDetails: Partial<TemplateDetailsI>) =>
        setEditedDetails((currentDetails) => ({...currentDetails, ...changedDetails}));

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
        maxNameLength: MAX_NAME_LENGTH,
        organizationTemplate,
        publishRefusalReason,
        setShowUnpublishAlertDialog,
        showUnpublishAlertDialog,
    };
};
