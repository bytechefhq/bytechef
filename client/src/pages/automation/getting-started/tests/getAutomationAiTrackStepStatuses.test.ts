import {describe, expect, it} from 'vitest';

import getAutomationAiTrackStepStatuses from '../getAutomationAiTrackStepStatuses';

describe('getAutomationAiTrackStepStatuses', () => {
    it('starts on the MCP step', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: false,
                aiProviderReady: true,
                mcpAvailable: true,
                mcpUsed: false,
            })
        ).toEqual({aiHub: 'upcoming', aiProvider: 'complete', mcp: 'current'});
    });

    it('moves to the AI Hub step once the MCP server was used', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: false,
                aiProviderReady: true,
                mcpAvailable: true,
                mcpUsed: true,
            })
        ).toEqual({aiHub: 'current', aiProvider: 'complete', mcp: 'complete'});
    });

    it('ticks the AI Hub step even before the MCP server was used', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: true,
                aiProviderReady: true,
                mcpAvailable: true,
                mcpUsed: false,
            })
        ).toEqual({aiHub: 'complete', aiProvider: 'complete', mcp: 'current'});
    });

    it('starts on the AI Hub step when the MCP server is unavailable', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: false,
                aiProviderReady: true,
                mcpAvailable: false,
                mcpUsed: false,
            })
        ).toEqual({aiHub: 'current', aiProvider: 'complete', mcp: 'current'});
    });

    it('ticks both steps once both were used', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: true,
                aiProviderReady: true,
                mcpAvailable: true,
                mcpUsed: true,
            })
        ).toEqual({aiHub: 'complete', aiProvider: 'complete', mcp: 'complete'});
    });

    it('holds the AI Hub step until an AI provider is ready', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: false,
                aiProviderReady: false,
                mcpAvailable: false,
                mcpUsed: false,
            })
        ).toEqual({aiHub: 'upcoming', aiProvider: 'current', mcp: 'current'});
    });

    it('does not hold the MCP step when no AI provider is ready', () => {
        expect(
            getAutomationAiTrackStepStatuses({
                aiHubUsed: false,
                aiProviderReady: false,
                mcpAvailable: true,
                mcpUsed: true,
            })
        ).toEqual({aiHub: 'upcoming', aiProvider: 'current', mcp: 'complete'});
    });
});
