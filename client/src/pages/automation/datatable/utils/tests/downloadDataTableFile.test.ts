import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import downloadDataTableFile from '../downloadDataTableFile';

const FILE_REQUEST = {
    columnName: 'photo',
    dataTableId: '7',
    environmentId: '2',
    fileName: 'Žaba.png',
    rowId: '12',
};

const fetchMock = vi.fn();

describe('downloadDataTableFile', () => {
    let clickedLinks: Array<{download: string; href: string}>;

    beforeEach(() => {
        clickedLinks = [];

        fetchMock.mockReset();

        vi.stubGlobal('fetch', fetchMock);

        URL.createObjectURL = vi.fn(() => 'blob:file');
        URL.revokeObjectURL = vi.fn();

        vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
            clickedLinks.push({download: this.download, href: this.href});
        });
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('saves the file of the cell under its own name', async () => {
        fetchMock.mockResolvedValue(new Response('content', {status: 200}));

        await downloadDataTableFile(FILE_REQUEST);

        expect(fetchMock).toHaveBeenCalledWith(
            '/api/automation/internal/data-tables/7/rows/12/files/photo/content?environmentId=2',
            {credentials: 'same-origin'}
        );
        expect(clickedLinks).toEqual([{download: 'Žaba.png', href: 'blob:file'}]);
        expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:file');
        expect(document.querySelector('a[download]')).toBeNull();
    });

    it('encodes the column name', async () => {
        fetchMock.mockResolvedValue(new Response('content', {status: 200}));

        await downloadDataTableFile({...FILE_REQUEST, columnName: 'my photo?/ž'});

        expect(fetchMock.mock.calls[0][0]).toBe(
            '/api/automation/internal/data-tables/7/rows/12/files/my%20photo%3F%2F%C5%BE/content?environmentId=2'
        );
    });

    it.each([
        [403, "You don't have access to this file."],
        [404, 'The file is no longer there.'],
        [429, 'Too many files are being opened. Try again in a moment.'],
        [500, 'The file could not be saved. Please try again.'],
    ])('fails with its own text on status %i', async (status, message) => {
        fetchMock.mockResolvedValue(new Response(null, {status}));

        await expect(downloadDataTableFile(FILE_REQUEST)).rejects.toThrow(message);

        expect(clickedLinks).toEqual([]);
    });

    it('fails with the general text when the server cannot be reached', async () => {
        fetchMock.mockRejectedValue(new TypeError('Failed to fetch'));

        await expect(downloadDataTableFile(FILE_REQUEST)).rejects.toThrow(
            'The file could not be saved. Please try again.'
        );
    });

    it('fails with the general text when the transfer is interrupted', async () => {
        fetchMock.mockResolvedValue({blob: () => Promise.reject(new TypeError('aborted')), ok: true, status: 200});

        await expect(downloadDataTableFile(FILE_REQUEST)).rejects.toThrow(
            'The file could not be saved. Please try again.'
        );
    });

    it('stays silent on 401, because the interceptor opens the login page', async () => {
        fetchMock.mockResolvedValue(new Response(null, {status: 401}));

        await expect(downloadDataTableFile(FILE_REQUEST)).resolves.toBeUndefined();

        expect(clickedLinks).toEqual([]);
    });
});
