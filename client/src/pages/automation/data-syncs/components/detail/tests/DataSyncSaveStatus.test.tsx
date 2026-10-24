import DataSyncSaveStatus from '@/pages/automation/data-syncs/components/detail/DataSyncSaveStatus';
import {useDataSyncSaveStateStore} from '@/pages/automation/data-syncs/stores/useDataSyncSaveStateStore';
import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

describe('DataSyncSaveStatus', () => {
    beforeEach(() => {
        useDataSyncSaveStateStore.getState().clearDataSyncSaveTargets();
    });

    it('shows nothing while every change is saved or saving', () => {
        useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', () => new Promise(() => undefined));

        render(<DataSyncSaveStatus dataSyncId="10" />);

        expect(screen.queryByRole('status')).not.toBeInTheDocument();
    });

    it('asks to fix an invalid form of this sync only', () => {
        useDataSyncSaveStateStore.getState().setDataSyncSaveTargetInvalid('11', 'trigger', true);

        const {rerender} = render(<DataSyncSaveStatus dataSyncId="10" />);

        expect(screen.queryByRole('status')).not.toBeInTheDocument();

        rerender(<DataSyncSaveStatus dataSyncId="11" />);

        expect(screen.getByRole('status')).toHaveTextContent('Not saved: fix the highlighted fields');
    });

    it('retries a refused save', async () => {
        const send = vi.fn().mockRejectedValueOnce(new Error('refused')).mockResolvedValue(undefined);

        render(<DataSyncSaveStatus dataSyncId="10" />);

        act(() => useDataSyncSaveStateStore.getState().trackDataSyncSave('10', 'source', send));

        fireEvent.click(await screen.findByRole('button', {name: 'Retry'}));

        await waitFor(() => expect(screen.queryByRole('status')).not.toBeInTheDocument());

        expect(send).toHaveBeenCalledTimes(2);
    });
});
