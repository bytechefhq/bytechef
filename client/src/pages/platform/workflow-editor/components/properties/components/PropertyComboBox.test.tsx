import {render, screen, userEvent} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyComboBox from './PropertyComboBox';

const hoisted = vi.hoisted(() => ({
    mockClusterElementContext: vi.fn(),
    mockClusterElementOptionsQuery: vi.fn(),
    mockNodeDetailsPanelStore: vi.fn(),
    mockOnValueChange: vi.fn(),
    mockWorkflowNodeOptionsQuery: vi.fn(),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: () => 1,
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore', () => ({
    default: (...args: unknown[]) => hoisted.mockNodeDetailsPanelStore(...args),
}));

vi.mock('@/pages/platform/workflow-editor/stores/useWorkflowEditorStore', () => ({
    default: () => ({
        rootClusterElementNodeData: undefined,
    }),
}));

vi.mock('@/shared/queries/platform/workflowNodeOptions.queries', () => ({
    useGetClusterElementNodeOptionsQuery: () => ({
        data: undefined,
        isLoading: false,
        isRefetching: false,
    }),
    useGetWorkflowNodeOptionsQuery: () => hoisted.mockWorkflowNodeOptionsQuery(),
}));

vi.mock('react-inlinesvg', () => ({
    default: () => null,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useClusterElementOptionsQuery: (...args: unknown[]) => hoisted.mockClusterElementOptionsQuery(...args),
}));

vi.mock('../ClusterElementContext', () => ({
    useClusterElementContext: () => hoisted.mockClusterElementContext(),
}));

beforeEach(() => {
    hoisted.mockOnValueChange.mockClear();

    hoisted.mockNodeDetailsPanelStore.mockReturnValue({
        currentNode: {
            connectionId: null,
            connections: [],
            workflowNodeName: 'test_1',
        },
        operationChangeInProgress: false,
    });

    hoisted.mockClusterElementContext.mockReturnValue(undefined);

    hoisted.mockClusterElementOptionsQuery.mockReturnValue({data: undefined, isLoading: false});

    hoisted.mockWorkflowNodeOptionsQuery.mockReturnValue({data: undefined, isLoading: false, isRefetching: false});
});

afterEach(() => {
    vi.clearAllMocks();
});

const defaultProps = {
    name: 'testCombo',
    onValueChange: hoisted.mockOnValueChange,
    options: [
        {description: 'First option description', label: 'Alpha', value: 'alpha'},
        {description: 'Second option description', label: 'Beta', value: 'beta'},
        {label: 'Gamma', value: 'gamma'},
    ],
    workflowId: 'workflow-1',
    workflowNodeName: 'test_1',
};

describe('PropertyComboBox', () => {
    it('should render the combobox with placeholder', () => {
        render(<PropertyComboBox {...defaultProps} />);

        expect(screen.getByRole('combobox')).toBeInTheDocument();
        expect(screen.getByText('Select...')).toBeInTheDocument();
    });

    it('should open the popover and display options when clicked', async () => {
        render(<PropertyComboBox {...defaultProps} />);

        await userEvent.click(screen.getByRole('combobox'));

        expect(screen.getByText('Alpha')).toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
        expect(screen.getByText('Gamma')).toBeInTheDocument();
    });

    it('should filter options by label keyword when typing in the search input', async () => {
        render(<PropertyComboBox {...defaultProps} />);

        await userEvent.click(screen.getByRole('combobox'));

        const searchInput = screen.getByPlaceholderText('Search...');

        await userEvent.type(searchInput, 'Alpha');

        expect(screen.getByText('Alpha')).toBeInTheDocument();
        expect(screen.queryByText('Beta')).not.toBeInTheDocument();
        expect(screen.queryByText('Gamma')).not.toBeInTheDocument();
    });

    it('should filter options by description keyword when typing in the search input', async () => {
        render(<PropertyComboBox {...defaultProps} />);

        await userEvent.click(screen.getByRole('combobox'));

        const searchInput = screen.getByPlaceholderText('Search...');

        await userEvent.type(searchInput, 'Second option');

        expect(screen.queryByText('Alpha')).not.toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
        expect(screen.queryByText('Gamma')).not.toBeInTheDocument();
    });

    it('should call onValueChange when an option is selected', async () => {
        render(<PropertyComboBox {...defaultProps} />);

        await userEvent.click(screen.getByRole('combobox'));
        await userEvent.click(screen.getByText('Beta'));

        expect(hoisted.mockOnValueChange).toHaveBeenCalledWith('beta');
    });

    it('should not duplicate the default option as a separate list item', async () => {
        render(<PropertyComboBox {...defaultProps} defaultValue="alpha" />);

        await userEvent.click(screen.getByRole('combobox'));

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual([
            'AlphaFirst option description',
            'BetaSecond option description',
            'Gamma',
        ]);
        expect(screen.queryByText('Default (Alpha)')).not.toBeInTheDocument();
    });

    it('should render a label when provided', () => {
        render(<PropertyComboBox {...defaultProps} label="Test Label" />);

        expect(screen.getByText('Test Label')).toBeInTheDocument();
    });

    it('should show the selected option label in the trigger', async () => {
        render(<PropertyComboBox {...defaultProps} value="alpha" />);

        expect(screen.getByText('Alpha')).toBeInTheDocument();
    });

    it('should show a stored value that is not one of the options as not available', () => {
        render(<PropertyComboBox {...defaultProps} defaultValue="alpha" value="trusted" />);

        expect(screen.getByText('trusted')).toBeInTheDocument();
        expect(screen.queryByText('Default (Alpha)')).not.toBeInTheDocument();
        expect(screen.getByRole('alert')).toHaveTextContent(
            "'trusted' is not available. Select one of the available options."
        );
    });

    it('should not show an expression value as not available', () => {
        render(<PropertyComboBox {...defaultProps} value="${trigger_1.mode}" />);

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('should not show a value as not available while the options come from a data source', () => {
        render(<PropertyComboBox {...defaultProps} optionsDataSource={{optionsLookupDependsOn: []}} value="trusted" />);

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it('should handle null initial value without crashing', () => {
        // This tests the fix for null.toString() crash - uses != null instead of !== undefined
        expect(() => {
            render(<PropertyComboBox {...defaultProps} value={null as unknown as string} />);
        }).not.toThrow();
    });

    describe('cluster element context query', () => {
        const clusterElementContext = {
            clusterElementName: 'mcpTool_1',
            componentName: 'mcpServer',
            componentVersion: 1,
            connectionId: 42,
            inputParameters: {serverId: 'srv-1', toolName: 'search'},
            mcpComponentId: '7',
        };

        const clusterElementOptions = [
            {description: 'Option from server', label: 'ServerOpt', value: 'serverOpt'},
            {label: 'ServerOpt2', value: 'serverOpt2'},
        ];

        const optionsDataSource = {
            optionsLookupDependsOn: ['serverId'],
        };

        beforeEach(() => {
            hoisted.mockNodeDetailsPanelStore.mockReturnValue({
                currentNode: undefined,
                operationChangeInProgress: false,
            });

            hoisted.mockClusterElementContext.mockReturnValue(clusterElementContext);
        });

        it('should render options from cluster element context query', async () => {
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: {clusterElementOptions: clusterElementOptions},
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} optionsDataSource={optionsDataSource} />);

            await userEvent.click(screen.getByRole('combobox'));

            expect(screen.getByText('ServerOpt')).toBeInTheDocument();
            expect(screen.getByText('ServerOpt2')).toBeInTheDocument();
        });

        it('should send the MCP component id of the cluster element context', () => {
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} optionsDataSource={optionsDataSource} />);

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryArgs = queryCall[0];

            expect(queryArgs.mcpComponentId).toBe('7');
        });

        it('should send the MCP server id of a new MCP component without an MCP component id', () => {
            hoisted.mockClusterElementContext.mockReturnValue({
                ...clusterElementContext,
                mcpComponentId: undefined,
                mcpServerId: '9',
            });
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} optionsDataSource={optionsDataSource} />);

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryArgs = queryCall[0];

            expect(queryArgs.mcpComponentId).toBeUndefined();
            expect(queryArgs.mcpServerId).toBe('9');
        });

        it('should filter expression values from inputParameters', () => {
            hoisted.mockClusterElementContext.mockReturnValue({
                ...clusterElementContext,
                inputParameters: {
                    expressionField: '=fromAi(name)',
                    interpolatedField: '${some_var}',
                    normalField: 'plainValue',
                },
            });

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} optionsDataSource={optionsDataSource} />);

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryArgs = queryCall[0];

            expect(queryArgs.inputParameters).toEqual({normalField: 'plainValue'});
        });

        it('should not enable query when currentNode is defined', () => {
            hoisted.mockNodeDetailsPanelStore.mockReturnValue({
                currentNode: {
                    connectionId: null,
                    connections: [],
                    workflowNodeName: 'test_1',
                },
                operationChangeInProgress: false,
            });

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} optionsDataSource={optionsDataSource} />);

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(false);
        });

        it('should not enable query when dependency values contain undefined', () => {
            hoisted.mockClusterElementContext.mockReturnValue({
                ...clusterElementContext,
                inputParameters: {},
            });

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    lookupDependsOnValues={[undefined]}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                />
            );

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(false);
        });

        it('should not enable query when the component requires a connection and none is bound', () => {
            hoisted.mockClusterElementContext.mockReturnValue({
                ...clusterElementContext,
                connectionId: undefined,
                connectionRequired: true,
            });

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    lookupDependsOnValues={['srv-1']}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                />
            );

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(false);
        });

        it('should still enable query when connectionId is missing but the component does not require a connection', () => {
            hoisted.mockClusterElementContext.mockReturnValue({
                ...clusterElementContext,
                connectionId: undefined,
                connectionRequired: false,
            });

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    lookupDependsOnValues={['srv-1']}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                />
            );

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(true);
        });

        it('should not enable query when no optionsDataSource is provided', () => {
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} options={[]} />);

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(false);
        });

        it('should enable query when all conditions are met', () => {
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    lookupDependsOnValues={['srv-1']}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                />
            );

            const queryCall = hoisted.mockClusterElementOptionsQuery.mock.calls[0];
            const queryOptions = queryCall[1];

            expect(queryOptions.enabled).toBe(true);
        });

        it('should re-key the options query when a dependency value is mutated in place', () => {
            const inputParameters: Record<string, unknown> = {serverId: 'srv-1'};

            hoisted.mockClusterElementContext.mockReturnValue({...clusterElementContext, inputParameters});

            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            const {rerender} = render(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                    propertyName="toolName"
                />
            );

            inputParameters.serverId = 'srv-2';

            rerender(
                <PropertyComboBox
                    {...defaultProps}
                    lookupDependsOnPaths={['serverId']}
                    options={[]}
                    optionsDataSource={optionsDataSource}
                    propertyName="toolName"
                />
            );

            const lastCall = hoisted.mockClusterElementOptionsQuery.mock.calls.at(-1);

            expect(lastCall?.[0].inputParameters).toEqual({serverId: 'srv-2'});
            expect(lastCall?.[1].queryKey[1].lookupDependsOnValues).toEqual(['srv-2']);
        });

        it('should fall back to initialOptions when no query data is available', async () => {
            hoisted.mockClusterElementOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
            });

            render(<PropertyComboBox {...defaultProps} optionsDataSource={optionsDataSource} />);

            await userEvent.click(screen.getByRole('combobox'));

            expect(screen.getByText('Alpha')).toBeInTheDocument();
            expect(screen.getByText('Beta')).toBeInTheDocument();
            expect(screen.getByText('Gamma')).toBeInTheDocument();
        });
    });

    describe('workflow node options refetch', () => {
        const lookupProps = {
            ...defaultProps,
            lookupDependsOnPaths: ['table'],
            lookupDependsOnValues: ['orders'],
            options: [],
            optionsDataSource: {},
            path: 'conditions[0][1].column',
        };

        it('keeps showing the placeholder while options it already loaded are refetched', () => {
            hoisted.mockWorkflowNodeOptionsQuery.mockReturnValue({
                data: [
                    {label: 'customer', value: 'customer'},
                    {label: 'qty', value: 'qty'},
                ],
                isLoading: false,
                isRefetching: true,
            });

            render(<PropertyComboBox {...lookupProps} />);

            expect(screen.queryByText('Refetching...')).not.toBeInTheDocument();
            expect(screen.getByText('Select...')).toBeInTheDocument();
            expect(screen.getByRole('combobox')).toBeEnabled();
        });

        it('shows refetching while no options have been loaded yet', () => {
            hoisted.mockWorkflowNodeOptionsQuery.mockReturnValue({
                data: undefined,
                isLoading: false,
                isRefetching: true,
            });

            render(<PropertyComboBox {...lookupProps} />);

            expect(screen.getByText('Refetching...')).toBeInTheDocument();
            expect(screen.queryByText('Select...')).not.toBeInTheDocument();
        });
    });

    it('reports the values of the options loaded from its data source', () => {
        const onLoadedOptionsChange = vi.fn();

        hoisted.mockClusterElementOptionsQuery.mockReturnValue({
            data: {
                clusterElementOptions: [
                    {label: 'Get', value: 'GET'},
                    {label: 'Post', value: 'POST'},
                ],
            },
            isLoading: false,
        });

        render(
            <PropertyComboBox {...defaultProps} onLoadedOptionsChange={onLoadedOptionsChange} optionsDataSource={{}} />
        );

        expect(onLoadedOptionsChange).toHaveBeenLastCalledWith(['GET', 'POST']);
    });

    it('reports no loaded options while its data source has returned none', () => {
        const onLoadedOptionsChange = vi.fn();

        render(
            <PropertyComboBox {...defaultProps} onLoadedOptionsChange={onLoadedOptionsChange} optionsDataSource={{}} />
        );

        expect(onLoadedOptionsChange).toHaveBeenLastCalledWith(undefined);
    });
});
