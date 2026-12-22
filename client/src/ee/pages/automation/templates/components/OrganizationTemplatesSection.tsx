import EmptyList from '@/components/EmptyList';
import {Skeleton} from '@/components/ui/skeleton';
import {OrganizationTemplateItemType} from '@/ee/pages/automation/templates/hooks/useOrganizationTemplates';
import TemplateRetryButton from '@/pages/automation/template/components/TemplateRetryButton';
import {TemplateCard} from '@/pages/automation/templates/components/TemplateCard';
import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {CircleAlertIcon, LayoutTemplateIcon} from 'lucide-react';
import {useId, useMemo} from 'react';

interface OrganizationTemplatesSectionProps {
    hasOrganizationTemplates: boolean;
    isError: boolean;
    isFetching: boolean;
    isLoading: boolean;
    onRetry: () => void;
    organizationTemplates: OrganizationTemplateItemType[];
}

const OrganizationTemplatesSection = ({
    hasOrganizationTemplates,
    isError,
    isFetching,
    isLoading,
    onRetry,
    organizationTemplates,
}: OrganizationTemplatesSectionProps) => {
    const {catalogEnabled} = useTemplatesEnabled();

    const headingId = useId();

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

    if (isError) {
        return (
            <section aria-labelledby={headingId}>
                <h2 className="mb-3 text-sm font-semibold text-content-neutral-primary" id={headingId}>
                    Your organization
                </h2>

                <EmptyList
                    button={<TemplateRetryButton isFetching={isFetching} onRetry={onRetry} />}
                    icon={<CircleAlertIcon className="size-12 text-content-destructive-primary" />}
                    title="Couldn't load your organization's templates"
                />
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

    return (
        <EmptyList
            icon={<LayoutTemplateIcon className="size-12 text-content-neutral-tertiary" />}
            message={hasOrganizationTemplates ? 'Try a different search term or category.' : undefined}
            title={
                hasOrganizationTemplates ? 'No matching templates' : 'No templates published for your organization yet'
            }
        />
    );
};

export default OrganizationTemplatesSection;
