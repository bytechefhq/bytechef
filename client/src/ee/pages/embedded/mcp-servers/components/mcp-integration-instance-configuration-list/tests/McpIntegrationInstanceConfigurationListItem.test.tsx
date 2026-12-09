import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import McpIntegrationInstanceConfigurationListItem from '../McpIntegrationInstanceConfigurationListItem';
import {McpIntegrationInstanceConfigurationItemType} from '../hooks/useMcpIntegrationInstanceConfigurationList';

const hoisted = vi.hoisted(() => ({
    integrationVersions: [] as {status: string; version: number}[],
}));

vi.mock('@/ee/shared/queries/embedded/integrationVersions.queries', () => ({
    useGetIntegrationVersionsQuery: () => ({data: hoisted.integrationVersions}),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({data: undefined}),
}));

vi.mock('../McpIntegrationInstanceConfigurationListItemDropdownMenu', () => ({default: () => null}));

vi.mock('../McpIntegrationInstanceConfigurationWorkflowList', () => ({default: () => null}));

vi.mock('../../McpIntegrationInstanceConfigurationWorkflowDialog', () => ({default: () => null}));

const mcpIntegrationInstanceConfiguration = {
    id: '1',
    integration: {componentName: 'hubspot', id: '9', name: 'HubSpot'},
    integrationInstanceConfigurationId: '21',
    integrationInstanceConfigurationName: 'Production',
    integrationVersion: 2,
    lastModifiedDate: null,
    mcpIntegrationInstanceConfigurationWorkflows: [],
    mcpServerId: '3',
} as unknown as McpIntegrationInstanceConfigurationItemType;

const renderListItem = () =>
    render(
        <TooltipProvider>
            <McpIntegrationInstanceConfigurationListItem
                mcpIntegrationInstanceConfiguration={mcpIntegrationInstanceConfiguration}
            />
        </TooltipProvider>
    );

describe('McpIntegrationInstanceConfigurationListItem', () => {
    beforeEach(() => {
        hoisted.integrationVersions = [];
    });

    it('shows the integration version with an upper-case V', () => {
        renderListItem();

        expect(screen.getByText('Production')).toBeInTheDocument();
        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });

    it('shows that a newer version is available when a later version is published', () => {
        hoisted.integrationVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'PUBLISHED', version: 3},
        ];

        renderListItem();

        expect(screen.getByText('Newer version available')).toBeInTheDocument();
    });

    it('does not show a newer version for a later draft', () => {
        hoisted.integrationVersions = [
            {status: 'PUBLISHED', version: 2},
            {status: 'DRAFT', version: 3},
        ];

        renderListItem();

        expect(screen.queryByText('Newer version available')).not.toBeInTheDocument();
    });
});
