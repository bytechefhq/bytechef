import PageLoader from '@/components/PageLoader';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import {AUTHORITIES} from '@/shared/constants';
import EEVersion from '@/shared/edition/EEVersion';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    ManagementMcpServerUrlQuery,
    ManagementMcpToolAreaId,
    ManagementMcpToolSectionId,
    useManagementMcpServerCanonicalUrlQuery,
    useManagementMcpServerUrlQuery,
    useUpdateManagementMcpServerUrlMutation,
} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';
import {
    AppWindowIcon,
    ArrowUpRightIcon,
    BlocksIcon,
    BookOpenIcon,
    BotIcon,
    FileIcon,
    FolderIcon,
    GlobeIcon,
    LayersIcon,
    type LucideIcon,
    PuzzleIcon,
    RefreshCwIcon,
    ServerIcon,
    TableIcon,
    WorkflowIcon,
} from 'lucide-react';
import {useMemo, useState} from 'react';
import {Link} from 'react-router-dom';

import AppsInClaude from './components/AppsInClaude';
import ManagementMcpToolGroupList from './components/ManagementMcpToolGroupList';
import ManagementMcpToolGroupSheet from './components/ManagementMcpToolGroupSheet';
import useManagementMcpTools from './hooks/useManagementMcpTools';

const ADMIN_SCRIPT_API_KEY_ALTERNATIVE =
    'an admin API key created under Settings → Admin API Keys, for administration scripts';

const AUTOMATION_API_KEY_SOURCE =
    'your own workspace API key created under Settings → API Keys (a Development key is best for building workflows)';

const EMBEDDED_API_KEY_SOURCE =
    'an Embedded API key created under Settings → API Keys (it reaches only the Embedded integration and automation tools, in its own environment)';

const AREA_ICONS: Record<ManagementMcpToolAreaId, LucideIcon> = {
    [ManagementMcpToolAreaId.AiAgents]: BotIcon,
    [ManagementMcpToolAreaId.ApiPlatform]: GlobeIcon,
    [ManagementMcpToolAreaId.AssetFiles]: FileIcon,
    [ManagementMcpToolAreaId.BytechefApps]: AppWindowIcon,
    [ManagementMcpToolAreaId.Core]: FolderIcon,
    [ManagementMcpToolAreaId.CustomComponents]: PuzzleIcon,
    [ManagementMcpToolAreaId.DataSyncs]: RefreshCwIcon,
    [ManagementMcpToolAreaId.DataTables]: TableIcon,
    [ManagementMcpToolAreaId.KnowledgeBases]: BookOpenIcon,
    [ManagementMcpToolAreaId.McpAndA2AServers]: ServerIcon,
};

const SECTION_ICONS: Record<ManagementMcpToolSectionId, LucideIcon> = {
    [ManagementMcpToolSectionId.Automation]: WorkflowIcon,
    [ManagementMcpToolSectionId.Embedded]: BlocksIcon,
    [ManagementMcpToolSectionId.Platform]: LayersIcon,
};

const MANAGEMENT_MCP_CONNECTIONS_PATH = '/settings/registered-clients?scope=mcp:management';

const MANAGEMENT_MCP_SERVER_URL_QUERY_KEY = ['managementMcpServerUrl'];

const McpServer = () => {
    const [openCategoryId, setOpenCategoryId] = useState<string | undefined>(undefined);

    const currentType = usePlatformTypeStore((state) => state.currentType);

    const externalIssuer = useApplicationInfoStore((state) => state.oauth2.resourceServer.externalIssuer);

    const tenantAdmin = useAuthenticationStore((state) => !!state.account?.authorities?.includes(AUTHORITIES.ADMIN));

    const queryClient = useQueryClient();

    const {error, isLoading, sections, setAreaEnabled, setSectionEnabled, setToolEnabled} = useManagementMcpTools();

    const showSecretUrl = externalIssuer && tenantAdmin;

    const {data: canonicalUrlData} = useManagementMcpServerCanonicalUrlQuery();

    const {data: secretUrlData} = useManagementMcpServerUrlQuery(undefined, {enabled: showSecretUrl});

    const updateManagementMcpServerUrlMutation = useUpdateManagementMcpServerUrlMutation({
        onSuccess: (data) => {
            queryClient.setQueryData<ManagementMcpServerUrlQuery>(MANAGEMENT_MCP_SERVER_URL_QUERY_KEY, {
                managementMcpServerUrl: data.updateManagementMcpServerUrl,
            });
        },
    });

    const embedded = currentType === PlatformType.EMBEDDED;

    const canonicalUrl = canonicalUrlData?.managementMcpServerCanonicalUrl;

    const secretUrl = showSecretUrl ? secretUrlData?.managementMcpServerUrl : undefined;

    const automationSection = useMemo(
        () => sections.find((section) => section.id === ManagementMcpToolSectionId.Automation),
        [sections]
    );

    const areas = useMemo(() => automationSection?.areas || [], [automationSection]);

    const openCategory = useMemo(
        () => [...sections, ...areas].find((category) => category.id === openCategoryId),
        [areas, openCategoryId, sections]
    );

    return (
        <LayoutContainer header={<Header centerTitle position="main" title="MCP Server" />} leftSidebarOpen={false}>
            <Tabs className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5" defaultValue="connect">
                <div className="flex items-center gap-4 pb-4">
                    <TabsList>
                        <TabsTrigger value="connect">Connect</TabsTrigger>

                        <TabsTrigger value="tools">Tools</TabsTrigger>
                    </TabsList>

                    {tenantAdmin && (
                        <EEVersion hidden>
                            <Link
                                className="flex items-center gap-1 text-sm font-medium text-content-neutral-secondary hover:text-content-neutral-primary"
                                to={MANAGEMENT_MCP_CONNECTIONS_PATH}
                            >
                                Connections
                                <ArrowUpRightIcon className="size-4" />
                            </Link>
                        </EEVersion>
                    )}
                </div>

                <TabsContent className="space-y-8" value="connect">
                    {canonicalUrl && (
                        <McpConnectPanel
                            apiKeyAlternative={ADMIN_SCRIPT_API_KEY_ALTERNATIVE}
                            apiKeySource={embedded ? EMBEDDED_API_KEY_SOURCE : AUTOMATION_API_KEY_SOURCE}
                            bytechefSkills={!embedded}
                            mcpServerUrl={canonicalUrl}
                            sensitive={false}
                        />
                    )}

                    {canonicalUrl && !embedded && (
                        <EEVersion hidden>
                            <AppsInClaude mcpServerUrl={canonicalUrl} />
                        </EEVersion>
                    )}

                    {secretUrl && (
                        <fieldset aria-labelledby="mcp-server-identity-provider-url" className="space-y-3 border-0">
                            <h2 className="font-semibold text-foreground" id="mcp-server-identity-provider-url">
                                URL for external identity providers
                            </h2>

                            <p className="text-sm text-muted-foreground">
                                This installation trusts an external token issuer. Its tokens don&apos;t say which
                                ByteChef account they belong to, so a client signing in with them uses this URL instead:
                                the secret in it names the account. The token still has to carry the mcp:management
                                scope. Regenerate the URL if it leaks.
                            </p>

                            <McpServerConfigurationCode
                                codeSnippet={secretUrl}
                                onRefresh={() => updateManagementMcpServerUrlMutation.mutate({})}
                            />
                        </fieldset>
                    )}
                </TabsContent>

                <TabsContent className="space-y-4" value="tools">
                    <p className="text-sm text-muted-foreground">
                        Everything a connected client can call on the management server.
                    </p>

                    {!tenantAdmin && (
                        <p className="text-sm text-muted-foreground">Only admins can change which tools are on.</p>
                    )}

                    <PageLoader
                        className="min-h-0 py-10"
                        errors={[sections.length > 0 ? null : error]}
                        loading={isLoading}
                    >
                        <ManagementMcpToolGroupList
                            canEdit={tenantAdmin}
                            categories={sections}
                            icons={SECTION_ICONS}
                            onCategoryClick={setOpenCategoryId}
                            renderBelow={(sectionId) =>
                                sectionId === ManagementMcpToolSectionId.Automation &&
                                areas.length > 0 && (
                                    <ManagementMcpToolGroupList
                                        canEdit={tenantAdmin}
                                        categories={areas}
                                        icons={AREA_ICONS}
                                        onCategoryClick={setOpenCategoryId}
                                        parentOff={automationSection?.enabled ? undefined : automationSection}
                                        setCategoryEnabled={(areaId, enabled) =>
                                            setAreaEnabled(areaId as ManagementMcpToolAreaId, enabled)
                                        }
                                    />
                                )
                            }
                            setCategoryEnabled={(sectionId, enabled) =>
                                setSectionEnabled(sectionId as ManagementMcpToolSectionId, enabled)
                            }
                            title="Sections"
                        />
                    </PageLoader>
                </TabsContent>
            </Tabs>

            {openCategory && (
                <ManagementMcpToolGroupSheet
                    areas={areas}
                    canEdit={tenantAdmin}
                    category={openCategory}
                    onClose={() => setOpenCategoryId(undefined)}
                    sections={sections}
                    setToolEnabled={setToolEnabled}
                />
            )}
        </LayoutContainer>
    );
};

export default McpServer;
