import {expect, it} from 'vitest';

import {isMcpServerDisabled} from '../mcpServerSwitches';

it('turns off only the switched server', () => {
    const disabledTools = [{componentName: 'mcpClient', toolName: '11'}];

    expect(isMcpServerDisabled(disabledTools, 11)).toBe(true);
    expect(isMcpServerDisabled(disabledTools, 12)).toBe(false);
    expect(isMcpServerDisabled([{componentName: 'slack', toolName: '12'}], 12)).toBe(false);
});

it.each([null, undefined, 'mcpTools'])('treats a switch saved with tool name %s as all servers off', (toolName) => {
    expect(isMcpServerDisabled([{componentName: 'mcpClient', toolName}], 11)).toBe(true);
});
