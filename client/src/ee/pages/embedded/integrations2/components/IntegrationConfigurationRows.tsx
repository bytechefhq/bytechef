import {useMcpWorkflowIdsByConfigurationId} from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/useMcpWorkflowIdsByConfigurationId';
import ConfigurationRow from '@/ee/pages/embedded/integration-instance-configurations2/components/ConfigurationRow';
import {useLatestPublishedIntegrationVersions} from '@/ee/pages/embedded/integration-instance-configurations2/hooks/useLatestPublishedIntegrationVersions';
import {IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

interface IntegrationConfigurationRowsProps {
    componentDefinitions?: ComponentDefinitionBasic[];
    configurations: IntegrationInstanceConfiguration[];
    embedded?: boolean;
    tags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const IntegrationConfigurationRows = ({
    componentDefinitions,
    configurations,
    embedded = true,
    tags,
    taskDispatcherDefinitions,
}: IntegrationConfigurationRowsProps) => {
    const [closedConfigurationIds, setClosedConfigurationIds] = useState<Set<number>>(() => new Set());

    const latestPublishedVersions = useLatestPublishedIntegrationVersions(configurations);

    const mcpWorkflowIdsByConfigurationId = useMcpWorkflowIdsByConfigurationId();

    const handleOpenChange = (configurationId: number, open: boolean) =>
        setClosedConfigurationIds((previousClosedConfigurationIds) => {
            const nextClosedConfigurationIds = new Set(previousClosedConfigurationIds);

            if (open) {
                nextClosedConfigurationIds.delete(configurationId);
            } else {
                nextClosedConfigurationIds.add(configurationId);
            }

            return nextClosedConfigurationIds;
        });

    return (
        <ul
            aria-label="Configurations"
            className={twMerge(
                '@container/list2',
                !embedded && 'shrink-0 overflow-hidden rounded-md border border-stroke-neutral-secondary'
            )}
        >
            {configurations.map((configuration) => {
                const configurationTagIds = configuration.tags?.map((tag) => tag.id);

                return (
                    <ConfigurationRow
                        componentDefinitions={componentDefinitions}
                        configuration={configuration}
                        embedded={embedded}
                        key={configuration.id}
                        latestPublishedVersion={
                            configuration.integrationId !== undefined
                                ? latestPublishedVersions.get(configuration.integrationId)
                                : undefined
                        }
                        mcpWorkflowIds={mcpWorkflowIdsByConfigurationId.get(configuration.id!)}
                        nested
                        onOpenChange={(open) => handleOpenChange(configuration.id!, open)}
                        open={!closedConfigurationIds.has(configuration.id!)}
                        remainingTags={tags?.filter((tag) => !configurationTagIds?.includes(tag.id))}
                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                    />
                );
            })}
        </ul>
    );
};

export default IntegrationConfigurationRows;
