import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {ApiConnector, ApiConnectorEndpoint} from '@/shared/middleware/graphql';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {act, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useEndpointDetailPanelStore} from '../../stores/useEndpointDetailPanelStore';
import ApiConnectorEndpointDetailPanel from '../ApiConnectorEndpointDetailPanel';

const hoisted = vi.hoisted(() => ({
    apiConnectors: [] as unknown[] | undefined,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useApiConnectorsQuery: () => ({
        data: hoisted.apiConnectors ? {apiConnectors: hoisted.apiConnectors} : undefined,
    }),
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <span>Copilot panel</span> : null),
}));

vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({value}: {value: string}) => <pre>{value}</pre>,
}));

const endpoint = {
    description: 'Lists the pets',
    httpMethod: 'GET',
    id: '70',
    name: 'listPets',
    path: '/pets',
} as ApiConnectorEndpoint;

const apiConnector = {endpoints: [endpoint], id: '7', name: 'pet.store'} as ApiConnector;

const setCopilotEnabled = (enabled: boolean) =>
    applicationInfoStore.setState((state) => ({ai: {...state.ai, copilot: {...state.ai.copilot, enabled}}}));

const renderPanel = () => {
    const queryClient = new QueryClient();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue();

    render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <ApiConnectorEndpointDetailPanel />
            </TooltipProvider>
        </QueryClientProvider>
    );

    act(() => useEndpointDetailPanelStore.getState().openPanel(endpoint, '7', 'pet.store'));

    return {invalidateQueriesSpy};
};

beforeEach(() => {
    windowResizeObserver();
    setCopilotEnabled(true);
    hoisted.apiConnectors = [apiConnector];
    useCopilotPostTurnRegistry.setState({callbacks: {}});
});

afterEach(() => {
    setCopilotEnabled(false);
    useEndpointDetailPanelStore.setState({isOpen: false, selectedEndpoint: undefined});
    resetAll();
});

describe('ApiConnectorEndpointDetailPanel', () => {
    it('opens the Copilot for the connector and the endpoint', async () => {
        renderPanel();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toMatchObject({
            parameters: {apiConnectorId: '7', httpMethod: 'GET', path: '/pets'},
            source: Source.API_CONNECTOR,
        });
    });

    it('has no Copilot button when the Copilot is turned off', () => {
        setCopilotEnabled(false);

        renderPanel();

        expect(screen.getByText('Lists the pets')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('refreshes the connectors after a Copilot turn', () => {
        const {invalidateQueriesSpy} = renderPanel();

        useCopilotPostTurnRegistry.getState().runFor(Source.API_CONNECTOR);

        expect(invalidateQueriesSpy).toHaveBeenCalledTimes(1);
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['apiConnectors']});
    });

    it('shows the endpoint as the refreshed connector has it', () => {
        hoisted.apiConnectors = [
            {...apiConnector, endpoints: [{...endpoint, description: 'Lists the available pets', id: '71'}]},
        ];

        renderPanel();

        expect(screen.getByText('Lists the available pets')).toBeInTheDocument();
        expect(screen.queryByText('Lists the pets')).not.toBeInTheDocument();
    });

    it('says that the endpoint was removed when the refreshed connector no longer has it', async () => {
        hoisted.apiConnectors = [{...apiConnector, endpoints: [], specification: 'openapi: 3.0.0'}];

        renderPanel();

        expect(screen.getByText('This endpoint was removed from the API connector.')).toBeInTheDocument();
        expect(screen.queryByText('Lists the pets')).not.toBeInTheDocument();
        expect(screen.queryByText('Full Specification')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
    });

    it('shows the opened endpoint while the connectors are loading', () => {
        hoisted.apiConnectors = undefined;

        renderPanel();

        expect(screen.getByText('Lists the pets')).toBeInTheDocument();
        expect(screen.queryByText('This endpoint was removed from the API connector.')).not.toBeInTheDocument();
    });
});
