import {describe, expect, it} from 'vitest';

import {
    type ServerListEntryI,
    countServersByStatusFilter,
    getServerSortDirectionLabel,
    matchesServerSearch,
    matchesServerStatusFilter,
    needsAttention,
    sortServers,
} from '../serverStatus';

const server = (overrides: Partial<ServerListEntryI>): ServerListEntryI => ({
    enabled: true,
    id: '1',
    lastModifiedDate: undefined,
    name: 'Server',
    toolCount: 1,
    ...overrides,
});

describe('needsAttention', () => {
    it('flags an enabled server that has no tools', () => {
        expect(needsAttention(server({enabled: true, toolCount: 0}))).toBe(true);
    });

    it('leaves a disabled server, a server with tools, and a server whose tools are still loading alone', () => {
        expect(needsAttention(server({enabled: false, toolCount: 0}))).toBe(false);
        expect(needsAttention(server({enabled: true, toolCount: 2}))).toBe(false);
        expect(needsAttention(server({enabled: true, toolCount: undefined}))).toBe(false);
    });
});

describe('matchesServerStatusFilter', () => {
    it('splits servers into enabled, disabled and needing attention', () => {
        const empty = server({enabled: true, toolCount: 0});
        const disabled = server({enabled: false});

        expect(matchesServerStatusFilter(empty, 'attention')).toBe(true);
        expect(matchesServerStatusFilter(empty, 'enabled')).toBe(true);
        expect(matchesServerStatusFilter(disabled, 'disabled')).toBe(true);
        expect(matchesServerStatusFilter(disabled, 'enabled')).toBe(false);
        expect(matchesServerStatusFilter(disabled, 'all')).toBe(true);
    });
});

describe('countServersByStatusFilter', () => {
    it('counts each status', () => {
        expect(
            countServersByStatusFilter([
                server({id: '1', toolCount: 0}),
                server({id: '2', toolCount: 3}),
                server({enabled: false, id: '3'}),
            ])
        ).toEqual({all: 3, attention: 1, disabled: 1, enabled: 2});
    });
});

describe('matchesServerSearch', () => {
    it('matches the name ignoring case and surrounding spaces, and everything for an empty search', () => {
        expect(matchesServerSearch(server({name: 'Support Desk'}), '  desk ')).toBe(true);
        expect(matchesServerSearch(server({name: 'Support Desk'}), 'billing')).toBe(false);
        expect(matchesServerSearch(server({name: 'Support Desk'}), '')).toBe(true);
    });
});

describe('sortServers', () => {
    const servers = [
        server({id: 'a', lastModifiedDate: '2026-03-01', name: 'beta', toolCount: 2}),
        server({id: 'b', lastModifiedDate: '2026-05-01', name: 'Alpha 10', toolCount: undefined}),
        server({id: 'c', lastModifiedDate: undefined, name: 'Alpha 2', toolCount: 7}),
    ];

    const ids = (sortedServers: ServerListEntryI[]) => sortedServers.map((sortedServer) => sortedServer.id);

    it('sorts names naturally', () => {
        expect(ids(sortServers(servers, {direction: 'asc', key: 'name'}))).toEqual(['c', 'b', 'a']);
        expect(ids(sortServers(servers, {direction: 'desc', key: 'name'}))).toEqual(['a', 'b', 'c']);
    });

    it('sorts by tool count with servers still loading their tools last', () => {
        expect(ids(sortServers(servers, {direction: 'desc', key: 'tools'}))).toEqual(['c', 'a', 'b']);
        expect(ids(sortServers(servers, {direction: 'asc', key: 'tools'}))).toEqual(['a', 'c', 'b']);
    });

    it('sorts by modified date with undated servers last', () => {
        expect(ids(sortServers(servers, {direction: 'desc', key: 'modified'}))).toEqual(['b', 'a', 'c']);
    });
});

describe('getServerSortDirectionLabel', () => {
    it('reads each direction the way its column is used', () => {
        expect(getServerSortDirectionLabel('name', 'asc')).toBe('A to Z');
        expect(getServerSortDirectionLabel('tools', 'desc')).toBe('Most first');
        expect(getServerSortDirectionLabel('modified', 'desc')).toBe('Newest first');
    });
});
