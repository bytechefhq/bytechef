import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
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

describe('McpServer', () => {
    beforeEach(() => {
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

    it('shows only the connect panel for the canonical url', () => {
        renderMcpServer();

        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-mcp-server-url',
            'https://app.example.com/api/management/mcp'
        );
        expect(screen.queryByRole('heading')).not.toBeInTheDocument();
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });

    it("asks for the member's own DEVELOPMENT workspace API key, or an admin key for scripts, in Automation mode", () => {
        renderMcpServer();

        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-api-key-source',
            'your own DEVELOPMENT API key created under Settings → API Keys of your workspace (or, for administration scripts, an admin API key created under Settings → Admin API Keys)'
        );
    });

    it('asks for an admin API key in Embedded mode', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderMcpServer();

        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-api-key-source',
            'an admin API key created under Settings → Admin API Keys'
        );
    });

    it('shows no url for external identity providers', () => {
        renderMcpServer();

        expect(screen.queryByRole('group', {name: 'URL for external identity providers'})).not.toBeInTheDocument();
        expect(screen.queryAllByRole('button')).toHaveLength(0);
    });
});
