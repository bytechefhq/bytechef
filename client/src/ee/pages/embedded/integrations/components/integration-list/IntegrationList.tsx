import {Collapsible} from '@/components/ui/collapsible';
import IntegrationInstanceConfigurationsPanel from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsPanel';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import IntegrationListItem from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItem';
import {IntegrationListItemTabType} from '@/ee/pages/embedded/integrations/components/integration-list/IntegrationListItemTabs';
import {getIntegrationArrivalTab} from '@/ee/pages/embedded/integrations/utils/getIntegrationArrivalTab';
import {Integration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {LIST_ROW_ARRIVED_CLASS_NAME, useListArrival} from '@/shared/hooks/useListArrival';
import {useRetainedListState} from '@/shared/hooks/useRetainedListState';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {useCallback, useEffect, useMemo, useRef} from 'react';
import {useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import IntegrationWorkflowList from '../integration-workflow-list/IntegrationWorkflowList';

const getInitialOpenIntegrations = (
    searchParams: URLSearchParams,
    retainedOpenIntegrations?: Map<number, IntegrationListItemTabType>
) => {
    const openIntegrations = new Map<number, IntegrationListItemTabType>(retainedOpenIntegrations);

    const integrationId = Number(searchParams.get('integrationId'));

    if (integrationId && searchParams.get('tab') === 'configurations') {
        openIntegrations.set(integrationId, 'configurations');
    }

    return openIntegrations;
};

const IntegrationList = ({
    componentDefinitions,
    integrations,
    newlyCreatedIntegrationId,
    newlyCreatedIntegrationTab = 'workflows',
    tags,
    taskDispatcherDefinitions,
}: {
    componentDefinitions?: ComponentDefinitionBasic[];
    integrations: Integration[];
    newlyCreatedIntegrationId?: number;
    newlyCreatedIntegrationTab?: IntegrationListItemTabType;
    tags: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}) => {
    const [searchParams, setSearchParams] = useSearchParams();

    const [openIntegrations, setOpenIntegrations] = useRetainedListState<Map<number, IntegrationListItemTabType>>(
        'embeddedIntegrations',
        (retainedOpenIntegrations) => getInitialOpenIntegrations(searchParams, retainedOpenIntegrations)
    );

    const scrollToIntegrationIdRef = useRef<number | undefined>(
        searchParams.get('tab') === 'configurations'
            ? Number(searchParams.get('integrationId')) || undefined
            : undefined
    );

    const hasOpenConfigurationsTab = useMemo(
        () => Array.from(openIntegrations.values()).includes('configurations'),
        [openIntegrations]
    );

    const handleTabChange = useCallback(
        (integrationId: number, tab?: IntegrationListItemTabType) => {
            setOpenIntegrations((previousOpenIntegrations) => {
                const newOpenIntegrations = new Map(previousOpenIntegrations);

                if (tab) {
                    newOpenIntegrations.set(integrationId, tab);
                } else {
                    newOpenIntegrations.delete(integrationId);
                }

                return newOpenIntegrations;
            });
        },
        [setOpenIntegrations]
    );

    const integrationIds = useMemo(() => integrations.map((integration) => integration.id), [integrations]);

    const handleIntegrationArrive = (arrivedIntegrationId: string) => {
        const integration = integrations.find(
            (listedIntegration) => String(listedIntegration.id) === arrivedIntegrationId
        );

        if (!integration?.id) {
            return;
        }

        const tab = openIntegrations.get(integration.id) ?? getIntegrationArrivalTab(integration);

        if (tab) {
            handleTabChange(integration.id, tab);
        }
    };

    const {arrivedId: arrivedIntegrationId} = useListArrival({
        itemIds: integrationIds,
        itemName: 'integration',
        onArrive: handleIntegrationArrive,
        paramName: 'integrationId',
    });

    useEffect(() => {
        if (!searchParams.has('integrationId') && !searchParams.has('tab')) {
            return;
        }

        const remainingSearchParams = new URLSearchParams(searchParams);

        remainingSearchParams.delete('integrationId');
        remainingSearchParams.delete('tab');

        setSearchParams(remainingSearchParams, {replace: true});
    }, [searchParams, setSearchParams]);

    useEffect(() => {
        const scrollToIntegrationId = scrollToIntegrationIdRef.current;

        if (
            scrollToIntegrationId === undefined ||
            !integrations.some((integration) => integration.id === scrollToIntegrationId)
        ) {
            return;
        }

        scrollToIntegrationIdRef.current = undefined;

        document.querySelector(`[data-integration-id="${scrollToIntegrationId}"]`)?.scrollIntoView({block: 'start'});
    }, [integrations]);

    useEffect(() => {
        if (newlyCreatedIntegrationId) {
            handleTabChange(newlyCreatedIntegrationId, newlyCreatedIntegrationTab);
        }
    }, [handleTabChange, newlyCreatedIntegrationId, newlyCreatedIntegrationTab]);

    return (
        <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
            {integrations.map((integration) => {
                const activeTab = openIntegrations.get(integration.id!);
                const componentVersion = componentDefinitions
                    ? (componentDefinitions.find(
                          (componentDefinition) => componentDefinition.name === integration.componentName
                      )?.version ?? 1)
                    : undefined;
                const integrationTagIds = integration.tags?.map((tag) => tag.id);
                const arrived = integration.id !== undefined && String(integration.id) === arrivedIntegrationId;

                return (
                    <Collapsible
                        className={twMerge(
                            'group/integration mb-2 rounded border border-border/50',
                            arrived && LIST_ROW_ARRIVED_CLASS_NAME
                        )}
                        data-integration-id={integration.id}
                        data-list-arrival={arrived || undefined}
                        key={integration.id}
                        onOpenChange={(open) => handleTabChange(integration.id!, open ? 'workflows' : undefined)}
                        open={!!activeTab}
                    >
                        <IntegrationListItem
                            activeTab={activeTab}
                            componentVersion={componentVersion}
                            configurationsContent={
                                <IntegrationInstanceConfigurationsPanel enabled integration={integration} />
                            }
                            integration={integration}
                            key={integration.id}
                            onTabChange={(tab) => handleTabChange(integration.id!, tab)}
                            remainingTags={tags?.filter((tag) => !integrationTagIds?.includes(tag.id))}
                            workflowsContent={
                                <IntegrationWorkflowList
                                    componentDefinitions={componentDefinitions}
                                    integration={integration}
                                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                                />
                            }
                        />
                    </Collapsible>
                );
            })}

            {hasOpenConfigurationsTab && (
                <WorkflowReadOnlyProvider
                    value={{
                        useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                    }}
                >
                    <IntegrationInstanceConfigurationWorkflowExecutionsSheet />
                </WorkflowReadOnlyProvider>
            )}
        </div>
    );
};

export default IntegrationList;
