import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import {TemplateCard} from '@/pages/automation/templates/components/TemplateCard';
import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {OrganizationTemplateType, useOrganizationTemplatesQuery} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {keepPreviousData} from '@tanstack/react-query';
import {CircleAlertIcon, LayoutTemplateIcon} from 'lucide-react';
import {useId, useMemo} from 'react';

interface OrganizationTemplatesSectionProps {
    category: string;
    query: string;
    type: OrganizationTemplateType;
}

const OrganizationTemplatesSection = ({category, query, type}: OrganizationTemplatesSectionProps) => {
    const {catalogEnabled} = useTemplatesEnabled();

    const headingId = useId();

    const {data, isError, isLoading} = useOrganizationTemplatesQuery(
        {category: category || undefined, query: query || undefined, type},
        {placeholderData: keepPreviousData}
    );

    const organizationTemplates = data?.organizationTemplates ?? [];

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery(
        {actionDefinitions: true, clusterElementDefinitions: true, triggerDefinitions: true},
        organizationTemplates.length > 0
    );

    const iconsByComponentName = useMemo(
        () =>
            new Map<string, string | undefined>(
                (componentDefinitions ?? []).map(({icon, name}): [string, string | undefined] => [name, icon])
            ),
        [componentDefinitions]
    );

    const filtered = !!category || !!query;

    if (organizationTemplates.length > 0) {
        return (
            <section aria-labelledby={headingId}>
                <h2 className="mb-3 text-sm font-semibold text-content-neutral-primary" id={headingId}>
                    Your organization
                </h2>

                <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                    {organizationTemplates.map((organizationTemplate) => (
                        <TemplateCard
                            categories={organizationTemplate.categories}
                            description={organizationTemplate.description}
                            icons={organizationTemplate.componentNames
                                .map((componentName) => iconsByComponentName.get(componentName))
                                .filter((icon): icon is string => !!icon)}
                            key={organizationTemplate.uuid}
                            templateId={`organization/${organizationTemplate.uuid}`}
                            title={organizationTemplate.name}
                        />
                    ))}
                </div>
            </section>
        );
    }

    if (catalogEnabled) {
        return null;
    }

    if (isLoading) {
        return (
            <div className="grid grid-cols-1 gap-6 md:grid-cols-2 lg:grid-cols-3">
                <Skeleton className="h-60" />

                <Skeleton className="h-60" />

                <Skeleton className="h-60" />
            </div>
        );
    }

    if (isError) {
        return (
            <EmptyList
                icon={<CircleAlertIcon className="size-12 text-content-destructive-primary" />}
                title="Couldn't load your organization's templates"
            />
        );
    }

    return (
        <EmptyList
            icon={<LayoutTemplateIcon className="size-12 text-content-neutral-tertiary" />}
            message={filtered ? 'Try a different search term or category.' : undefined}
            title={filtered ? 'No matching templates' : 'No templates published for your organization yet'}
        />
    );
};

export default OrganizationTemplatesSection;
