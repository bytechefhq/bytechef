import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

import McpConnectClientDetail from '../McpConnectClientDetail';
import {MCP_CONNECT_CLIENTS, McpConnectClientI} from '../mcpConnectClients';

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: ({codeSnippet, onRefresh}: {codeSnippet: string; onRefresh?: () => void}) => (
        <div>
            <pre data-testid="code-snippet">{codeSnippet}</pre>

            {onRefresh && <button onClick={onRefresh}>Regenerate</button>}
        </div>
    ),
}));

const MCP_SERVER_URL = 'https://example.com/api/automation/secret/mcp';
const API_KEY_SOURCE = 'an API key created under Settings';
const THEN_TRY_PROMPT = 'What ByteChef tools do you have? List a few things you could run for me.';

const getClient = (id: string): McpConnectClientI => MCP_CONNECT_CLIENTS.find((client) => client.id === id)!;

const getCodeSnippets = () => screen.queryAllByTestId('code-snippet').map((element) => element.textContent ?? '');

describe('McpConnectClientDetail', () => {
    it('shows the docs link and both tabs for Cursor in API_KEY mode', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('cursor')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
            />
        );

        expect(screen.getByRole('heading', {name: 'Connect to Cursor'})).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /Cursor docs/})).toHaveAttribute(
            'href',
            'https://cursor.com/docs/context/mcp'
        );
        expect(screen.getByRole('tab', {name: 'One click'})).toBeInTheDocument();
        expect(screen.getByRole('tab', {name: 'Manual'})).toBeInTheDocument();
    });

    it('hides the tab list when a client has one tab', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('devin-desktop')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
            />
        );

        expect(screen.queryByRole('tablist')).not.toBeInTheDocument();
        expect(screen.getByText('Formerly Windsurf')).toBeInTheDocument();
        expect(getCodeSnippets()[0]).toContain(MCP_SERVER_URL);
    });

    it('lists the step instruction and the API key note as two items', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('devin-desktop')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
            />
        );

        const items = screen.getAllByRole('listitem').map((item) => item.textContent);

        expect(items).toContain('Add a custom server, paste this configuration and save.');
        expect(items).toContain(`Replace YOUR_API_KEY with ${API_KEY_SOURCE}.`);
    });

    it('lists an API key alternative as its own or item', () => {
        render(
            <McpConnectClientDetail
                apiKeyAlternative="an admin API key, for scripts"
                apiKeySource={API_KEY_SOURCE}
                client={getClient('devin-desktop')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
            />
        );

        expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
            expect.stringContaining('Add a custom server'),
            'Add a custom server, paste this configuration and save.',
            `Replace YOUR_API_KEY with ${API_KEY_SOURCE}`,
            'or an admin API key, for scripts.',
        ]);
    });

    it('shows a single paragraph when the step needs no API key', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('devin-desktop')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="URL_ONLY"
            />
        );

        expect(screen.getByText('Add a custom server, paste this configuration and save.').tagName).toBe('P');
        expect(screen.queryByText(/Replace YOUR_API_KEY/)).not.toBeInTheDocument();
    });

    it('renders the Add to Cursor action with the install href', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('cursor')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="URL_ONLY"
            />
        );

        expect(screen.getByRole('link', {name: /Add to Cursor/})).toHaveAttribute(
            'href',
            expect.stringMatching(/^cursor:\/\/anysphere\.cursor-deeplink\/mcp\/install\?name=ByteChef&config=/)
        );
    });

    it('shows the ChatGPT notice instead of steps in API_KEY mode', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('chatgpt')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
            />
        );

        expect(screen.getByText(/ChatGPT can't send API keys/)).toBeInTheDocument();
        expect(getCodeSnippets()).toHaveLength(0);
    });

    it('copies the Then try prompt', async () => {
        const user = userEvent.setup();

        const writeTextSpy = vi.spyOn(navigator.clipboard, 'writeText');

        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('claude')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="URL_ONLY"
            />
        );

        expect(screen.getByText(THEN_TRY_PROMPT)).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Copy prompt'}));

        expect(writeTextSpy).toHaveBeenCalledWith(THEN_TRY_PROMPT);
        expect(await screen.findByRole('button', {name: 'Prompt copied'})).toBeInTheDocument();
    });

    it('does not confirm the copy when the clipboard write fails', async () => {
        const user = userEvent.setup();

        const writeTextSpy = vi
            .spyOn(navigator.clipboard, 'writeText')
            .mockRejectedValue(new Error('Clipboard access denied'));

        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('claude')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="URL_ONLY"
            />
        );

        await user.click(screen.getByRole('button', {name: 'Copy prompt'}));

        await waitFor(() => expect(writeTextSpy).toHaveBeenCalled());

        expect(screen.getByRole('button', {name: 'Copy prompt'})).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Prompt copied'})).not.toBeInTheDocument();
    });

    it('rebuilds snippets when the URL changes', () => {
        const newUrl = 'https://example.com/api/automation/regenerated/mcp';

        const {rerender} = render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('claude-code')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="URL_ONLY"
            />
        );

        rerender(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('claude-code')}
                mcpServerUrl={newUrl}
                mode="URL_ONLY"
            />
        );

        expect(getCodeSnippets().some((snippet) => snippet.includes(newUrl))).toBe(true);
        expect(getCodeSnippets().some((snippet) => snippet.includes(MCP_SERVER_URL))).toBe(false);
    });

    it('puts regenerate only on the first snippet that contains the URL', () => {
        render(
            <McpConnectClientDetail
                apiKeySource={API_KEY_SOURCE}
                client={getClient('claude')}
                mcpServerUrl={MCP_SERVER_URL}
                mode="API_KEY"
                onRefresh={vi.fn()}
            />
        );

        expect(getCodeSnippets()).toHaveLength(3);
        expect(screen.getAllByRole('button', {name: 'Regenerate'})).toHaveLength(1);
        expect(getCodeSnippets()[0]).toBe(MCP_SERVER_URL);
    });
});
