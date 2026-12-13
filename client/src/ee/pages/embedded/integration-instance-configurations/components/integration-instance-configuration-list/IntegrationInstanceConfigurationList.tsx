import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {Integration, IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {ReactNode, useEffect, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import IntegrationInstanceConfigurationWorkflowList from '../integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowList';
import IntegrationInstanceConfigurationListItem from './IntegrationInstanceConfigurationListItem';
import {useMcpWorkflowIdsByConfigurationId} from './useMcpWorkflowIdsByConfigurationId';

interface IntegrationInstanceConfigurationCollapsibleProps {
    arrived: boolean;
    children: ReactNode;
    divided: boolean;
    expandAll: boolean;
}

const IntegrationInstanceConfigurationCollapsible = ({
    arrived,
    children,
    divided,
    expandAll,
}: IntegrationInstanceConfigurationCollapsibleProps) => {
    const [open, setOpen] = useState(expandAll);

    useEffect(() => {
        if (arrived) {
            setOpen(true);
        }
    }, [arrived]);

    return (
        <Collapsible
            className={twMerge(
                divided ? 'group' : 'group mb-2 rounded border border-border/50 last:mb-0',
                arrived && LIST_ROW_ARRIVED_CLASS_NAME
            )}
            data-list-arrival={arrived || undefined}
            onOpenChange={setOpen}
            open={open}
        >
            {children}
        </Collapsible>
    );
};

const IntegrationInstanceConfigurationList = ({
    arrivedConfigurationId,
    componentDefinitions,
    divided = false,
    expandAll = false,
    integration,
    integrationInstanceConfigurations,
    showIntegrationIcon = true,
    showOpenInIntegration = false,
    showTags = true,
    tags,
    taskDispatcherDefinitions,
}: {
    arrivedConfigurationId?: string;
    componentDefinitions?: ComponentDefinitionBasic[];
    divided?: boolean;
    expandAll?: boolean;
    integration: Integration;
    integrationInstanceConfigurations: IntegrationInstanceConfiguration[];
    showIntegrationIcon?: boolean;
    showOpenInIntegration?: boolean;
    showTags?: boolean;
    tags: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}) => {
    const mcpWorkflowIdsByConfigurationId = useMcpWorkflowIdsByConfigurationId();

    return (
        <>
            {integrationInstanceConfigurations.length > 0 && (
                <div className={divided ? 'divide-y divide-stroke-neutral-primary' : undefined}>
                    {integrationInstanceConfigurations.map((integrationInstanceConfiguration) => {
                        const integrationTagIds = integrationInstanceConfiguration.tags?.map((tag) => tag.id);

                        if (!integration || !integration.id) {
                            return;
                        }

                        return (
                            <IntegrationInstanceConfigurationCollapsible
                                arrived={
                                    integrationInstanceConfiguration.id !== undefined &&
                                    String(integrationInstanceConfiguration.id) === arrivedConfigurationId
                                }
                                divided={divided}
                                expandAll={expandAll}
                                key={integrationInstanceConfiguration.id}
                            >
                                <IntegrationInstanceConfigurationListItem
                                    integrationInstanceConfiguration={integrationInstanceConfiguration}
                                    key={integrationInstanceConfiguration.id}
                                    remainingTags={tags?.filter((tag) => !integrationTagIds?.includes(tag.id))}
                                    showIntegrationIcon={showIntegrationIcon}
                                    showTags={showTags}
                                />

                                <CollapsibleContent className="pl-8">
                                    <IntegrationInstanceConfigurationWorkflowList
                                        componentDefinitions={componentDefinitions}
                                        componentName={integration.componentName}
                                        integrationId={integration.id}
                                        integrationInstanceConfigurationId={integrationInstanceConfiguration.id!}
                                        integrationInstanceConfigurationName={integrationInstanceConfiguration.name}
                                        integrationInstanceConfigurationWorkflows={
                                            integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows
                                        }
                                        integrationVersion={integrationInstanceConfiguration.integrationVersion!}
                                        mcpWorkflowIds={
                                            mcpWorkflowIdsByConfigurationId.get(integrationInstanceConfiguration.id!) ||
                                            new Set()
                                        }
                                        showOpenInIntegration={showOpenInIntegration}
                                        taskDispatcherDefinitions={taskDispatcherDefinitions}
                                    />
                                </CollapsibleContent>
                            </IntegrationInstanceConfigurationCollapsible>
                        );
                    })}
                </div>
            )}
        </>
    );
};

export default IntegrationInstanceConfigurationList;
