import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import ApiConnectorEndpointDetailPanel from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel';
import ApiConnectorList from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorList';
import ApiConnectors2 from '@/ee/pages/settings/platform/api-connectors2/ApiConnectors2';
import ComponentPoliciesTab from '@/ee/pages/settings/platform/component-policies/ComponentPoliciesTab';
import ComponentVisibilityTab from '@/ee/pages/settings/platform/component-policies/components/ComponentVisibilityTab';
import AgentRulesTab from '@/ee/pages/settings/platform/components/components/AgentRulesTab';
import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import NewComponentMenu from '@/ee/pages/settings/platform/components/components/NewComponentMenu';
import CustomComponentList from '@/ee/pages/settings/platform/custom-components/components/CustomComponentList';
import CustomComponents2 from '@/ee/pages/settings/platform/custom-components2/CustomComponents2';
import {
    API_CONNECTORS_DOCUMENTATION_URL,
    CUSTOM_COMPONENTS_DOCUMENTATION_URL,
} from '@/pages/settings/settingsDocumentationUrls';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useApiConnectorsQuery, useCustomComponentsQuery} from '@/shared/middleware/graphql';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {Link2Icon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

export type ComponentsTabType = 'agent-rules' | 'api-connectors' | 'component-visibility' | 'custom' | 'policies';

interface ComponentsProps {
    tab: ComponentsTabType;
}

const Components = ({tab}: ComponentsProps) => {
    const isFeatureFlagEnabled = useFeatureFlagsStore();
    const tenantAdmin = useIsTenantAdmin();

    const navigate = useNavigate();

    const redesignedListsEnabled = isFeatureFlagEnabled('ff-7980');

    const {
        data: customComponentsData,
        error: customComponentsError,
        isLoading: customComponentsLoading,
    } = useCustomComponentsQuery(undefined, {enabled: tab === 'custom' && !redesignedListsEnabled});

    const {
        data: apiConnectorsData,
        error: apiConnectorsError,
        isLoading: apiConnectorsLoading,
    } = useApiConnectorsQuery(undefined, {enabled: tab === 'api-connectors' && !redesignedListsEnabled});

    const apiConnectors = apiConnectorsData?.apiConnectors;
    const customComponents = customComponentsData?.customComponents;

    const apiConnectorsEnabled = tenantAdmin && isFeatureFlagEnabled('ff-207');

    const visibleTabs: {label: string; value: ComponentsTabType}[] = [
        {label: 'Component Visibility', value: 'component-visibility'},
        {label: 'Custom Components', value: 'custom'},
        ...(apiConnectorsEnabled ? [{label: 'API Connectors', value: 'api-connectors' as const}] : []),
        ...(tenantAdmin ? [{label: 'Agent Rules', value: 'agent-rules' as const}] : []),
    ];

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    description="Extend the catalog with custom components and API connectors."
                    position="main"
                    right={tab !== 'agent-rules' && <NewComponentMenu />}
                    title="Components"
                />
            }
            leftSidebarOpen={false}
        >
            <Tabs className="size-full" onValueChange={(value) => navigate(`../${value}`)} value={tab}>
                <ComponentsTabToolbarProvider>
                    <div className="mx-6 mt-2 mb-2 flex min-h-9 flex-wrap items-center gap-x-4 gap-y-2">
                        <TabsList>
                            {visibleTabs.map(({label, value}) => (
                                <TabsTrigger key={value} value={value}>
                                    {label}

                                    {value === tab && <ComponentsTabCountSlot />}
                                </TabsTrigger>
                            ))}
                        </TabsList>

                        <ComponentsTabToolbarSlot />
                    </div>

                    <TabsContent value="policies">
                        <ComponentPoliciesTab />
                    </TabsContent>

                    <TabsContent className="flex flex-col" value="component-visibility">
                        <ComponentVisibilityTab />
                    </TabsContent>

                    <TabsContent className="flex flex-col" value="custom">
                        {redesignedListsEnabled ? (
                            <CustomComponents2 emptyStateActions={<NewComponentMenu />} />
                        ) : (
                            <PageLoader errors={[customComponentsError]} loading={customComponentsLoading}>
                                {customComponents && customComponents.length > 0 ? (
                                    <CustomComponentList customComponents={customComponents} />
                                ) : (
                                    <div className="flex flex-1 items-center justify-center">
                                        <EmptyState
                                            actions={<NewComponentMenu />}
                                            description="Upload a JavaScript or Python file, or a Java jar, to add your own component to the catalog."
                                            docsLink={{
                                                href: CUSTOM_COMPONENTS_DOCUMENTATION_URL,
                                                label: 'How custom components work',
                                            }}
                                            icon={<Link2Icon />}
                                            title="No Custom Components"
                                        />
                                    </div>
                                )}
                            </PageLoader>
                        )}
                    </TabsContent>

                    <TabsContent className="flex flex-col" value="api-connectors">
                        {redesignedListsEnabled ? (
                            <ApiConnectors2 emptyStateActions={<NewComponentMenu />} />
                        ) : (
                            <PageLoader errors={[apiConnectorsError]} loading={apiConnectorsLoading}>
                                {apiConnectors && apiConnectors.length > 0 ? (
                                    <ApiConnectorList apiConnectors={apiConnectors} />
                                ) : (
                                    <div className="flex flex-1 items-center justify-center">
                                        <EmptyState
                                            actions={<NewComponentMenu />}
                                            description="Turn any REST API into a component from its OpenAPI specification, built by hand, imported from a file or generated by AI."
                                            docsLink={{
                                                href: API_CONNECTORS_DOCUMENTATION_URL,
                                                label: 'How API connectors work',
                                            }}
                                            icon={<Link2Icon />}
                                            title="No API Connectors"
                                        />
                                    </div>
                                )}
                            </PageLoader>
                        )}

                        <ApiConnectorEndpointDetailPanel />
                    </TabsContent>

                    <TabsContent className="flex flex-col" value="agent-rules">
                        <AgentRulesTab />
                    </TabsContent>
                </ComponentsTabToolbarProvider>
            </Tabs>
        </LayoutContainer>
    );
};

export default Components;
