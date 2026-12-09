import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {AUTHORITIES} from '@/shared/constants';
import {UserI} from '@/shared/models/user.model';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpServer from '../McpServer';

const SECRET_URL = 'https://app.example.com/api/management/secret-key/mcp';

const hoisted = vi.hoisted(() => ({
    mutate: vi.fn(),
    urlQueryOptions: [] as Array<{enabled?: boolean} | undefined>,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useManagementMcpServerCanonicalUrlQuery: () => ({
        data: {managementMcpServerCanonicalUrl: 'https://app.example.com/api/management/mcp'},
    }),
    useManagementMcpServerUrlQuery: (_variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.urlQueryOptions.push(options);

        return {data: options?.enabled ? {managementMcpServerUrl: SECRET_URL} : undefined};
    },
    useUpdateManagementMcpServerUrlMutation: () => ({mutate: hoisted.mutate}),
}));

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: ({codeSnippet, onRefresh}: {codeSnippet: string; onRefresh?: () => void}) => (
        <div data-testid="mcp-server-secret-url">
            {codeSnippet}

            {onRefresh && <button onClick={onRefresh}>Regenerate server URL</button>}
        </div>
    ),
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/shared/layout/Header', () => ({
    default: () => null,
}));

vi.mock('@/shared/components/mcp-server/connect/McpConnectPanel', () => ({
    default: ({
        apiKeyAlternative,
        apiKeySource,
        authenticationRequired,
        mcpServerUrl,
        onRefresh,
        sensitive,
    }: {
        apiKeyAlternative?: string;
        apiKeySource?: string;
        authenticationRequired?: boolean;
        mcpServerUrl: string;
        onRefresh?: () => void;
        sensitive?: boolean;
    }) => (
        <div
            data-api-key-alternative={apiKeyAlternative}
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
        <QueryClientProvider client={new QueryClient()}>
            <MemoryRouter>
                <McpServer />
            </MemoryRouter>
        </QueryClientProvider>
    );

const setAuthorities = (authorities: string[]) => authenticationStore.setState({account: {authorities} as UserI});

const setExternalIssuer = (externalIssuer: boolean) =>
    applicationInfoStore.setState({
        oauth2: {authorizationServer: {enabled: true}, resourceServer: {externalIssuer}},
    });

describe('McpServer', () => {
    beforeEach(() => {
        hoisted.mutate.mockClear();
        hoisted.urlQueryOptions.length = 0;

        setAuthorities([AUTHORITIES.ADMIN]);
        setExternalIssuer(false);
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    it('does not fetch the secret-key url without an external issuer', () => {
        renderMcpServer();

        expect(hoisted.urlQueryOptions.every((options) => options?.enabled === false)).toBe(true);
        expect(screen.queryByTestId('mcp-server-secret-url')).not.toBeInTheDocument();
    });

    it('shows the secret-key url for external identity providers when an external issuer is configured', () => {
        setExternalIssuer(true);

        renderMcpServer();

        expect(screen.getByRole('group', {name: 'URL for external identity providers'})).toBeInTheDocument();
        expect(screen.getByTestId('mcp-server-secret-url')).toHaveTextContent(SECRET_URL);
        expect(screen.getByText(/The token still has to carry the mcp:management scope/)).toBeInTheDocument();
    });

    it('hides the secret-key url from members even when an external issuer is configured', () => {
        setAuthorities([AUTHORITIES.USER]);
        setExternalIssuer(true);

        renderMcpServer();

        expect(hoisted.urlQueryOptions.every((options) => options?.enabled === false)).toBe(true);
        expect(screen.queryByRole('group', {name: 'URL for external identity providers'})).not.toBeInTheDocument();
        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-mcp-server-url',
            'https://app.example.com/api/management/mcp'
        );
    });

    it('regenerates the secret-key url', () => {
        setExternalIssuer(true);

        renderMcpServer();

        fireEvent.click(screen.getByRole('button', {name: 'Regenerate server URL'}));

        expect(hoisted.mutate).toHaveBeenCalledTimes(1);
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

    it("asks for the member's own workspace API key, or an admin key for scripts, in Automation mode", () => {
        renderMcpServer();

        const configuration = screen.getByTestId('mcp-server-configuration');

        expect(configuration).toHaveAttribute(
            'data-api-key-source',
            'your own workspace API key created under Settings → API Keys (a Development key is best for building workflows)'
        );
        expect(configuration).toHaveAttribute(
            'data-api-key-alternative',
            'an admin API key created under Settings → Admin API Keys, for administration scripts'
        );
    });

    it('asks for an Embedded API key in Embedded mode, with an admin API key for scripts', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderMcpServer();

        const configuration = screen.getByTestId('mcp-server-configuration');

        expect(configuration).toHaveAttribute(
            'data-api-key-source',
            'an Embedded API key created under Settings → API Keys (it reaches only the Embedded integration and automation tools, in its own environment)'
        );
        expect(configuration).toHaveAttribute(
            'data-api-key-alternative',
            'an admin API key created under Settings → Admin API Keys, for administration scripts'
        );
    });

    it('shows no url for external identity providers', () => {
        renderMcpServer();

        expect(screen.queryByRole('group', {name: 'URL for external identity providers'})).not.toBeInTheDocument();
        expect(screen.queryAllByRole('button')).toHaveLength(0);
    });
});
