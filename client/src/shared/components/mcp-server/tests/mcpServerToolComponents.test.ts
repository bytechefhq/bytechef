import {describe, expect, it} from 'vitest';

import {getMcpServerToolSelection, isMcpServerToolComponent} from '../utils/mcpServerToolComponents';

describe('isMcpServerToolComponent', () => {
    it('recognizes MCP Client entries only', () => {
        expect(isMcpServerToolComponent({componentName: 'mcpClient'})).toBe(true);
        expect(isMcpServerToolComponent({componentName: 'googleMail'})).toBe(false);
        expect(isMcpServerToolComponent(null)).toBe(false);
    });
});

describe('getMcpServerToolSelection', () => {
    it('summarizes all tools when no filter is set', () => {
        expect(getMcpServerToolSelection(undefined)).toEqual({filterType: 'all', summary: 'All tools', toolNames: []});
        expect(getMcpServerToolSelection({toolFilterType: 'all'})).toEqual({
            filterType: 'all',
            summary: 'All tools',
            toolNames: [],
        });
    });

    it('counts the included tools', () => {
        expect(
            getMcpServerToolSelection({toolFilterType: 'include', toolsToInclude: ['search', 'fetch', 'create']})
        ).toEqual({filterType: 'include', summary: '3 tools', toolNames: ['search', 'fetch', 'create']});
        expect(getMcpServerToolSelection({toolFilterType: 'include', toolsToInclude: ['search']}).summary).toBe(
            '1 tool'
        );
    });

    it('counts the excluded tools', () => {
        expect(getMcpServerToolSelection({toolFilterType: 'exclude', toolsToExclude: ['delete', 'move']})).toEqual({
            filterType: 'exclude',
            summary: 'All but 2 tools',
            toolNames: ['delete', 'move'],
        });
        expect(getMcpServerToolSelection({toolFilterType: 'exclude', toolsToExclude: []}).summary).toBe('All tools');
    });

    it('ignores values that are not tool names', () => {
        expect(
            getMcpServerToolSelection({toolFilterType: 'include', toolsToInclude: ['search', 7, null]}).toolNames
        ).toEqual(['search']);
    });

    it('summarizes the permissions with the number of exceptions', () => {
        const parameters = {
            readOnlyToolsPermission: 'allow',
            toolFilterType: 'permissions',
            writeToolsPermission: 'ask',
        };

        expect(getMcpServerToolSelection(parameters)).toEqual({
            filterType: 'permissions',
            summary: 'Read-only: Allow, Write: Ask first',
            toolNames: [],
        });
        expect(getMcpServerToolSelection({...parameters, toolPermissions: {send: 'block'}}).summary).toBe(
            'Read-only: Allow, Write: Ask first, 1 exception'
        );
        expect(
            getMcpServerToolSelection({...parameters, toolPermissions: {a: 'block', b: 'allow', c: 'ask'}}).summary
        ).toBe('Read-only: Allow, Write: Ask first, 3 exceptions');
    });
});
