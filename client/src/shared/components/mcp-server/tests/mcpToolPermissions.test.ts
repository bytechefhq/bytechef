import {describe, expect, it} from 'vitest';

import {
    canAskForApproval,
    convertToMcpToolPermissions,
    getMcpToolGroupPermission,
    getMcpToolPermission,
    getNewMcpToolPermissions,
    hasOutdatedReadOnlyTools,
    setMcpToolGroupPermission,
    setMcpToolPermission,
    withKnownReadOnlyTools,
} from '../utils/mcpToolPermissions';

const search = {name: 'search', readOnly: true};
const fetchPage = {name: 'fetch', readOnly: true};
const send = {name: 'send', readOnly: false};

const tools = [search, fetchPage, send];

const permissions = {
    readOnlyToolsPermission: 'allow',
    toolFilterType: 'permissions',
    writeToolsPermission: 'ask',
};

describe('getNewMcpToolPermissions', () => {
    it('asks for write tools only where a person can be asked', () => {
        expect(getNewMcpToolPermissions(true)).toEqual(permissions);
        expect(getNewMcpToolPermissions(false)).toEqual({...permissions, writeToolsPermission: 'allow'});
    });
});

describe('convertToMcpToolPermissions', () => {
    it('allows everything for all tools, and asks for everything when gated', () => {
        expect(convertToMcpToolPermissions({toolFilterType: 'all'}, false)).toEqual({
            readOnlyToolsPermission: 'allow',
            toolFilterType: 'permissions',
            toolPermissions: {},
            writeToolsPermission: 'allow',
        });
        expect(convertToMcpToolPermissions({}, true)).toEqual({
            readOnlyToolsPermission: 'ask',
            toolFilterType: 'permissions',
            toolPermissions: {},
            writeToolsPermission: 'ask',
        });
    });

    it('blocks the excluded tools', () => {
        const parameters = {toolFilterType: 'exclude', toolsToExclude: ['send']};

        expect(convertToMcpToolPermissions(parameters, false)).toEqual({
            readOnlyToolsPermission: 'allow',
            toolFilterType: 'permissions',
            toolPermissions: {send: 'block'},
            writeToolsPermission: 'allow',
        });
        expect(convertToMcpToolPermissions(parameters, true)).toEqual({
            readOnlyToolsPermission: 'ask',
            toolFilterType: 'permissions',
            toolPermissions: {send: 'block'},
            writeToolsPermission: 'ask',
        });
    });

    it('blocks everything but the included tools', () => {
        const parameters = {toolFilterType: 'include', toolsToInclude: ['search']};

        expect(convertToMcpToolPermissions(parameters, false)).toEqual({
            readOnlyToolsPermission: 'block',
            toolFilterType: 'permissions',
            toolPermissions: {search: 'allow'},
            writeToolsPermission: 'block',
        });
        expect(convertToMcpToolPermissions(parameters, true)).toMatchObject({toolPermissions: {search: 'ask'}});
    });

    it('stores the read-only tools of a loaded list and keeps other parameters', () => {
        expect(convertToMcpToolPermissions({other: 1, toolFilterType: 'all'}, false, tools)).toMatchObject({
            knownReadOnlyTools: ['search', 'fetch'],
            other: 1,
        });
    });
});

describe('getMcpToolGroupPermission', () => {
    it('defaults like the server and blocks on an unknown value', () => {
        expect(getMcpToolGroupPermission({}, 'readOnly')).toBe('allow');
        expect(getMcpToolGroupPermission({}, 'write')).toBe('ask');
        expect(getMcpToolGroupPermission({writeToolsPermission: 'maybe'}, 'write')).toBe('block');
    });
});

describe('getMcpToolPermission', () => {
    it('prefers the entry of the tool over its group', () => {
        const parameters = {...permissions, toolPermissions: {fetch: 'block', send: 'maybe'}};

        expect(getMcpToolPermission(parameters, search)).toBe('allow');
        expect(getMcpToolPermission(parameters, fetchPage)).toBe('block');
        expect(getMcpToolPermission(parameters, send)).toBe('block');
        expect(getMcpToolPermission(permissions, send)).toBe('ask');
    });
});

describe('setMcpToolPermission', () => {
    it('stores an exception with the known read-only tools', () => {
        expect(setMcpToolPermission(permissions, send, 'block', tools)).toEqual({
            ...permissions,
            knownReadOnlyTools: ['search', 'fetch'],
            toolPermissions: {send: 'block'},
        });
    });

    it('does not store the value of the group', () => {
        const parameters = {...permissions, toolPermissions: {gone: 'block', send: 'block'}};

        expect(setMcpToolPermission(parameters, send, 'ask', tools)).toMatchObject({
            toolPermissions: {gone: 'block'},
        });
    });
});

describe('setMcpToolGroupPermission', () => {
    const parameters = {
        ...permissions,
        knownReadOnlyTools: ['search'],
        toolPermissions: {gone: 'block', search: 'ask', send: 'block'},
    };

    it('clears only the entries of that group', () => {
        expect(setMcpToolGroupPermission(parameters, 'write', 'allow', tools)).toEqual({
            ...permissions,
            knownReadOnlyTools: ['search', 'fetch'],
            toolPermissions: {gone: 'block', search: 'ask'},
            writeToolsPermission: 'allow',
        });
    });

    it('leaves the saved entries and read-only tools alone without a list', () => {
        expect(setMcpToolGroupPermission(parameters, 'readOnly', 'block', undefined)).toEqual({
            ...parameters,
            readOnlyToolsPermission: 'block',
        });
    });
});

describe('canAskForApproval', () => {
    it('is true when a group or a tool is on Ask first', () => {
        const allowed = {...permissions, writeToolsPermission: 'allow'};

        expect(canAskForApproval(permissions)).toBe(true);
        expect(canAskForApproval({toolFilterType: 'permissions'})).toBe(true);
        expect(canAskForApproval({...allowed, toolPermissions: {send: 'ask'}})).toBe(true);
        expect(canAskForApproval({...allowed, toolPermissions: {send: 'block'}})).toBe(false);
    });

    it('is false for an older element', () => {
        expect(canAskForApproval({toolFilterType: 'all'})).toBe(false);
    });
});

describe('hasOutdatedReadOnlyTools', () => {
    it('is true when the server applies another permission than the list shows', () => {
        expect(hasOutdatedReadOnlyTools(permissions, tools)).toBe(true);
        expect(hasOutdatedReadOnlyTools(withKnownReadOnlyTools(permissions, tools), tools)).toBe(false);
    });

    it('is false when both groups have the same permission or the tool has its own', () => {
        expect(hasOutdatedReadOnlyTools({...permissions, writeToolsPermission: 'allow'}, tools)).toBe(false);
        expect(
            hasOutdatedReadOnlyTools({...permissions, toolPermissions: {fetch: 'block', search: 'block'}}, tools)
        ).toBe(false);
    });
});
