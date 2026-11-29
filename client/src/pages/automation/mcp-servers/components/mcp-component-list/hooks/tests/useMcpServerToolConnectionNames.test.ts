import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useMcpServerToolConnectionNames from '../useMcpServerToolConnectionNames';

const hoisted = vi.hoisted(() => ({
    useGetWorkspaceConnectionsQuery: vi.fn(),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 3}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 2}),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: hoisted.useGetWorkspaceConnectionsQuery,
}));

describe('useMcpServerToolConnectionNames', () => {
    beforeEach(() => {
        hoisted.useGetWorkspaceConnectionsQuery.mockReset();
        hoisted.useGetWorkspaceConnectionsQuery.mockReturnValue({
            data: [{id: 7, name: 'Notion work'}, {id: 8, name: 'Linear'}, {name: 'Unsaved'}],
        });
    });

    it('maps the MCP Client connections of the workspace by id', () => {
        const {result} = renderHook(() => useMcpServerToolConnectionNames(true));

        expect(result.current).toEqual(
            new Map([
                ['7', 'Notion work'],
                ['8', 'Linear'],
            ])
        );
        expect(hoisted.useGetWorkspaceConnectionsQuery).toHaveBeenCalledWith(
            {componentName: 'mcpClient', environmentId: 2, id: 3},
            true
        );
    });

    it('does not load connections when disabled', () => {
        renderHook(() => useMcpServerToolConnectionNames(false));

        expect(hoisted.useGetWorkspaceConnectionsQuery).toHaveBeenCalledWith(expect.anything(), false);
    });
});
