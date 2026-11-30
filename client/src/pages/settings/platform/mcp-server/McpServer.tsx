import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import McpConnectPanel from '@/shared/components/mcp-server/connect/McpConnectPanel';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {useManagementMcpServerCanonicalUrlQuery} from '@/shared/middleware/graphql';

const ADMIN_API_KEY_SOURCE = 'an admin API key created under Settings → Admin API Keys';

const AUTOMATION_API_KEY_SOURCE =
    'your own DEVELOPMENT API key created under Settings → API Keys of your workspace (or, for administration scripts, an admin API key created under Settings → Admin API Keys)';

const McpServer = () => {
    const currentType = usePlatformTypeStore((state) => state.currentType);

    const {data: canonicalUrlData} = useManagementMcpServerCanonicalUrlQuery();

    const embedded = currentType === PlatformType.EMBEDDED;

    return (
        <LayoutContainer header={<Header centerTitle position="main" title="MCP Server" />} leftSidebarOpen={false}>
            <div className="w-full self-start p-4 pt-0 3xl:mx-auto 3xl:w-4/5">
                {canonicalUrlData?.managementMcpServerCanonicalUrl && (
                    <McpConnectPanel
                        apiKeySource={embedded ? ADMIN_API_KEY_SOURCE : AUTOMATION_API_KEY_SOURCE}
                        mcpServerUrl={canonicalUrlData.managementMcpServerCanonicalUrl}
                        sensitive={false}
                    />
                )}
            </div>
        </LayoutContainer>
    );
};

export default McpServer;
