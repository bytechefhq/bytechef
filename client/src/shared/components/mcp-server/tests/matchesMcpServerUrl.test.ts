import {describe, expect, it} from 'vitest';

import matchesMcpServerUrl from '../utils/matchesMcpServerUrl';

describe('matchesMcpServerUrl', () => {
    it.each([
        ['https://mcp.notion.com/mcp', 'https://mcp.notion.com/mcp', true],
        ['https://mcp.notion.com/mcp', ' HTTPS://MCP.Notion.com/mcp/ ', true],
        ['https://mcp.notion.com/mcp', 'https://mcp.notion.com/MCP', false],
        ['https://mcp.notion.com/mcp', 'https://mcp.linear.app/mcp', false],
        ['https://{shop}.example.com/mcp', 'https://acme.example.com/mcp', true],
        ['https://{shop}.example.com/mcp', 'https://a/b.example.com/mcp', false],
        ['https://mcp.notion.com/mcp', undefined, false],
    ])('matches %s with %s: %s', (catalogUrl, connectionUrl, expected) => {
        expect(matchesMcpServerUrl(catalogUrl, connectionUrl)).toBe(expected);
    });
});
