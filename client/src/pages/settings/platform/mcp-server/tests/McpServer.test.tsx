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
import {createSections} from '../components/tests/managementMcpToolGroupFixtures';

const SECRET_URL = 'https://app.example.com/api/management/secret-key/mcp';

const hoisted = vi.hoisted(() => ({
    error: null as Error | null,
    isLoading: false,
    mutate: vi.fn(),
    sections: [] as unknown[],
    setAreaEnabled: vi.fn(),
    setSectionEnabled: vi.fn(),
    setToolEnabled: vi.fn(),
    urlQueryOptions: [] as Array<{enabled?: boolean} | undefined>,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useManagementMcpServerCanonicalUrlQuery: () => ({
        data: {managementMcpServerCanonicalUrl: 'https://app.example.com/api/management/mcp'},
    }),
    useManagementMcpServerUrlQuery: (_variables: unknown, options?: {enabled?: boolean}) => {
        hoisted.urlQueryOptions.push(options);

        return {data: options?.enabled ? {managementMcpServerUrl: SECRET_URL} : undefined};
    },
    useUpdateManagementMcpServerUrlMutation: () => ({mutate: hoisted.mutate}),
}));

vi.mock('../hooks/useManagementMcpTools', () => ({
    default: () => ({
        error: hoisted.error,
        isLoading: hoisted.isLoading,
        sections: hoisted.sections,
        setAreaEnabled: hoisted.setAreaEnabled,
        setSectionEnabled: hoisted.setSectionEnabled,
        setToolEnabled: hoisted.setToolEnabled,
    }),
}));

vi.mock('@/shared/components/mcp-server/McpServerConfigurationCode', () => ({
    default: ({
        codeSnippet,
        onRefresh,
        sensitive = true,
    }: {
        codeSnippet: string;
        onRefresh?: () => void;
        sensitive?: boolean;
    }) => (
        <div data-testid={sensitive ? 'mcp-server-secret-url' : 'mcp-server-url'}>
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

const setEdition = (edition: 'CE' | 'EE') =>
    applicationInfoStore.setState({application: {edition}} as Parameters<typeof applicationInfoStore.setState>[0]);

const setExternalIssuer = (externalIssuer: boolean) =>
    applicationInfoStore.setState({
        oauth2: {authorizationServer: {enabled: true}, resourceServer: {externalIssuer}},
    });

describe('McpServer', () => {
    beforeEach(() => {
        hoisted.error = null;
        hoisted.isLoading = false;
        hoisted.mutate.mockClear();
        hoisted.sections = createSections();
        hoisted.setAreaEnabled.mockClear();
        hoisted.setSectionEnabled.mockClear();
        hoisted.setToolEnabled.mockClear();
        hoisted.urlQueryOptions.length = 0;

        setAuthorities([AUTHORITIES.ADMIN]);
        setEdition('EE');
        setExternalIssuer(false);
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    it('shows only Sections on the Tools tab', () => {
        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        const headings = screen.getAllByRole('heading').map((heading) => heading.textContent);

        expect(headings).toEqual(['Sections']);
        expect(screen.queryByRole('switch', {name: 'Turn Platform on or off'})).not.toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn Embedded on or off'})).toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn Data tables on or off'})).not.toBeDisabled();
        expect(screen.queryByText('Only admins can change which tools are on.')).not.toBeInTheDocument();
    });

    it('shows Automation areas between the Automation and Embedded rows', () => {
        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        const automationSwitch = screen.getByRole('switch', {name: 'Turn Automation on or off'});
        const dataTablesSwitch = screen.getByRole('switch', {name: 'Turn Data tables on or off'});
        const embeddedSwitch = screen.getByRole('switch', {name: 'Turn Embedded on or off'});

        expect(
            automationSwitch.compareDocumentPosition(dataTablesSwitch) & Node.DOCUMENT_POSITION_FOLLOWING
        ).toBeTruthy();
        expect(
            dataTablesSwitch.compareDocumentPosition(embeddedSwitch) & Node.DOCUMENT_POSITION_FOLLOWING
        ).toBeTruthy();
    });

    it('disables the Automation areas while Automation is off', () => {
        hoisted.sections = createSections({automationEnabled: false});

        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.getByRole('switch', {name: 'Turn Data tables on or off'})).toBeDisabled();
        expect(screen.getByText('Turn Automation on to choose areas.')).toBeInTheDocument();
    });

    it('tells members once that only admins can change tools', () => {
        setAuthorities([AUTHORITIES.USER]);

        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.getAllByText('Only admins can change which tools are on.')).toHaveLength(1);
        expect(screen.getByRole('switch', {name: 'Turn Embedded on or off'})).toBeDisabled();
        expect(screen.getByRole('switch', {name: 'Turn Data tables on or off'})).toBeDisabled();
    });

    it('sends each switch to its own setter', () => {
        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        fireEvent.click(screen.getByRole('switch', {name: 'Turn Data tables on or off'}));

        expect(hoisted.setAreaEnabled).toHaveBeenCalledWith('DATA_TABLES', false);
        expect(hoisted.setSectionEnabled).not.toHaveBeenCalled();

        fireEvent.click(screen.getByRole('switch', {name: 'Turn Embedded on or off'}));

        expect(hoisted.setSectionEnabled).toHaveBeenCalledWith('EMBEDDED', false);
        expect(hoisted.setAreaEnabled).toHaveBeenCalledTimes(1);
    });

    it('opens the tools of an area from its row', () => {
        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.queryByText('deleteDataTable description')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: /^Data tables/}));

        expect(screen.getByText('deleteDataTable description')).toBeInTheDocument();
    });

    it('shows an error instead of an empty list when the tools cannot be loaded', () => {
        hoisted.error = new Error('failed');
        hoisted.sections = [];

        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.getByText('Some error occurred.')).toBeInTheDocument();
        expect(screen.queryByRole('heading', {name: 'Sections'})).not.toBeInTheDocument();
    });

    it('keeps the loaded tools when a refresh fails', () => {
        hoisted.error = new Error('failed');

        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.queryByText('Some error occurred.')).not.toBeInTheDocument();
        expect(screen.getByRole('switch', {name: 'Turn Embedded on or off'})).toBeInTheDocument();
    });

    it('does not show an empty list while the tools load', () => {
        hoisted.isLoading = true;
        hoisted.sections = [];

        renderMcpServer();

        fireEvent.mouseDown(screen.getByRole('tab', {name: 'Tools'}));

        expect(screen.queryByRole('heading', {name: 'Sections'})).not.toBeInTheDocument();
    });

    it('shows the connect content on the Connect tab by default', () => {
        renderMcpServer();

        expect(screen.getByRole('tab', {name: 'Connect'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByRole('tab', {name: 'Tools'})).toHaveAttribute('aria-selected', 'false');
        expect(screen.getByTestId('mcp-server-configuration')).toBeInTheDocument();
    });

    it('shows the Connections link only for admins on EE', () => {
        const {unmount} = renderMcpServer();

        expect(screen.getByRole('link', {name: /Connections/})).toHaveAttribute(
            'href',
            '/settings/registered-clients?scope=mcp:management'
        );

        unmount();

        setAuthorities([AUTHORITIES.USER]);

        const {unmount: unmountMember} = renderMcpServer();

        expect(screen.queryByRole('link', {name: /Connections/})).not.toBeInTheDocument();

        unmountMember();

        setAuthorities([AUTHORITIES.ADMIN]);
        setEdition('CE');

        renderMcpServer();

        expect(screen.queryByRole('link', {name: /Connections/})).not.toBeInTheDocument();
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

    it('shows the address for apps in Claude to everybody on EE in Automation mode', () => {
        const APPS_URL = 'https://app.example.com/api/management/mcp/apps';

        setAuthorities([AUTHORITIES.USER]);

        const {unmount} = renderMcpServer();

        expect(screen.getByText(APPS_URL)).toBeInTheDocument();

        unmount();

        setEdition('CE');

        const {unmount: unmountCommunityEdition} = renderMcpServer();

        expect(screen.queryByText(APPS_URL)).not.toBeInTheDocument();

        unmountCommunityEdition();

        setEdition('EE');
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderMcpServer();

        expect(screen.queryByText(APPS_URL)).not.toBeInTheDocument();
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

    it('shows only the connect panel and the address for apps in Claude without an external issuer', () => {
        renderMcpServer();

        expect(screen.getByTestId('mcp-server-configuration')).toHaveAttribute(
            'data-mcp-server-url',
            'https://app.example.com/api/management/mcp'
        );
        expect(screen.getAllByRole('heading').map((heading) => heading.textContent)).toEqual([
            'See in-app apps inside Claude',
        ]);
        expect(screen.getAllByRole('link').map((link) => link.textContent)).toEqual(['Connections']);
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
