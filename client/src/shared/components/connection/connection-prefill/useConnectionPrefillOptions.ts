import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

import {MCP_CLIENT_COMPONENT_NAME} from './mcp-client/mcpServerCatalogPrefill';
import useMcpServerCatalogPrefillOptions from './mcp-client/useMcpServerCatalogPrefillOptions';
import {ConnectionPrefillOptionI} from './types';

export default function useConnectionPrefillOptions(
    componentName: string | undefined,
    enabled: boolean,
    predefinedApps?: string[],
    clientIdMetadataDocumentAvailable = false
): ConnectionPrefillOptionI[] {
    const mcpServerCatalogEnabled = useApplicationInfoStore((state) => state.mcpServerCatalog.enabled);

    return useMcpServerCatalogPrefillOptions(
        enabled && mcpServerCatalogEnabled && componentName === MCP_CLIENT_COMPONENT_NAME,
        predefinedApps,
        clientIdMetadataDocumentAvailable
    );
}
