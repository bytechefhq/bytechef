import {act, fireEvent, render, screen, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AssetFileUploadZone from '../AssetFileUploadZone';

const hoisted = vi.hoisted(() => ({
    toast: {error: vi.fn()},
    upload: vi.fn(),
}));

vi.mock('@/pages/automation/asset-files/hooks/useAssetFileUpload', () => ({
    useAssetFileUpload: () => ({progress: 0, upload: hoisted.upload}),
}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

const createFile = (name: string) => new File(['content'], name, {type: 'text/plain'});

const renderZone = (onUploaded?: () => void) =>
    render(
        <AssetFileUploadZone environment={2} onUploaded={onUploaded} workspaceId={7}>
            <span>child content</span>
        </AssetFileUploadZone>
    );

describe('AssetFileUploadZone', () => {
    beforeEach(() => {
        vi.spyOn(console, 'error').mockImplementation(() => {});
    });

    afterEach(() => {
        vi.restoreAllMocks();
        hoisted.upload.mockReset();
        hoisted.toast.error.mockReset();
    });

    it('renders its children', () => {
        renderZone();

        expect(screen.getByText('child content')).toBeInTheDocument();
    });

    it('highlights the zone while a file is dragged over it', () => {
        renderZone();

        const zone = screen.getByTestId('asset-file-upload-zone');

        fireEvent.dragOver(zone);

        expect(zone.className).toContain('outline-dashed');

        fireEvent.dragLeave(zone);

        expect(zone.className).not.toContain('outline-dashed');
    });

    it('ignores a drop without files', () => {
        const handleUploaded = vi.fn();

        renderZone(handleUploaded);

        const zone = screen.getByTestId('asset-file-upload-zone');

        fireEvent.dragOver(zone);
        fireEvent.drop(zone, {dataTransfer: {files: []}});

        expect(zone.className).not.toContain('outline-dashed');
        expect(hoisted.upload).not.toHaveBeenCalled();
        expect(handleUploaded).not.toHaveBeenCalled();
    });

    it('uploads every dropped file and shows progress until each finishes', async () => {
        const handleUploaded = vi.fn();
        const resolvers: Array<() => void> = [];

        hoisted.upload.mockImplementation(
            () =>
                new Promise<void>((resolve) => {
                    resolvers.push(resolve);
                })
        );

        renderZone(handleUploaded);

        const firstFile = createFile('first.txt');
        const secondFile = createFile('second.txt');

        fireEvent.drop(screen.getByTestId('asset-file-upload-zone'), {dataTransfer: {files: [firstFile, secondFile]}});

        expect(await screen.findByText('Uploading first.txt')).toBeInTheDocument();
        expect(hoisted.upload).toHaveBeenCalledWith(7, 2, firstFile);

        await act(async () => resolvers[0]());

        expect(await screen.findByText('Uploading second.txt')).toBeInTheDocument();
        expect(screen.queryByText('Uploading first.txt')).not.toBeInTheDocument();

        await act(async () => resolvers[1]());

        await waitFor(() => expect(handleUploaded).toHaveBeenCalledTimes(2));

        expect(hoisted.upload).toHaveBeenCalledWith(7, 2, secondFile);
        expect(screen.queryByText(/Uploading/)).not.toBeInTheDocument();
    });

    it('uploads without an onUploaded callback', async () => {
        hoisted.upload.mockResolvedValue(undefined);

        renderZone();

        fireEvent.drop(screen.getByTestId('asset-file-upload-zone'), {dataTransfer: {files: [createFile('a.txt')]}});

        await waitFor(() => expect(hoisted.upload).toHaveBeenCalledTimes(1));
        await waitFor(() => expect(screen.queryByText(/Uploading/)).not.toBeInTheDocument());
    });

    it('reports a failed upload and clears its progress entry', async () => {
        const handleUploaded = vi.fn();

        hoisted.upload.mockRejectedValue(new Error('Upload failed: 500'));

        renderZone(handleUploaded);

        fireEvent.drop(screen.getByTestId('asset-file-upload-zone'), {dataTransfer: {files: [createFile('bad.txt')]}});

        await waitFor(() => expect(hoisted.toast.error).toHaveBeenCalledWith('Upload failed: bad.txt'));

        expect(handleUploaded).not.toHaveBeenCalled();
        expect(screen.queryByText('Uploading bad.txt')).not.toBeInTheDocument();
    });
});
