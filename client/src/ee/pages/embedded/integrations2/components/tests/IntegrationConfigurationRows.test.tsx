import {IntegrationInstanceConfiguration} from '@/ee/shared/middleware/embedded/configuration';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import IntegrationConfigurationRows from '../IntegrationConfigurationRows';

vi.mock('@/ee/pages/embedded/integration-instance-configurations2/hooks/useLatestPublishedIntegrationVersions', () => ({
    useLatestPublishedIntegrationVersions: () => new Map([[7, 4]]),
}));

vi.mock(
    '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/useMcpWorkflowIdsByConfigurationId',
    () => ({
        useMcpWorkflowIdsByConfigurationId: () => new Map([[2, new Set(['w1'])]]),
    })
);

vi.mock('@/ee/pages/embedded/integration-instance-configurations2/components/ConfigurationRow', () => ({
    default: ({
        configuration,
        embedded,
        latestPublishedVersion,
        mcpWorkflowIds,
        nested,
        onOpenChange,
        open,
    }: {
        configuration: IntegrationInstanceConfiguration;
        embedded?: boolean;
        latestPublishedVersion?: number;
        mcpWorkflowIds?: Set<string>;
        nested?: boolean;
        onOpenChange: (open: boolean) => void;
        open: boolean;
    }) => (
        <li
            data-embedded={String(!!embedded)}
            data-latest-version={latestPublishedVersion}
            data-mcp-workflow-ids={[...(mcpWorkflowIds ?? [])].join(',')}
            data-nested={String(!!nested)}
            data-open={String(open)}
            data-testid="configuration-row"
        >
            {configuration.name}

            <button onClick={() => onOpenChange(!open)} type="button">
                Toggle {configuration.name}
            </button>
        </li>
    ),
}));

const configurations = [
    {id: 1, integrationId: 7, integrationVersion: 3, name: 'Production'},
    {id: 2, integrationId: 7, integrationVersion: 4, name: 'Staging'},
] as IntegrationInstanceConfiguration[];

describe('IntegrationConfigurationRows', () => {
    it('draws each configuration as a nested new-style row with its latest version and MCP workflows', () => {
        render(<IntegrationConfigurationRows configurations={configurations} />);

        const rows = screen.getAllByTestId('configuration-row');

        expect(screen.getByRole('list', {name: 'Configurations'})).toBeInTheDocument();
        expect(rows.map((row) => row.dataset.nested)).toEqual(['true', 'true']);
        expect(rows.map((row) => row.dataset.embedded)).toEqual(['true', 'true']);
        expect(rows.map((row) => row.dataset.latestVersion)).toEqual(['4', '4']);
        expect(rows.map((row) => row.dataset.mcpWorkflowIds)).toEqual(['', 'w1']);
    });

    it('draws standalone rows when they are not embedded in an integration row', () => {
        render(<IntegrationConfigurationRows configurations={configurations} embedded={false} />);

        expect(screen.getAllByTestId('configuration-row').map((row) => row.dataset.embedded)).toEqual([
            'false',
            'false',
        ]);
    });

    it('opens every configuration and lets each one close', async () => {
        render(<IntegrationConfigurationRows configurations={configurations} />);

        await userEvent.click(screen.getByRole('button', {name: 'Toggle Production'}));

        expect(screen.getAllByTestId('configuration-row').map((row) => row.dataset.open)).toEqual(['false', 'true']);
    });
});
