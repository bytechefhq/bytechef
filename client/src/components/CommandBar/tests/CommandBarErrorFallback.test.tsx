import CommandBarErrorFallback from '@/components/CommandBar/CommandBarErrorFallback';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {render} from '@testing-library/react';
import {toast} from 'sonner';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('sonner', () => ({toast: {error: vi.fn()}}));

describe('CommandBarErrorFallback', () => {
    beforeEach(() => {
        vi.mocked(toast.error).mockReset();

        useCommandBarStore.getState().setOpen(true);
    });

    it('reports the failure and closes the palette so it can be opened again', () => {
        const {container} = render(<CommandBarErrorFallback />);

        expect(container).toBeEmptyDOMElement();
        expect(toast.error).toHaveBeenCalledWith('The command bar could not be opened.');
        expect(useCommandBarStore.getState().open).toBe(false);
    });
});
