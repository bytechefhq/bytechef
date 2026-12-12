import {act, renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {describe, expect, it} from 'vitest';

import {type ServerListEntryI} from '../../utils/serverStatus';
import useServerList from '../useServerList';

const SERVERS: ServerListEntryI[] = [
    {enabled: true, id: '1', lastModifiedDate: '2026-01-01', name: 'Support Desk', toolCount: 0},
    {enabled: true, id: '2', lastModifiedDate: '2026-03-01', name: 'Billing', toolCount: 4},
    {enabled: false, id: '3', lastModifiedDate: '2026-02-01', name: 'Help Desk', toolCount: 2},
];

const renderServerList = (initialEntry = '/automation/mcp-servers2') =>
    renderHook(
        () => ({
            location: useLocation(),
            serverList: useServerList(SERVERS),
        }),
        {
            wrapper: ({children}: {children: ReactNode}) => (
                <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>
            ),
        }
    );

const visibleIds = (result: ReturnType<typeof renderServerList>['result']) =>
    result.current.serverList.visibleServers.map((server) => server.id);

describe('useServerList', () => {
    it('lists every server by name when the URL sets nothing', () => {
        const {result} = renderServerList();

        expect(result.current.serverList.statusFilter).toBe('all');
        expect(result.current.serverList.sort).toEqual({direction: 'asc', key: 'name'});
        expect(visibleIds(result)).toEqual(['2', '3', '1']);
        expect(result.current.serverList.statusCounts).toEqual({all: 3, attention: 1, disabled: 1, enabled: 2});
    });

    it('reads the status and sort from the URL', () => {
        const {result} = renderServerList('/automation/mcp-servers2?status=enabled&sort=tools');

        expect(result.current.serverList.sort).toEqual({direction: 'desc', key: 'tools'});
        expect(visibleIds(result)).toEqual(['2', '1']);
    });

    it('counts and lists only the servers matching the search', () => {
        const {result} = renderServerList();

        act(() => result.current.serverList.handleSearchTextChange('desk'));

        expect(result.current.serverList.searchText).toBe('desk');
        expect(visibleIds(result)).toEqual(['3', '1']);
        expect(result.current.serverList.statusCounts).toEqual({all: 2, attention: 1, disabled: 1, enabled: 1});
    });

    it('writes a status and a non-default sort to the URL, and drops them again for the defaults', () => {
        const {result} = renderServerList();

        act(() => result.current.serverList.handleStatusFilterChange('attention'));
        act(() => result.current.serverList.handleColumnSortClick('modified'));

        expect(result.current.location.search).toBe('?status=attention&sort=modified');
        expect(visibleIds(result)).toEqual(['1']);

        act(() => result.current.serverList.handleStatusFilterChange('all'));
        act(() => result.current.serverList.handleSortChange({direction: 'asc', key: 'name'}));

        expect(result.current.location.search).toBe('');
    });

    it('clears the search and the status together', () => {
        const {result} = renderServerList('/automation/mcp-servers2?status=disabled');

        act(() => result.current.serverList.handleSearchTextChange('billing'));
        act(() => result.current.serverList.handleClearListFilters());

        expect(result.current.serverList.searchText).toBe('');
        expect(result.current.location.search).toBe('');
        expect(visibleIds(result)).toEqual(['2', '3', '1']);
    });
});
