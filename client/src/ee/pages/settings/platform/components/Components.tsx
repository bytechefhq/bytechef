import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import ApiConnectorEndpointDetailPanel from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorEndpointDetailPanel';
import ApiConnectorList from '@/ee/pages/settings/platform/api-connectors/components/ApiConnectorList';
import ApiConnectors2 from '@/ee/pages/settings/platform/api-connectors2/ApiConnectors2';
import ComponentPoliciesTab from '@/ee/pages/settings/platform/component-policies/ComponentPoliciesTab';
import ComponentVisibilityTab from '@/ee/pages/settings/platform/component-policies/components/ComponentVisibilityTab';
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
import BetaBadge from '@/shared/components/BetaBadge';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useApiConnectorsQuery, useCustomComponentsQuery} from '@/shared/middleware/graphql';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {Link2Icon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

export type ComponentsTabType = 'api-connectors' | 'component-visibility' | 'custom' | 'policies';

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

    const visibleTabs: {beta?: boolean; label: string; value: ComponentsTabType}[] = [
        {beta: true, label: 'Component Visibility', value: 'component-visibility'},
        {label: 'Custom Components', value: 'custom'},
        ...(tenantAdmin ? [{beta: true, label: 'API Connectors', value: 'api-connectors' as const}] : []),
    ];

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle={true}
                    description="Extend the catalog with custom components and API connectors."
                    position="main"
                    right={(tab === 'custom' || tab === 'api-connectors') && <NewComponentMenu />}
                    title="Components"
                />
            }
            leftSidebarOpen={false}
        >
            <Tabs className="size-full" onValueChange={(value) => navigate(`../${value}`)} value={tab}>
                <ComponentsTabToolbarProvider>
                    <div className="flex min-h-9 flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2 3xl:mx-auto 3xl:w-4/5">
                        <TabsList>
                            {visibleTabs.map(({beta, label, value}) => (
                                <TabsTrigger key={value} value={value}>
                                    {label}

                                    {beta && <BetaBadge className="ml-2" />}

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
                            <PageLoader
                                className="min-h-0 flex-1"
                                errors={[customComponentsError]}
                                loading={customComponentsLoading}
                            >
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
                            <PageLoader
                                className="min-h-0 flex-1"
                                errors={[apiConnectorsError]}
                                loading={apiConnectorsLoading}
                            >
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
                </ComponentsTabToolbarProvider>
            </Tabs>
        </LayoutContainer>
    );
};

export default Components;
