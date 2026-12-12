import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiConnectors from '../ApiConnectors';

const hoisted = vi.hoisted(() => ({
    apiConnectorsQuery: {} as Record<string, unknown>,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useApiConnectorsQuery: () => hoisted.apiConnectorsQuery,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children, header}: {children: ReactNode; header: ReactNode}) => (
        <div>
            {header}

            {children}
        </div>
    ),
}));

vi.mock('@/shared/layout/Header', () => ({
    default: ({right}: {right?: ReactNode}) => <header>{right}</header>,
}));

vi.mock('@/shared/components/copilot/CopilotButton', () => ({
    default: ({source}: {source: Source}) => <button>{`Copilot ${source}`}</button>,
}));

vi.mock('../components/ApiConnectorCreateMenu', () => ({
    default: () => <button>New API Connector</button>,
}));

vi.mock('../components/ApiConnectorEndpointDetailPanel', () => ({
    default: () => null,
}));

vi.mock('../components/ApiConnectorList', () => ({
    default: () => <div>API connector list</div>,
}));

const renderApiConnectors = () => {
    const queryClient = new QueryClient();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue();

    render(
        <QueryClientProvider client={queryClient}>
            <ApiConnectors />
        </QueryClientProvider>
    );

    return {invalidateQueriesSpy};
};

describe('ApiConnectors', () => {
    beforeEach(() => {
        useCopilotPostTurnRegistry.setState({callbacks: {}});
        hoisted.apiConnectorsQuery = {data: {apiConnectors: [{id: '1'}]}, error: null, isLoading: false};
    });

    it('offers the API connector copilot next to the create menu', () => {
        renderApiConnectors();

        expect(screen.getByRole('button', {name: 'Copilot API_CONNECTOR'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New API Connector'})).toBeInTheDocument();
    });

    it('offers the API connector copilot when there are no connectors yet', () => {
        hoisted.apiConnectorsQuery = {data: {apiConnectors: []}, error: null, isLoading: false};

        renderApiConnectors();

        expect(screen.getByRole('button', {name: 'Copilot API_CONNECTOR'})).toBeInTheDocument();
        expect(screen.getByText('No API Connectors')).toBeInTheDocument();
    });

    it('refreshes the connector list after a copilot turn', () => {
        const {invalidateQueriesSpy} = renderApiConnectors();

        useCopilotPostTurnRegistry.getState().runFor(Source.API_CONNECTOR);

        expect(invalidateQueriesSpy).toHaveBeenCalledTimes(1);
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['apiConnectors']});
    });
});
