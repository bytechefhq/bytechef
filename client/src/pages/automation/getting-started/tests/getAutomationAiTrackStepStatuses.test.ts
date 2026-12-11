import {describe, expect, it} from 'vitest';

import getAutomationAiTrackStepStatuses from '../getAutomationAiTrackStepStatuses';

describe('getAutomationAiTrackStepStatuses', () => {
    it('starts on the MCP step', () => {
        expect(getAutomationAiTrackStepStatuses({aiHubUsed: false, mcpAvailable: true, mcpUsed: false})).toEqual({
            aiHub: 'upcoming',
            mcp: 'current',
        });
    });

    it('moves to the AI Hub step once the MCP server was used', () => {
        expect(getAutomationAiTrackStepStatuses({aiHubUsed: false, mcpAvailable: true, mcpUsed: true})).toEqual({
            aiHub: 'current',
            mcp: 'complete',
        });
    });

    it('ticks the AI Hub step even before the MCP server was used', () => {
        expect(getAutomationAiTrackStepStatuses({aiHubUsed: true, mcpAvailable: true, mcpUsed: false})).toEqual({
            aiHub: 'complete',
            mcp: 'current',
        });
    });

    it('starts on the AI Hub step when the MCP server is unavailable', () => {
        expect(getAutomationAiTrackStepStatuses({aiHubUsed: false, mcpAvailable: false, mcpUsed: false})).toEqual({
            aiHub: 'current',
            mcp: 'current',
        });
    });

    it('ticks both steps once both were used', () => {
        expect(getAutomationAiTrackStepStatuses({aiHubUsed: true, mcpAvailable: true, mcpUsed: true})).toEqual({
            aiHub: 'complete',
            mcp: 'complete',
        });
    });
});
