import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import OrganizationTemplatesSection from '@/ee/pages/automation/templates/components/OrganizationTemplatesSection';
import {useOrganizationTemplates} from '@/ee/pages/automation/templates/hooks/useOrganizationTemplates';
import TemplateRetryButton from '@/pages/automation/template/components/TemplateRetryButton';
import {getLoadErrorMessage} from '@/pages/automation/template/utils/getLoadErrorMessage';
import {TemplateCard} from '@/pages/automation/templates/components/TemplateCard';
import TemplatesLayoutContainer from '@/pages/automation/templates/components/layout-container/TemplatesLayoutContainer';
import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {useTemplatesFilters} from '@/pages/automation/templates/hooks/useTemplatesFilters';
import EEVersion from '@/shared/edition/EEVersion';
import {OrganizationTemplateType, usePreBuiltWorkflowTemplatesQuery} from '@/shared/middleware/graphql';
import {CircleAlertIcon, LayoutTemplateIcon} from 'lucide-react';

const WorkflowTemplates = () => {
    const {catalogEnabled} = useTemplatesEnabled();
    const {category, query} = useTemplatesFilters();

    const {
        data: {preBuiltWorkflowTemplates} = {},
        error,
        isError: isQueryError,
        isFetching,
        isLoading,
        refetch,
    } = usePreBuiltWorkflowTemplatesQuery(
        {
            category,
            query,
        },
        {enabled: catalogEnabled, retry: 1}
    );

    const {
        allOrganizationTemplates,
        isError: isOrganizationTemplatesError,
        isFetching: isOrganizationTemplatesFetching,
        isLoading: isOrganizationTemplatesLoading,
        organizationTemplates,
        refetch: refetchOrganizationTemplates,
    } = useOrganizationTemplates({category, query, type: OrganizationTemplateType.Workflow});

    const isError = isQueryError && !preBuiltWorkflowTemplates;
    const filtered = !!category || !!query;
    const workflowTemplates = preBuiltWorkflowTemplates ?? [];
    const hasTemplates = workflowTemplates.length > 0;
    const noTemplates = !isLoading && !isError && !hasTemplates && organizationTemplates.length === 0;
    const showSkeletons = isLoading || (catalogEnabled && noTemplates && isOrganizationTemplatesLoading);

    return (
        <TemplatesLayoutContainer searchPlaceholder="Search workflows..." title="Explore Workflow Templates">
            <EEVersion hidden>
                <div className="mb-12 empty:hidden">
                    <OrganizationTemplatesSection
                        hasOrganizationTemplates={allOrganizationTemplates.length > 0}
                        isError={isOrganizationTemplatesError}
                        isFetching={isOrganizationTemplatesFetching}
                        isLoading={isOrganizationTemplatesLoading}
                        onRetry={refetchOrganizationTemplates}
                        organizationTemplates={organizationTemplates}
                    />
                </div>
            </EEVersion>

            {showSkeletons && (
                <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                    <Skeleton className="h-60 w-96" />

                    <Skeleton className="h-60 w-96" />

                    <Skeleton className="h-60 w-96" />
                </div>
            )}

            {isError && (
                <EmptyList
                    button={<TemplateRetryButton isFetching={isFetching} onRetry={() => void refetch()} />}
                    icon={<CircleAlertIcon className="size-12 text-content-destructive-primary" />}
                    message={getLoadErrorMessage(error)}
                    title="Couldn't load workflow templates"
                />
            )}

            {!isLoading && hasTemplates && (
                <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                    {workflowTemplates.map((template) => {
                        const icons = template.components
                            .map((component) => component.icon)
                            .filter((icon): icon is string => icon != null);

                        return (
                            <TemplateCard
                                authorName={template.authorName}
                                categories={template.categories}
                                description={template.workflow.description}
                                icons={icons}
                                key={template.id}
                                templateId={template.id!}
                                title={template.workflow.label}
                            />
                        );
                    })}
                </div>
            )}

            {catalogEnabled && noTemplates && !isOrganizationTemplatesLoading && !isOrganizationTemplatesError && (
                <EmptyList
                    icon={<LayoutTemplateIcon className="size-12 text-content-neutral-tertiary" />}
                    message={
                        filtered
                            ? 'Try a different search term or category.'
                            : 'There are no workflow templates available to import yet.'
                    }
                    title={filtered ? 'No matching workflow templates' : 'No workflow templates'}
                />
            )}
        </TemplatesLayoutContainer>
    );
};

export default WorkflowTemplates;
