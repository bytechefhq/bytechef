import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServer from '../McpServer';

vi.mock('@/shared/middleware/graphql', () => ({
    useManagementMcpServerCanonicalUrlQuery: () => ({
        data: {managementMcpServerCanonicalUrl: 'https://app.example.com/api/management/mcp'},
    }),
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/shared/layout/Header', () => ({
    default: () => null,
}));

vi.mock('@/shared/components/mcp-server/connect/McpConnectPanel', () => ({
    default: ({
        apiKeySource,
        authenticationRequired,
        mcpServerUrl,
        onRefresh,
        sensitive,
    }: {
        apiKeySource?: string;
        authenticationRequired?: boolean;
        mcpServerUrl: string;
        onRefresh?: () => void;
        sensitive?: boolean;
    }) => (
        <div
            data-api-key-source={apiKeySource}
            data-authentication-required={String(authenticationRequired)}
            data-mcp-server-url={mcpServerUrl}
            data-sensitive={String(sensitive)}
            data-testid="mcp-server-configuration"
        >
            {onRefresh && <button onClick={onRefresh}>Regenerate canonical</button>}
        </div>
    ),
}));

const renderMcpServer = () =>
    render(
        <MemoryRouter>
            <McpServer />
        </MemoryRouter>
    );

const setAuthorizationServerEnabled = (enabled: boolean) =>
    applicationInfoStore.setState({oauth2: {authorizationServer: {enabled}}});

describe('McpServer', () => {
    beforeEach(() => {
        setAuthorizationServerEnabled(false);
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    it('offers no switch to turn authentication off', () => {
        renderMcpServer();

        expect(screen.queryByRole('switch')).not.toBeInTheDocument();
        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-authentication-required',
            'undefined'
        );
    });

    it('does not mark the secret-less management url as sensitive', () => {
        renderMcpServer();

        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute('data-sensitive', 'false');
    });

    it('shows the canonical url under the MCP server URL heading', () => {
        renderMcpServer();

        expect(screen.getByRole('heading', {name: 'MCP server URL'})).toBeInTheDocument();
        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-mcp-server-url',
            'https://app.example.com/api/management/mcp'
        );
    });

    describe('in Automation mode', () => {
        it("asks for the member's own DEVELOPMENT workspace API key", () => {
            renderMcpServer();

            expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
                'data-api-key-source',
                'your own DEVELOPMENT API key created under Settings → API Keys of your workspace'
            );
        });

        it('keeps the admin API key for administration scripts, not for coding agents', () => {
            renderMcpServer();

            expect(screen.getByText(/Do not give an admin key to a coding agent/)).toBeInTheDocument();
            expect(screen.getByText(/It works in every environment/)).toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Settings → Admin API Keys'})).toHaveAttribute(
                'href',
                '/settings/admin-api-keys'
            );
            expect(screen.getByText(/belongs to one workspace and one environment/)).toBeInTheDocument();
        });

        it('links to the workspace API keys page and explains the X-ENVIRONMENT header', () => {
            renderMcpServer();

            expect(screen.getByRole('link', {name: 'Settings → API Keys'})).toHaveAttribute(
                'href',
                '/automation/settings/workspace-api-keys'
            );
            expect(
                screen.getByText(/X-ENVIRONMENT header other than the key's environment is refused/)
            ).toBeInTheDocument();
        });

        it('offers OAuth2 sign-in only when the authorization server is enabled', () => {
            const {unmount} = renderMcpServer();

            expect(screen.queryByText(/sign in with your ByteChef account/)).not.toBeInTheDocument();

            unmount();

            setAuthorizationServerEnabled(true);

            renderMcpServer();

            expect(screen.getByText(/sign in with your ByteChef account/)).toBeInTheDocument();
        });
    });

    describe('in Embedded mode', () => {
        beforeEach(() => {
            usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});
        });

        it('asks for an admin API key', () => {
            renderMcpServer();

            expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
                'data-api-key-source',
                'an admin API key created under Settings → Admin API Keys'
            );
            expect(screen.getByRole('link', {name: 'Settings → Admin API Keys'})).toHaveAttribute(
                'href',
                '/settings/admin-api-keys'
            );
            expect(screen.getByText(/An admin key works in every environment/)).toBeInTheDocument();
        });

        it('says that embedded API keys are not accepted', () => {
            renderMcpServer();

            expect(screen.getByText('Embedded API keys are not accepted by this server.')).toBeInTheDocument();
            expect(screen.queryByRole('link', {name: 'Settings → API Keys'})).not.toBeInTheDocument();
        });
    });

    it('shows no url for external identity providers', () => {
        renderMcpServer();

        expect(screen.queryByRole('group', {name: 'URL for external identity providers'})).not.toBeInTheDocument();
        expect(screen.queryAllByRole('button')).toHaveLength(0);
    });
});
