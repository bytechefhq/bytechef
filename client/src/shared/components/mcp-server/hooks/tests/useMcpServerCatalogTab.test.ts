import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useMcpServerCatalogTab from '../useMcpServerCatalogTab';

const hoisted = vi.hoisted(() => ({
    useMcpServerCatalogQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useMcpServerCatalogQuery: hoisted.useMcpServerCatalogQuery,
}));

const NOTION_ENTRY = {
    authentication: {type: 'oauth2'},
    component: 'notion',
    slug: 'notion',
    title: 'Notion',
    transportType: 'httpStreamable',
    url: 'https://mcp.notion.com/mcp',
};

const setCatalogEnabled = (enabled: boolean) => {
    applicationInfoStore.setState({
        ...applicationInfoStore.getState(),
        mcpServerCatalog: {enabled},
    });
};

describe('useMcpServerCatalogTab', () => {
    beforeEach(() => {
        hoisted.useMcpServerCatalogQuery.mockReset();
    });

    it('disables the tab and the query when the catalog is switched off', () => {
        setCatalogEnabled(false);
        hoisted.useMcpServerCatalogQuery.mockReturnValue({data: {mcpServerCatalog: [NOTION_ENTRY]}});

        const {result} = renderHook(() => useMcpServerCatalogTab());

        expect(result.current.isMcpServerToolsTabEnabled).toBe(false);
        expect(result.current.catalogEntries).toEqual([]);
        expect(hoisted.useMcpServerCatalogQuery).toHaveBeenCalledWith(
            undefined,
            expect.objectContaining({enabled: false})
        );
    });

    it('disables the tab when the catalog is empty', () => {
        setCatalogEnabled(true);
        hoisted.useMcpServerCatalogQuery.mockReturnValue({data: {mcpServerCatalog: []}});

        const {result} = renderHook(() => useMcpServerCatalogTab());

        expect(result.current.isMcpServerToolsTabEnabled).toBe(false);
    });

    it('disables the tab while the catalog is unreachable', () => {
        setCatalogEnabled(true);
        hoisted.useMcpServerCatalogQuery.mockReturnValue({data: undefined});

        const {result} = renderHook(() => useMcpServerCatalogTab());

        expect(result.current.isMcpServerToolsTabEnabled).toBe(false);
    });

    it('enables the tab when the catalog has entries', () => {
        setCatalogEnabled(true);
        hoisted.useMcpServerCatalogQuery.mockReturnValue({data: {mcpServerCatalog: [NOTION_ENTRY]}});

        const {result} = renderHook(() => useMcpServerCatalogTab());

        expect(result.current.isMcpServerToolsTabEnabled).toBe(true);
        expect(result.current.catalogEntries).toEqual([NOTION_ENTRY]);
    });
});
