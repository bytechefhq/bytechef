import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import {AUTHORITIES} from '@/shared/constants';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {
    ManagementMcpServerUrlQuery,
    useManagementMcpServerCanonicalUrlQuery,
    useManagementMcpServerUrlQuery,
    useUpdateManagementMcpServerUrlMutation,
} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';

const ADMIN_SCRIPT_API_KEY_ALTERNATIVE =
    'an admin API key created under Settings → Admin API Keys, for administration scripts';

const AUTOMATION_API_KEY_SOURCE =
    'your own workspace API key created under Settings → API Keys (a Development key is best for building workflows)';

const EMBEDDED_API_KEY_SOURCE =
    'an Embedded API key created under Settings → API Keys (it reaches only the Embedded integration and automation tools, in its own environment)';

const MANAGEMENT_MCP_SERVER_URL_QUERY_KEY = ['managementMcpServerUrl'];

const McpServer = () => {
    const currentType = usePlatformTypeStore((state) => state.currentType);

    const externalIssuer = useApplicationInfoStore((state) => state.oauth2.resourceServer.externalIssuer);

    const tenantAdmin = useAuthenticationStore((state) => !!state.account?.authorities?.includes(AUTHORITIES.ADMIN));

    const queryClient = useQueryClient();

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

    const secretUrl = showSecretUrl ? secretUrlData?.managementMcpServerUrl : undefined;

    return (
        <LayoutContainer header={<Header centerTitle position="main" title="MCP Server" />} leftSidebarOpen={false}>
            <div className="w-full space-y-8 self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                {canonicalUrlData?.managementMcpServerCanonicalUrl && (
                    <McpConnectPanel
                        apiKeyAlternative={ADMIN_SCRIPT_API_KEY_ALTERNATIVE}
                        apiKeySource={embedded ? EMBEDDED_API_KEY_SOURCE : AUTOMATION_API_KEY_SOURCE}
                        bytechefSkills={!embedded}
                        mcpServerUrl={canonicalUrlData.managementMcpServerCanonicalUrl}
                        sensitive={false}
                    />
                )}

                {secretUrl && (
                    <fieldset aria-labelledby="mcp-server-identity-provider-url" className="space-y-3 border-0">
                        <h2 className="font-semibold text-foreground" id="mcp-server-identity-provider-url">
                            URL for external identity providers
                        </h2>

                        <p className="text-sm text-muted-foreground">
                            This installation trusts an external token issuer. Its tokens don&apos;t say which ByteChef
                            account they belong to, so a client signing in with them uses this URL instead: the secret
                            in it names the account. The token still has to carry the mcp:management scope. Regenerate
                            the URL if it leaks.
                        </p>

                        <McpServerConfigurationCode
                            codeSnippet={secretUrl}
                            onRefresh={() => updateManagementMcpServerUrlMutation.mutate({})}
                        />
                    </fieldset>
                )}
            </div>
        </LayoutContainer>
    );
};

export default McpServer;
