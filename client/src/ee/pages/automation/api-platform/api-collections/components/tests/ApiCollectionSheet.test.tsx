import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {ApiCollectionKeys} from '@/ee/shared/mutations/automation/apiCollections.queries';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApiCollectionSheet from '../ApiCollectionSheet';

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => (open ? <span>Copilot panel</span> : null),
}));

vi.mock('../ApiCollectionEndpointList', () => ({
    default: () => <div>Endpoint list</div>,
}));

const apiCollection = {id: 7, name: 'Orders API', projectId: 1} as ApiCollection;

const setCopilotEnabled = (enabled: boolean) =>
    applicationInfoStore.setState((state) => ({ai: {...state.ai, copilot: {...state.ai.copilot, enabled}}}));

const renderSheet = () => {
    const queryClient = new QueryClient();
    const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries').mockResolvedValue();

    render(
        <QueryClientProvider client={queryClient}>
            <TooltipProvider>
                <ApiCollectionSheet apiCollection={apiCollection} onOpenChange={vi.fn()} open />
            </TooltipProvider>
        </QueryClientProvider>
    );

    return {invalidateQueriesSpy};
};

beforeEach(() => {
    windowResizeObserver();
    setCopilotEnabled(true);
    useCopilotPostTurnRegistry.setState({callbacks: {}});
});

afterEach(() => {
    setCopilotEnabled(false);
    resetAll();
});

describe('ApiCollectionSheet', () => {
    it('opens the Copilot for the collection', async () => {
        renderSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByText('Copilot panel')).toBeInTheDocument();
        expect(useCopilotStore.getState().context).toMatchObject({
            parameters: {apiCollectionId: 7},
            source: Source.API_COLLECTION,
        });
    });

    it('disables the Copilot button while the panel is open', async () => {
        renderSheet();

        await userEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(screen.getByRole('button', {name: 'Open Copilot panel'})).toBeDisabled();
    });

    it('has no Copilot button when the Copilot is turned off', () => {
        setCopilotEnabled(false);

        renderSheet();

        expect(screen.getByText('Endpoint list')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('refreshes the collections after a Copilot turn', () => {
        const {invalidateQueriesSpy} = renderSheet();

        useCopilotPostTurnRegistry.getState().runFor(Source.API_COLLECTION);

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ApiCollectionKeys.apiCollections});
    });
});
