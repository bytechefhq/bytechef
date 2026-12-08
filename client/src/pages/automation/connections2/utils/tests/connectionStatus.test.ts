import {describe, expect, it} from 'vitest';

import {
    countByStatusFilter,
    getConnectionHealth,
    getNextSort,
    groupByComponent,
    matchesSearch,
    matchesStatusFilter,
    parseSort,
    parseStatusFilter,
    sortConnections,
} from '../connectionStatus';

describe('getConnectionHealth', () => {
    it('keeps invalid credentials and usage as separate facts', () => {
        expect(getConnectionHealth({active: true, credentialStatus: 'INVALID'})).toEqual({
            credentialsInvalid: true,
            inUse: true,
        });
        expect(getConnectionHealth({active: false, credentialStatus: 'INVALID'})).toEqual({
            credentialsInvalid: true,
            inUse: false,
        });
        expect(getConnectionHealth({active: undefined, credentialStatus: undefined})).toEqual({
            credentialsInvalid: false,
            inUse: false,
        });
    });
});

describe('matchesStatusFilter', () => {
    it('counts a broken unused connection under both needs attention and unused', () => {
        const brokenUnused = {active: false, credentialStatus: 'INVALID' as const};

        expect(matchesStatusFilter(brokenUnused, 'attention')).toBe(true);
        expect(matchesStatusFilter(brokenUnused, 'unused')).toBe(true);
        expect(matchesStatusFilter(brokenUnused, 'inUse')).toBe(false);
        expect(matchesStatusFilter(brokenUnused, 'all')).toBe(true);
    });
});

describe('countByStatusFilter', () => {
    it('counts overlapping facets', () => {
        const counts = countByStatusFilter([
            {active: true, credentialStatus: 'INVALID'},
            {active: false, credentialStatus: 'INVALID'},
            {active: true, credentialStatus: 'VALID'},
            {active: false, credentialStatus: 'VALID'},
        ]);

        expect(counts).toEqual({all: 4, attention: 2, inUse: 2, unused: 2});
    });
});

describe('matchesSearch', () => {
    it('matches case-insensitively and ignores surrounding spaces', () => {
        expect(matchesSearch({name: 'GitHub Blog Schedule'}, '  blog ')).toBe(true);
        expect(matchesSearch({name: 'GitHub Blog Schedule'}, 'slack')).toBe(false);
        expect(matchesSearch({name: 'Anything'}, '   ')).toBe(true);
    });
});

describe('sortConnections', () => {
    const connections = [
        {
            active: true,
            componentName: 'github',
            createdDate: new Date('2026-05-13'),
            name: 'GitHub 10',
            tags: [{name: 'prod'}],
        },
        {active: false, componentName: 'anthropic', createdDate: undefined, name: 'anthropic', tags: []},
        {
            active: true,
            componentName: 'github',
            createdDate: new Date('2026-11-23'),
            name: 'GitHub 2',
            tags: [{name: 'bar'}, {name: 'zed'}],
        },
        {
            active: false,
            componentName: 'awsS3',
            createdDate: new Date('2026-07-08'),
            name: 'Zeta storage',
            tags: [{name: 'foo'}],
        },
    ];

    const names = (sortedConnections: typeof connections) => sortedConnections.map((connection) => connection.name);

    it('sorts names case-insensitively with numbers in natural order, both ways', () => {
        expect(names(sortConnections(connections, {direction: 'asc', key: 'name'}))).toEqual([
            'anthropic',
            'GitHub 2',
            'GitHub 10',
            'Zeta storage',
        ]);
        expect(names(sortConnections(connections, {direction: 'desc', key: 'name'}))).toEqual([
            'Zeta storage',
            'GitHub 10',
            'GitHub 2',
            'anthropic',
        ]);
    });

    it('sorts by created date and keeps connections without a date last in both directions', () => {
        expect(names(sortConnections(connections, {direction: 'desc', key: 'created'}))).toEqual([
            'GitHub 2',
            'Zeta storage',
            'GitHub 10',
            'anthropic',
        ]);
        expect(names(sortConnections(connections, {direction: 'asc', key: 'created'}))).toEqual([
            'GitHub 10',
            'Zeta storage',
            'GitHub 2',
            'anthropic',
        ]);
    });

    it('sorts by status with ties by name', () => {
        expect(names(sortConnections(connections, {direction: 'asc', key: 'status'}))).toEqual([
            'GitHub 2',
            'GitHub 10',
            'anthropic',
            'Zeta storage',
        ]);
    });

    it('sorts by first tag and keeps untagged connections last', () => {
        expect(names(sortConnections(connections, {direction: 'asc', key: 'tags'}))).toEqual([
            'GitHub 2',
            'Zeta storage',
            'GitHub 10',
            'anthropic',
        ]);
        expect(names(sortConnections(connections, {direction: 'desc', key: 'tags'}))).toEqual([
            'GitHub 10',
            'Zeta storage',
            'GitHub 2',
            'anthropic',
        ]);
    });

    it('does not mutate the input', () => {
        const originalNames = names(connections);

        sortConnections(connections, {direction: 'asc', key: 'name'});

        expect(names(connections)).toEqual(originalNames);
    });
});

describe('getNextSort', () => {
    it('reverses the current column and starts a new column in its natural direction', () => {
        expect(getNextSort({direction: 'asc', key: 'name'}, 'name')).toEqual({direction: 'desc', key: 'name'});
        expect(getNextSort({direction: 'asc', key: 'name'}, 'created')).toEqual({direction: 'desc', key: 'created'});
        expect(getNextSort({direction: 'desc', key: 'created'}, 'status')).toEqual({direction: 'asc', key: 'status'});
    });
});

describe('groupByComponent', () => {
    it('groups every app, orders apps by title and keeps the order inside each app', () => {
        const componentTitles: Record<string, string> = {anthropic: 'Anthropic', awsS3: 'AWS S3', github: 'GitHub'};

        const groups = groupByComponent(
            [
                {componentName: 'github', name: 'b'},
                {componentName: 'anthropic', name: 'a'},
                {componentName: 'github', name: 'c'},
                {componentName: 'awsS3', name: 'd'},
            ],
            (componentName) => componentTitles[componentName]
        );

        expect(
            groups.map((group) => [group.componentTitle, group.connections.map((connection) => connection.name)])
        ).toEqual([
            ['Anthropic', ['a']],
            ['AWS S3', ['d']],
            ['GitHub', ['b', 'c']],
        ]);
    });
});

describe('URL parsing', () => {
    it('falls back to defaults for unknown values', () => {
        expect(parseStatusFilter('attention')).toBe('attention');
        expect(parseStatusFilter('broken')).toBe('all');
        expect(parseStatusFilter(null)).toBe('all');
        expect(parseSort('created', null)).toEqual({direction: 'desc', key: 'created'});
        expect(parseSort('name', 'desc')).toEqual({direction: 'desc', key: 'name'});
        expect(parseSort('name', 'sideways')).toEqual({direction: 'asc', key: 'name'});
        expect(parseSort('app', 'asc')).toEqual({direction: 'asc', key: 'name'});
        expect(parseSort(null, null)).toEqual({direction: 'asc', key: 'name'});
    });

    it('keeps the direction when the default key is left out of the URL', () => {
        expect(parseSort(null, 'desc')).toEqual({direction: 'desc', key: 'name'});
        expect(parseSort('app', 'desc')).toEqual({direction: 'desc', key: 'name'});
    });
});
