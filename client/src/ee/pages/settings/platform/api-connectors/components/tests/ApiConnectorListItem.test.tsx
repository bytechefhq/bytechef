import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {ApiConnector} from '@/shared/middleware/graphql';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ApiConnectorListItem from '../ApiConnectorListItem';

const hoisted = vi.hoisted(() => ({
    openCopilot: vi.fn(),
}));

vi.mock('@/shared/components/copilot/hooks/useOpenCopilot', () => ({
    default: () => hoisted.openCopilot,
}));

vi.mock('../hooks/useApiConnectorListItem', () => ({
    default: () => ({
        handleAlertDeleteDialogClick: vi.fn(),
        handleOnCheckedChange: vi.fn(),
        lastModifiedDate: null,
        setShowDeleteDialog: vi.fn(),
        setShowEditDialog: vi.fn(),
        showDeleteDialog: false,
        showEditDialog: false,
    }),
}));

const apiConnector = {
    enabled: false,
    endpoints: [],
    id: '7',
    name: 'pet.store',
    title: 'Pet Store',
} as unknown as ApiConnector;

const setCopilotEnabled = (enabled: boolean) => {
    const {ai} = applicationInfoStore.getState();

    applicationInfoStore.setState({ai: {...ai, copilot: {...ai.copilot, enabled}}});
};

const renderApiConnectorListItem = () =>
    render(
        <TooltipProvider>
            <ApiConnectorListItem apiConnector={apiConnector} />
        </TooltipProvider>
    );

const openMenu = async () => {
    const menuButton = screen
        .getAllByRole('button')
        .find((button) => button.getAttribute('aria-haspopup') === 'menu') as HTMLElement;

    await userEvent.click(menuButton);
};

describe('ApiConnectorListItem', () => {
    beforeEach(() => {
        hoisted.openCopilot.mockReset();
    });

    it('opens the copilot for the connector of the row', async () => {
        setCopilotEnabled(true);

        renderApiConnectorListItem();

        await openMenu();
        await userEvent.click(screen.getByRole('menuitem', {name: 'Ask Copilot'}));

        expect(hoisted.openCopilot).toHaveBeenCalledWith({
            parameters: {apiConnectorId: '7'},
            source: Source.API_CONNECTOR,
        });
    });

    it('hides the copilot entry when the copilot is disabled', async () => {
        setCopilotEnabled(false);

        renderApiConnectorListItem();

        await openMenu();

        expect(screen.getByRole('menuitem', {name: 'Edit'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Ask Copilot'})).not.toBeInTheDocument();
    });
});
