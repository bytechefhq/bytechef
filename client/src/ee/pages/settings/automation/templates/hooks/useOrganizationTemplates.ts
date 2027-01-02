import {refreshOrganizationTemplateQueries} from '@/ee/shared/components/organization-templates/organizationTemplateUtils';
import {
    OrganizationTemplateType,
    OrganizationTemplatesQuery,
    useOrganizationTemplatesQuery,
    useRepublishOrganizationTemplateMutation,
    useUnpublishOrganizationTemplateMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useMemo, useState} from 'react';

export type OrganizationTemplateRowType = OrganizationTemplatesQuery['organizationTemplates'][number];

export const useOrganizationTemplates = () => {
    const [editedTemplate, setEditedTemplate] = useState<OrganizationTemplateRowType>();
    const [unpublishedTemplate, setUnpublishedTemplate] = useState<OrganizationTemplateRowType>();

    const queryClient = useQueryClient();

    const projectTemplatesQuery = useOrganizationTemplatesQuery({type: OrganizationTemplateType.Project}, {retry: 1});
    const workflowTemplatesQuery = useOrganizationTemplatesQuery({type: OrganizationTemplateType.Workflow}, {retry: 1});

    const republishMutation = useRepublishOrganizationTemplateMutation({
        onSettled: (_data, _error, {uuid}) => refreshOrganizationTemplateQueries(queryClient, uuid),
    });

    const unpublishMutation = useUnpublishOrganizationTemplateMutation({
        onSettled: async (_data, _error, {uuid}) => {
            await refreshOrganizationTemplateQueries(queryClient, uuid);

            setUnpublishedTemplate(undefined);
        },
    });

    const organizationTemplates = useMemo(
        () =>
            [
                ...(projectTemplatesQuery.data?.organizationTemplates ?? []),
                ...(workflowTemplatesQuery.data?.organizationTemplates ?? []),
            ].sort((template, otherTemplate) => template.name.localeCompare(otherTemplate.name)),
        [projectTemplatesQuery.data, workflowTemplatesQuery.data]
    );

    const isError = projectTemplatesQuery.isError || workflowTemplatesQuery.isError;

    const handleTryAgainClick = () => {
        void projectTemplatesQuery.refetch();
        void workflowTemplatesQuery.refetch();
    };

    const handleRepublishClick = (organizationTemplate: OrganizationTemplateRowType) =>
        republishMutation.mutate({uuid: organizationTemplate.uuid});

    const handleUnpublishConfirm = () => {
        if (unpublishedTemplate) {
            unpublishMutation.mutate({uuid: unpublishedTemplate.uuid});
        }
    };

    useEffect(() => {
        if (isError) {
            setUnpublishedTemplate(undefined);
        }
    }, [isError]);

    return {
        editedTemplate,
        handleRepublishClick,
        handleTryAgainClick,
        handleUnpublishConfirm,
        isError,
        isLoading: projectTemplatesQuery.isPending || workflowTemplatesQuery.isPending,
        isTryAgainPending: isError && (projectTemplatesQuery.isFetching || workflowTemplatesQuery.isFetching),
        isUnpublishPending: unpublishMutation.isPending,
        organizationTemplates,
        republishingUuid: republishMutation.isPending ? republishMutation.variables.uuid : undefined,
        setEditedTemplate,
        setUnpublishedTemplate,
        unpublishedTemplate,
    };
};
