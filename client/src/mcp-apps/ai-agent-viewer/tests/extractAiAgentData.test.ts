import {describe, expect, it} from 'vitest';

import {extractAiAgentData} from '../extractAiAgentData';

const extractTool = (tool: Record<string, unknown>) => extractAiAgentData({name: 'helper', tools: [tool]})?.tools[0];

describe('extractAiAgentData', () => {
    it('summarizes the tool permissions of an MCP server', () => {
        expect(
            extractTool({
                actionName: 'mcpTools',
                componentName: 'mcpClient',
                toolPermissions: {
                    readOnlyToolsPermission: 'allow',
                    toolFilterType: 'permissions',
                    toolPermissions: {send: 'block'},
                    writeToolsPermission: 'ask',
                },
            })
        ).toMatchObject({permissionsSummary: 'Read-only: Allow, Write: Ask first, 1 exception'});
    });

    it('has no summary for a tool without permissions', () => {
        expect(extractTool({componentName: 'slack'})?.permissionsSummary).toBeUndefined();
    });
});
