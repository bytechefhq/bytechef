import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import DeactivateUserAlertDialog from '../DeactivateUserAlertDialog';

const hoisted = vi.hoisted(() => ({
    handleClose: vi.fn(),
    handleDeactivate: vi.fn(),
    open: true,
}));

vi.mock('../hooks/useDeactivateUserAlertDialog', () => ({
    default: () => ({
        handleClose: hoisted.handleClose,
        handleDeactivate: hoisted.handleDeactivate,
        isPending: false,
        open: hoisted.open,
    }),
}));

beforeEach(() => {
    windowResizeObserver();

    hoisted.open = true;
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('DeactivateUserAlertDialog', () => {
    it('should call handleDeactivate when clicking Deactivate button', async () => {
        render(<DeactivateUserAlertDialog />);

        expect(screen.getByText('Deactivate user?')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Deactivate'}));

        expect(hoisted.handleDeactivate).toHaveBeenCalledTimes(1);
    });

    it('should call handleClose when clicking Cancel button', async () => {
        render(<DeactivateUserAlertDialog />);

        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(hoisted.handleClose).toHaveBeenCalledTimes(1);
        expect(hoisted.handleDeactivate).not.toHaveBeenCalled();
    });

    it('should not render the dialog content when open is false', () => {
        hoisted.open = false;

        render(<DeactivateUserAlertDialog />);

        expect(screen.queryByText('Deactivate user?')).not.toBeInTheDocument();
    });
});
