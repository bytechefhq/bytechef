import Button from '@/components/Button/Button';
import EmptyList from '@/components/EmptyList';
import PageLoader from '@/components/PageLoader';
import IntegrationInstanceConfigurationsEmptyState from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsEmptyState';
import IntegrationInstanceConfigurationsFilterTitle from '@/ee/pages/embedded/integration-instance-configurations/components/IntegrationInstanceConfigurationsFilterTitle';
import IntegrationInstanceConfigurationDialog from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-dialog/IntegrationInstanceConfigurationDialog';
import IntegrationInstanceConfigurationList from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/IntegrationInstanceConfigurationList';
import IntegrationInstanceConfigurationWorkflowExecutionsSheet from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-executions-sheet/IntegrationInstanceConfigurationWorkflowExecutionsSheet';
import {IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useGetIntegrationInstanceConfigurationTagsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurationTags.queries';
import {useGetIntegrationInstanceConfigurationsQuery} from '@/ee/shared/queries/embedded/integrationInstanceConfigurations.queries';
import {useGetIntegrationsQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import {WorkflowReadOnlyProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import ListGroupHeader from '@/shared/components/ListGroupHeader';
import {useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {useInitialLoadComplete} from '@/shared/hooks/useInitialLoadComplete';
import {useListArrival} from '@/shared/hooks/useListArrival';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import LeftSidebarFilterNav from '@/shared/layout/LeftSidebarFilterNav';
import {LeftSidebarNav, LeftSidebarNavItem} from '@/shared/layout/LeftSidebarNav';
import {useGetTaskDispatcherDefinitionsQuery} from '@/shared/queries/platform/taskDispatcherDefinitions.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {Settings2Icon, TagIcon} from 'lucide-react';
import {useMemo} from 'react';
import InlineSVG from 'react-inlinesvg';
import {useSearchParams} from 'react-router-dom';

export enum Type {
    Integration,
    Tag,
    UnifiedAPI,
}

const IntegrationInstanceConfigurations = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const [searchParams] = useSearchParams();

    const integrationId = searchParams.get('integrationId');
    const tagId = searchParams.get('tagId');

    const filterData: {id: number | string | undefined; type: Type} = {
        id: integrationId ? parseInt(integrationId) : tagId ? parseInt(tagId) : undefined,
        type: tagId ? Type.Tag : Type.Integration,
    };

    const canCreateConfiguration = useHasEmbeddedScope('INTEGRATION_INSTANCE_CONFIGURATION_CREATE');

    const ff_743 = useFeatureFlagsStore()('ff-743');

    const {data: actionTriggerComponentDefinitions} = useGetComponentDefinitionsQuery({
        actionDefinitions: true,
        triggerDefinitions: true,
    });

    const {
        data: componentDefinitions,
        error: componentDefinitionsError,
        isLoading: componentDefinitionsLoading,
    } = useGetComponentDefinitionsQuery({
        connectionDefinitions: true,
    });

    const {
        data: integrations,
        error: integrationsError,
        isLoading: integrationsLoading,
    } = useGetIntegrationsQuery({
        includeAllFields: true,
        integrationInstanceConfigurations: true,
    });

    const {
        data: integrationInstanceConfigurations,
        error: integrationInstanceConfigurationsError,
        isLoading: integrationInstanceConfigurationsLoading,
    } = useGetIntegrationInstanceConfigurationsQuery({
        environmentId: currentEnvironmentId,
        integrationId: searchParams.get('integrationId') ? parseInt(searchParams.get('integrationId')!) : undefined,
        tagId: searchParams.get('tagId') ? parseInt(searchParams.get('tagId')!) : undefined,
    });

    const initialLoadComplete = useInitialLoadComplete(integrationInstanceConfigurationsLoading);

    const integrationInstanceConfigurationMap: Map<number, IntegrationInstanceConfiguration[]> = new Map<
        number,
        IntegrationInstanceConfiguration[]
    >();

    if (integrationInstanceConfigurations) {
        for (const integrationInstanceConfiguration of integrationInstanceConfigurations) {
            let currentIntegrationInstanceConfigurations: IntegrationInstanceConfiguration[];

            if (integrationInstanceConfiguration.integration) {
                if (integrationInstanceConfigurationMap.has(integrationInstanceConfiguration.integrationId!)) {
                    currentIntegrationInstanceConfigurations = integrationInstanceConfigurationMap.get(
                        integrationInstanceConfiguration.integrationId!
                    )!;
                } else {
                    currentIntegrationInstanceConfigurations = [];
                }

                currentIntegrationInstanceConfigurations.push(integrationInstanceConfiguration);

                integrationInstanceConfigurationMap.set(
                    integrationInstanceConfiguration.integrationId!,
                    currentIntegrationInstanceConfigurations
                );
            }
        }
    }

    const {data: tags, error: tagsError, isLoading: tagsIsLoading} = useGetIntegrationInstanceConfigurationTagsQuery();

    const {data: taskDispatcherDefinitions} = useGetTaskDispatcherDefinitionsQuery();

    const listedConfigurationIds = useMemo(
        () =>
            integrationInstanceConfigurationsLoading
                ? undefined
                : (integrationInstanceConfigurations ?? [])
                      .filter((configuration) => !!configuration.integration)
                      .map((configuration) => configuration.id),
        [integrationInstanceConfigurations, integrationInstanceConfigurationsLoading]
    );

    const {arrivedId: arrivedConfigurationId} = useListArrival({
        itemIds: listedConfigurationIds,
        itemName: 'instance configuration',
        paramName: 'integrationInstanceConfigurationId',
    });

    const hasActiveFilter = !!integrationId || !!tagId;

    const isFirstRun = !hasActiveFilter && integrationInstanceConfigurations?.length === 0;

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    position="main"
                    right={
                        canCreateConfiguration &&
                        integrationInstanceConfigurations &&
                        integrationInstanceConfigurations?.length > 0 && (
                            <IntegrationInstanceConfigurationDialog
                                integrationInstanceConfiguration={
                                    {
                                        environmentId: currentEnvironmentId,
                                    } as IntegrationInstanceConfiguration
                                }
                                triggerNode={<Button label="New Configuration" />}
                            />
                        )
                    }
                    title={
                        (integrationInstanceConfigurations && integrationInstanceConfigurations.length > 0) ||
                        hasActiveFilter ? (
                            <IntegrationInstanceConfigurationsFilterTitle
                                filterData={filterData}
                                integrations={integrations}
                                tags={tags}
                            />
                        ) : (
                            isFirstRun && 'Configurations'
                        )
                    }
                />
            }
            leftSidebarBody={
                <>
                    <LeftSidebarFilterNav
                        items={(componentDefinitions ? (integrations ?? []) : []).map((integration) => ({
                            current: filterData?.id === integration.id && filterData.type === Type.Integration,
                            id: integration.id!,
                            name:
                                componentDefinitions?.find(
                                    (componentDefinition) => componentDefinition.name === integration.componentName!
                                )?.title ?? '',
                            toLink: `?integrationId=${integration.id}`,
                        }))}
                        leadItem={{
                            current: !filterData?.id && filterData.type === Type.Integration,
                            name: 'All Integrations',
                        }}
                        loading={componentDefinitionsLoading || integrationsLoading}
                        title="Integrations"
                    />

                    <LeftSidebarFilterNav
                        emptyMessage="No defined tags."
                        icon={<TagIcon className="mr-1 size-4" />}
                        items={(tags ?? []).map((tag) => ({
                            current: filterData?.id === tag.id && filterData.type === Type.Tag,
                            id: tag.id!,
                            name: tag.name,
                            toLink: `?tagId=${tag.id}`,
                        }))}
                        loading={tagsIsLoading}
                        title="Tags"
                    />

                    {ff_743 && (
                        <LeftSidebarNav
                            body={
                                <>
                                    <LeftSidebarNavItem
                                        item={{
                                            current:
                                                filterData?.id === 'accounting' && filterData.type === Type.UnifiedAPI,
                                            id: 'accounting',
                                            name: 'Accounting',
                                        }}
                                        toLink="?unifiedApiCategory=accounting"
                                    />

                                    <LeftSidebarNavItem
                                        item={{
                                            current:
                                                filterData?.id === 'commerce' && filterData.type === Type.UnifiedAPI,
                                            id: 'commerce',
                                            name: 'Commerce',
                                        }}
                                        toLink="?unifiedApiCategory=commerce"
                                    />

                                    <LeftSidebarNavItem
                                        item={{
                                            current: filterData?.id === 'crm' && filterData.type === Type.UnifiedAPI,
                                            id: 'crm',
                                            name: 'CRM',
                                        }}
                                        toLink="?unifiedApiCategory=crm"
                                    />
                                </>
                            }
                            title="Unified API"
                        />
                    )}
                </>
            }
            leftSidebarHeader={<Header position="sidebar" title="Configurations" />}
            leftSidebarHidden={!initialLoadComplete || isFirstRun}
            leftSidebarWidth="64"
        >
            <PageLoader
                errors={[
                    componentDefinitionsError,
                    integrationsError,
                    integrationInstanceConfigurationsError,
                    tagsError,
                ]}
                loading={
                    componentDefinitionsLoading ||
                    integrationsLoading ||
                    integrationInstanceConfigurationsLoading ||
                    tagsIsLoading
                }
            >
                {componentDefinitions &&
                integrationInstanceConfigurations &&
                integrationInstanceConfigurations?.length > 0 ? (
                    <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                        <WorkflowReadOnlyProvider
                            value={{
                                useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                            }}
                        >
                            {Array.from(integrationInstanceConfigurationMap.keys())?.map((integrationId) => {
                                const integration = integrations?.find(
                                    (currentIntegration) => currentIntegration.id === integrationId
                                );

                                return (
                                    integration &&
                                    tags && (
                                        <section key={integrationId}>
                                            <ListGroupHeader
                                                icon={
                                                    integration.icon ? (
                                                        <InlineSVG className="size-6 shrink-0" src={integration.icon} />
                                                    ) : (
                                                        <Settings2Icon aria-hidden="true" className="size-6 shrink-0" />
                                                    )
                                                }
                                                name={integration.name}
                                            />

                                            <IntegrationInstanceConfigurationList
                                                arrivedConfigurationId={arrivedConfigurationId}
                                                componentDefinitions={actionTriggerComponentDefinitions}
                                                integration={integration}
                                                integrationInstanceConfigurations={integrationInstanceConfigurationMap.get(
                                                    integrationId
                                                )!}
                                                showIntegrationIcon={false}
                                                showOpenInIntegration
                                                tags={tags}
                                                taskDispatcherDefinitions={taskDispatcherDefinitions}
                                            />
                                        </section>
                                    )
                                );
                            })}

                            <IntegrationInstanceConfigurationWorkflowExecutionsSheet />
                        </WorkflowReadOnlyProvider>
                    </div>
                ) : hasActiveFilter ? (
                    <EmptyList
                        icon={<Settings2Icon className="size-24 text-stroke-neutral-tertiary" />}
                        message="No instance configurations match the selected filter."
                        title="No Matching Instance Configurations"
                    />
                ) : canCreateConfiguration ? (
                    <IntegrationInstanceConfigurationsEmptyState />
                ) : (
                    <EmptyList
                        icon={<Settings2Icon className="size-24 text-stroke-neutral-tertiary" />}
                        message="There are no instance configurations yet."
                        title="No Instance Configurations"
                    />
                )}
            </PageLoader>
        </LayoutContainer>
    );
};

export default IntegrationInstanceConfigurations;
