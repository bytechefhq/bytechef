import {McpServerCatalogQuery, useMcpServerCatalogQuery} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

const STALE_TIME = 5 * 60 * 1000;

export type McpServerCatalogEntryType = McpServerCatalogQuery['mcpServerCatalog'][number];

export default function useMcpServerCatalogTab() {
    const mcpServerCatalogEnabled = useApplicationInfoStore((state) => state.mcpServerCatalog.enabled);

    const {data} = useMcpServerCatalogQuery(undefined, {
        enabled: mcpServerCatalogEnabled,
        retry: false,
        staleTime: STALE_TIME,
    });

    const catalogEntries: McpServerCatalogEntryType[] = (mcpServerCatalogEnabled && data?.mcpServerCatalog) || [];

    return {
        catalogEntries,
        isMcpServerToolsTabEnabled: catalogEntries.length > 0,
    };
}
