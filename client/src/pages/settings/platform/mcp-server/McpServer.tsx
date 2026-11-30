import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useManagementMcpServerCanonicalUrlQuery} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {Link} from 'react-router-dom';

const ADMIN_API_KEY_SOURCE = 'an admin API key created under Settings → Admin API Keys';

const AUTOMATION_API_KEY_SOURCE = 'your own DEVELOPMENT API key created under Settings → API Keys of your workspace';

const McpServer = () => {
    const currentType = usePlatformTypeStore((state) => state.currentType);

    const authorizationServerEnabled = useApplicationInfoStore((state) => state.oauth2.authorizationServer.enabled);

    const {data: canonicalUrlData} = useManagementMcpServerCanonicalUrlQuery();

    const embedded = currentType === PlatformType.EMBEDDED;

    return (
        <LayoutContainer
            header={
                <Header
                    centerTitle
                    description="Connect AI assistants to ByteChef over the Model Context Protocol."
                    position="main"
                    title="MCP Server"
                />
            }
            leftSidebarOpen={false}
        >
            <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                {canonicalUrlData?.managementMcpServerCanonicalUrl && (
                    <div className="space-y-6">
                        <section aria-labelledby="mcp-server-sign-in" className="space-y-2">
                            <h2 className="font-semibold text-foreground" id="mcp-server-sign-in">
                                How to sign in
                            </h2>

                            <ul className="list-disc space-y-1 pl-5 text-sm text-muted-foreground">
                                {authorizationServerEnabled && (
                                    <li>
                                        For a coding agent or other MCP client, sign in with your ByteChef account. The
                                        client opens a browser window, so no secret goes into its configuration. The
                                        tools then act with your own permissions.
                                    </li>
                                )}

                                {embedded ? (
                                    <>
                                        <li>
                                            <span>
                                                {
                                                    'For administration scripts across workspaces and environments, use an admin API key created under '
                                                }
                                            </span>

                                            <Link className="underline" to="/settings/admin-api-keys">
                                                Settings → Admin API Keys
                                            </Link>

                                            <span>
                                                . An admin key works in every environment: pick one with an
                                                X-ENVIRONMENT header (DEVELOPMENT, STAGING or PRODUCTION).
                                            </span>
                                        </li>

                                        <li>Embedded API keys are not accepted by this server.</li>
                                    </>
                                ) : (
                                    <>
                                        <li>
                                            <span>
                                                {authorizationServerEnabled
                                                    ? 'Or give the agent your own API key, created under '
                                                    : 'For a coding agent or other MCP client, use your own API key, created under '}
                                            </span>

                                            <Link className="underline" to="/automation/settings/workspace-api-keys">
                                                Settings → API Keys
                                            </Link>

                                            <span>
                                                {
                                                    " of your workspace in the DEVELOPMENT environment. A workspace key belongs to one workspace and one environment and acts with your own permissions, so a leaked agent credential exposes only that workspace in that environment. An X-ENVIRONMENT header other than the key's environment is refused."
                                                }
                                            </span>
                                        </li>

                                        <li>
                                            <span>
                                                {
                                                    'Admins running administration scripts across workspaces and environments can use an admin API key instead, created under '
                                                }
                                            </span>

                                            <Link className="underline" to="/settings/admin-api-keys">
                                                Settings → Admin API Keys
                                            </Link>

                                            <span>
                                                . It works in every environment; pick one with an X-ENVIRONMENT header.
                                                Do not give an admin key to a coding agent.
                                            </span>
                                        </li>
                                    </>
                                )}
                            </ul>
                        </section>

                        <div className="space-y-4">
                            <h2 className="font-semibold text-foreground">MCP server URL</h2>

                            <McpConnectPanel
                                apiKeySource={embedded ? ADMIN_API_KEY_SOURCE : AUTOMATION_API_KEY_SOURCE}
                                mcpServerUrl={canonicalUrlData.managementMcpServerCanonicalUrl}
                                sensitive={false}
                            />
                        </div>
                    </div>
                )}
            </div>
        </LayoutContainer>
    );
};

export default McpServer;
