import {describe, expect, it} from 'vitest';

import {
    buildConnectionGroups,
    getLatestComponentDisplays,
    getRenderedConnectionOrder,
    isGroupedByApp,
    pickOpenByDefaultConnectionIds,
} from '../connectionGroups';

const brokenInUse = (id: number, componentName: string) => ({
    active: true,
    componentName,
    credentialStatus: 'INVALID' as const,
    id,
});

const valid = (id: number, componentName: string) => ({
    active: true,
    componentName,
    credentialStatus: 'VALID' as const,
    id,
});

const getComponentTitle = (componentName: string) => componentName;

describe('buildConnectionGroups', () => {
    it('pins broken connections above the rest under labelled groups', () => {
        const groups = buildConnectionGroups([valid(1, 'slack'), brokenInUse(2, 'asana')], []);

        expect(groups.map((group) => [group.kind, group.countLabel, group.connections.map(({id}) => id)])).toEqual([
            ['attention', '1', [2]],
            ['rest', '1', [1]],
        ]);
    });

    it('keeps reconnected connections pinned under "All fixed"', () => {
        const groups = buildConnectionGroups([valid(1, 'slack'), valid(2, 'asana')], [2]);

        expect(groups.map((group) => [group.kind, group.countLabel])).toEqual([
            ['fixed', '1 reconnected'],
            ['rest', '1'],
        ]);
    });

    it('labels a single group "All fixed" once everything in it has been reconnected', () => {
        const groups = buildConnectionGroups([valid(1, 'slack'), valid(2, 'asana')], [1, 2]);

        expect(groups.map((group) => [group.kind, group.label, group.countLabel])).toEqual([
            ['fixed', 'All fixed', '2 reconnected'],
        ]);
    });

    it('leaves a single group unlabelled while some of it is still broken', () => {
        const groups = buildConnectionGroups([brokenInUse(1, 'slack'), valid(2, 'asana')], [2]);

        expect(groups.map((group) => [group.kind, group.label])).toEqual([['all', undefined]]);
    });

    it('returns one unlabelled group when everything is broken', () => {
        const groups = buildConnectionGroups([brokenInUse(1, 'slack'), brokenInUse(2, 'asana')], []);

        expect(groups).toHaveLength(1);
        expect(groups[0].kind).toBe('all');
        expect(groups[0].label).toBeUndefined();
    });
});

describe('isGroupedByApp', () => {
    it('never groups the pinned groups by app', () => {
        expect(isGroupedByApp('attention', true)).toBe(false);
        expect(isGroupedByApp('fixed', true)).toBe(false);
        expect(isGroupedByApp('rest', true)).toBe(true);
        expect(isGroupedByApp('all', true)).toBe(true);
        expect(isGroupedByApp('all', false)).toBe(false);
    });
});

describe('pickOpenByDefaultConnectionIds', () => {
    it('picks the first broken connections in use, in the order the list shows them', () => {
        const visibleConnections = [
            brokenInUse(1, 'zendesk'),
            brokenInUse(2, 'slack'),
            brokenInUse(3, 'zendesk'),
            brokenInUse(4, 'asana'),
            brokenInUse(5, 'github'),
        ];

        const groups = buildConnectionGroups(visibleConnections, []);

        expect([
            ...pickOpenByDefaultConnectionIds(getRenderedConnectionOrder(groups, false, getComponentTitle), 3),
        ]).toEqual([1, 2, 3]);

        // Grouped by app, the single group lists apps A to Z, so the open rows are the ones at the top.
        expect([
            ...pickOpenByDefaultConnectionIds(getRenderedConnectionOrder(groups, true, getComponentTitle), 3),
        ]).toEqual([4, 5, 2]);
    });

    it('skips broken connections that no workflow uses', () => {
        expect([
            ...pickOpenByDefaultConnectionIds(
                [{...brokenInUse(1, 'slack'), active: false}, brokenInUse(2, 'slack'), valid(3, 'slack')],
                3
            ),
        ]).toEqual([2]);
    });
});

describe('getLatestComponentDisplays', () => {
    it('keeps the latest version of each component and falls back to its name for a title', () => {
        const displays = getLatestComponentDisplays([
            {icon: 'old.svg', name: 'slack', title: 'Slack (old)', version: 1},
            {icon: 'new.svg', name: 'slack', title: 'Slack', version: 2},
            {name: 'asana', title: '', version: 1},
        ]);

        expect(displays.get('slack')).toEqual({icon: 'new.svg', title: 'Slack', version: 2});
        expect(displays.get('asana')?.title).toBe('asana');
    });
});
