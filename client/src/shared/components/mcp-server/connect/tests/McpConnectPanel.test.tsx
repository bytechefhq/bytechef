import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpConnectPanel from '../McpConnectPanel';

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: ({codeSnippet, onRefresh}: {codeSnippet: string; onRefresh?: () => void}) => (
        <div>
            <pre data-testid="code-snippet">{codeSnippet}</pre>

            {onRefresh && <button onClick={onRefresh}>Regenerate</button>}
        </div>
    ),
}));

const MCP_SERVER_URL = 'https://example.com/api/automation/secret/mcp';

const setAuthorizationServerEnabled = (enabled: boolean) =>
    applicationInfoStore.setState({oauth2: {authorizationServer: {enabled}, resourceServer: {externalIssuer: false}}});

describe('McpConnectPanel', () => {
    beforeEach(() => {
        setAuthorizationServerEnabled(false);
    });

    it('selects Claude by default and switches to Cursor on click', async () => {
        const user = userEvent.setup();

        render(<McpConnectPanel mcpServerUrl={MCP_SERVER_URL} />);

        expect(screen.getByRole('heading', {name: 'Connect to Claude'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Claude$/})).toHaveAttribute('aria-pressed', 'true');

        await user.click(screen.getByRole('button', {name: /^Cursor$/}));

        expect(screen.getByRole('heading', {name: 'Connect to Cursor'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: /^Cursor$/})).toHaveAttribute('aria-pressed', 'true');
    });

    it('renders a client select when its container is narrow', () => {
        render(<McpConnectPanel mcpServerUrl={MCP_SERVER_URL} />);

        const clientList = screen.getByRole('group', {name: 'Pick your client'});

        expect(clientList).toHaveClass('hidden', '@2xl:flex');
        expect(screen.getByRole('combobox', {name: 'Client'}).closest('.\\@2xl\\:hidden')).not.toBeNull();
    });

    it('uses OAuth steps only when the authorization server is enabled', () => {
        const {unmount} = render(<McpConnectPanel authenticationRequired mcpServerUrl={MCP_SERVER_URL} />);

        expect(screen.queryByRole('tab', {name: 'One click'})).not.toBeInTheDocument();
        expect(screen.queryByText('Sign in')).not.toBeInTheDocument();

        unmount();

        setAuthorizationServerEnabled(true);

        render(<McpConnectPanel authenticationRequired mcpServerUrl={MCP_SERVER_URL} />);

        expect(screen.getByRole('tab', {name: 'One click'})).toBeInTheDocument();
        expect(screen.getByText('Sign in')).toBeInTheDocument();
    });

    it('shows the ByteChef plugin step for Claude Code only when asked for', async () => {
        const user = userEvent.setup();

        const {unmount} = render(<McpConnectPanel mcpServerUrl={MCP_SERVER_URL} />);

        await user.click(screen.getByRole('button', {name: /^Claude Code$/}));

        expect(screen.queryByText('Install the ByteChef plugin')).not.toBeInTheDocument();

        unmount();

        render(<McpConnectPanel bytechefSkills mcpServerUrl={MCP_SERVER_URL} />);

        await user.click(screen.getByRole('button', {name: /^Claude Code$/}));

        expect(screen.getAllByText('Install the ByteChef plugin').length).toBeGreaterThan(0);
    });

    it('never shows an API key when authentication is not required', () => {
        setAuthorizationServerEnabled(true);

        const {container} = render(<McpConnectPanel authenticationRequired={false} mcpServerUrl={MCP_SERVER_URL} />);

        expect(container.textContent).not.toContain('YOUR_API_KEY');
    });

    it('uses the given API key source', () => {
        render(
            <McpConnectPanel
                apiKeySource="an admin API key created under Settings → Admin API Keys"
                authenticationRequired
                mcpServerUrl={MCP_SERVER_URL}
            />
        );

        expect(screen.getAllByText(/an admin API key created under Settings → Admin API Keys/).length).toBeGreaterThan(
            0
        );
    });

    it('shows the URL once, inside the client steps, with one regenerate button per tab', async () => {
        const user = userEvent.setup();
        const onRefresh = vi.fn();

        render(<McpConnectPanel authenticationRequired={false} mcpServerUrl={MCP_SERVER_URL} onRefresh={onRefresh} />);

        expect(screen.queryByText('Server URL')).not.toBeInTheDocument();

        const expectedRegenerateButtons: Record<string, number> = {
            'Any MCP client': 1,
            ChatGPT: 1,
            Claude: 1,
            'Claude Code': 1,
            'Codex CLI': 1,
            Cursor: 0,
            'Devin Desktop': 1,
            'VS Code': 0,
        };

        for (const [clientTitle, expectedCount] of Object.entries(expectedRegenerateButtons)) {
            await user.click(screen.getByRole('button', {name: new RegExp(`^${clientTitle}$`)}));

            expect(screen.queryAllByRole('button', {name: 'Regenerate'}), clientTitle).toHaveLength(expectedCount);
        }

        for (const clientTitle of ['Cursor', 'VS Code']) {
            await user.click(screen.getByRole('button', {name: new RegExp(`^${clientTitle}$`)}));
            await user.click(screen.getByRole('tab', {name: 'Manual'}));

            expect(screen.getAllByRole('button', {name: 'Regenerate'}), `${clientTitle} Manual`).toHaveLength(1);
        }

        await user.click(screen.getByRole('button', {name: 'Regenerate'}));

        expect(onRefresh).toHaveBeenCalledTimes(1);
    });

    it('shows no regenerate button without onRefresh', () => {
        render(<McpConnectPanel mcpServerUrl={MCP_SERVER_URL} />);

        expect(screen.queryByRole('button', {name: 'Regenerate'})).not.toBeInTheDocument();
    });
});
