import DataSyncSummaryStep from '@/pages/automation/data-syncs/components/wizard/DataSyncSummaryStep';
import {DataSyncElementKind, DataSyncTriggerType} from '@/shared/middleware/graphql';
import {render, screen, within} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<typeof import('@/shared/middleware/graphql')>('@/shared/middleware/graphql');

    return {
        ...actual,
        useClusterElementDefinitionQuery: () => ({
            data: {
                clusterElementDefinition: {
                    properties: [
                        {label: 'Base', name: 'baseId', type: 'STRING'},
                        {controlType: 'PASSWORD', label: 'Token', name: 'token', type: 'STRING'},
                        {displayCondition: 'advanced', label: 'Inactive', name: 'inactive', type: 'STRING'},
                    ],
                },
            },
        }),
    };
});

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: () => ({
        data: {
            clusterElements: [
                {name: 'read', title: 'Read rows', type: 'SOURCE'},
                {name: 'write', title: 'Write rows', type: 'DESTINATION'},
            ],
            connection: {},
            name: 'airtable',
            title: 'Airtable',
        },
    }),
}));

vi.mock('@/shared/queries/automation/connections.queries', () => ({
    useGetWorkspaceConnectionsQuery: () => ({data: [{id: 7, name: 'My Airtable'}], isSuccess: true}),
}));

vi.mock('@/shared/queries/platform/useFormDisplayConditions', () => ({
    default: () => ({displayConditions: {advanced: false}, isEvaluating: false}),
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 1}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 1}),
}));

const source = {
    componentName: 'airtable',
    componentVersion: 1,
    connectionId: '7',
    id: '1',
    kind: DataSyncElementKind.Source,
    operationName: 'read',
    parameters: {baseId: 'appOne', inactive: 'stale', token: 'hunter2'},
};

const destination = {
    ...source,
    connectionId: null,
    id: '2',
    kind: DataSyncElementKind.Destination,
    operationName: 'write',
    parameters: {baseId: 'appTwo'},
};

const processor = {
    ...destination,
    id: '3',
    kind: DataSyncElementKind.Processor,
    parameters: {
        mappings: [
            {destinationField: 'fullName', sourceField: 'name'},
            {destinationField: '', sourceField: 'email'},
        ],
    },
};

const renderStep = (overrides: Record<string, unknown> = {}) =>
    render(
        <DataSyncSummaryStep
            dataSync={
                {
                    elements: [source, destination, processor],
                    id: '10',
                    triggerParameters: {frequencyKind: 'DAILY', timeOfDay: '09:00', timezone: 'Europe/Zagreb'},
                    triggerType: DataSyncTriggerType.Schedule,
                    ...overrides,
                } as never
            }
        />
    );

const section = (name: string) => within(screen.getByRole('region', {name}));

describe('DataSyncSummaryStep', () => {
    it('shows the schedule and its timezone', () => {
        renderStep();

        expect(section('Trigger').getByText('Daily at 09:00')).toBeInTheDocument();
        expect(section('Trigger').getByText('Europe/Zagreb')).toBeInTheDocument();
    });

    it('shows component, operation, connection and parameters of each side', () => {
        renderStep();

        expect(section('Source').getByText('Airtable')).toBeInTheDocument();
        expect(section('Source').getByText('Read rows')).toBeInTheDocument();
        expect(section('Source').getByText('My Airtable')).toBeInTheDocument();
        expect(section('Source').getByText('appOne')).toBeInTheDocument();

        expect(section('Destination').getByText('Write rows')).toBeInTheDocument();
        expect(section('Destination').getByText('Not selected')).toBeInTheDocument();
        expect(section('Destination').getByText('appTwo')).toBeInTheDocument();
    });

    it('hides inactive properties and masks passwords', () => {
        renderStep();

        expect(screen.queryByText('stale')).not.toBeInTheDocument();
        expect(screen.getByText('Token')).toBeInTheDocument();
        expect(screen.queryByText('hunter2')).not.toBeInTheDocument();
    });

    it('lists only the complete mappings', () => {
        renderStep();

        const mappingItems = section('Mapping').getAllByRole('listitem');

        expect(mappingItems).toHaveLength(1);
        expect(mappingItems[0]).toHaveTextContent('name to fullName');
    });

    it('marks the missing parts as not configured', () => {
        renderStep({elements: [], triggerParameters: null, triggerType: DataSyncTriggerType.Manual});

        expect(section('Trigger').getByText('Manual')).toBeInTheDocument();
        expect(screen.getAllByText('Not configured yet.')).toHaveLength(3);
    });
});
