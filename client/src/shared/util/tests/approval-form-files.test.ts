import {describe, expect, it} from 'vitest';

import {MAX_APPROVAL_FILE_SIZE, encodeApprovalFiles, omitApprovalFiles} from '../approval-form-files';

describe('encodeApprovalFiles', () => {
    it('sends a file as its name and base64 content and keeps the other values', async () => {
        const values = {approved: true, count: 3, invoice: new File(['hello'], 'invoice.txt', {type: 'text/plain'})};

        await expect(encodeApprovalFiles(values)).resolves.toEqual({
            approved: true,
            count: 3,
            invoice: {content: 'aGVsbG8=', name: 'invoice.txt'},
        });
    });

    it('sends an empty file', async () => {
        await expect(encodeApprovalFiles({invoice: new File([], 'empty.txt')})).resolves.toEqual({
            invoice: {content: '', name: 'empty.txt'},
        });
    });

    it('refuses a file over the size limit', async () => {
        const file = new File(['hello'], 'video.mp4');

        Object.defineProperty(file, 'size', {value: MAX_APPROVAL_FILE_SIZE + 1});

        await expect(encodeApprovalFiles({video: file})).rejects.toThrow('video.mp4 is too large. The limit is 10 MB.');
    });
});

describe('omitApprovalFiles', () => {
    it('leaves out only the files', () => {
        expect(omitApprovalFiles({comment: 'no', invoice: new File(['hello'], 'invoice.txt')})).toEqual({
            comment: 'no',
        });
    });
});
