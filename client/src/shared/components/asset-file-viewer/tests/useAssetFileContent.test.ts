import {renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import useAssetFileContent from '../useAssetFileContent';

const createResponse = ({
    body = '',
    contentType,
    ok = true,
    status = 200,
}: {
    body?: string;
    contentType?: string | null;
    ok?: boolean;
    status?: number;
}) => ({
    headers: {get: () => contentType ?? null},
    ok,
    status,
    text: vi.fn().mockResolvedValue(body),
});

describe('useAssetFileContent', () => {
    const fetchMock = vi.fn();

    beforeEach(() => {
        vi.stubGlobal('fetch', fetchMock);
        vi.spyOn(console, 'error').mockImplementation(() => {});
        vi.spyOn(console, 'warn').mockImplementation(() => {});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        vi.restoreAllMocks();
        fetchMock.mockReset();
    });

    it('starts in the loading state', () => {
        fetchMock.mockReturnValue(new Promise(() => {}));

        const {result} = renderHook(() => useAssetFileContent('1'));

        expect(result.current).toEqual({content: '', loading: true, mimeType: ''});
        expect(fetchMock).toHaveBeenCalledWith('/api/automation/internal/asset-files/1/content', {
            credentials: 'include',
        });
    });

    it('reads the body of a text file', async () => {
        fetchMock.mockResolvedValue(createResponse({body: '# Hello', contentType: 'text/markdown'}));

        const {result} = renderHook(() => useAssetFileContent('1'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current).toEqual({content: '# Hello', loading: false, mimeType: 'text/markdown'});
    });

    it('reads the body of a JSON file', async () => {
        fetchMock.mockResolvedValue(createResponse({body: '{"a":1}', contentType: 'application/json'}));

        const {result} = renderHook(() => useAssetFileContent('2'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current.content).toBe('{"a":1}');
        expect(result.current.mimeType).toBe('application/json');
    });

    it('skips the body of a binary file', async () => {
        const response = createResponse({body: 'binary', contentType: 'image/png'});

        fetchMock.mockResolvedValue(response);

        const {result} = renderHook(() => useAssetFileContent('3'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current).toEqual({content: '', loading: false, mimeType: 'image/png'});
        expect(response.text).not.toHaveBeenCalled();
    });

    it('falls back to application/octet-stream without a Content-Type header', async () => {
        fetchMock.mockResolvedValue(createResponse({contentType: null}));

        const {result} = renderHook(() => useAssetFileContent('4'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current.mimeType).toBe('application/octet-stream');
    });

    it('reports a non-2xx response as an error', async () => {
        fetchMock.mockResolvedValue(createResponse({contentType: 'text/plain', ok: false, status: 404}));

        const {result} = renderHook(() => useAssetFileContent('5'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current).toEqual({
            content: '',
            error: 'Failed to load file (404)',
            loading: false,
            mimeType: 'text/plain',
        });
        expect(console.warn).toHaveBeenCalled();
        expect(console.error).not.toHaveBeenCalled();
    });

    it('reports a network failure as an error', async () => {
        fetchMock.mockRejectedValue(new Error('Network down'));

        const {result} = renderHook(() => useAssetFileContent('6'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current.error).toBe('Network down');
        expect(result.current.mimeType).toBe('');
        expect(console.error).toHaveBeenCalled();
    });

    it('stringifies a non-Error rejection', async () => {
        fetchMock.mockRejectedValue('boom');

        const {result} = renderHook(() => useAssetFileContent('7'));

        await waitFor(() => expect(result.current.loading).toBe(false));

        expect(result.current.error).toBe('boom');
    });

    it('refetches when the content revision changes without dropping back to the loading state', async () => {
        fetchMock.mockResolvedValueOnce(createResponse({body: 'old', contentType: 'text/plain'}));

        const {rerender, result} = renderHook(
            ({contentRevision}: {contentRevision: string}) => useAssetFileContent('9', contentRevision),
            {initialProps: {contentRevision: '1'}}
        );

        await waitFor(() => expect(result.current.content).toBe('old'));

        let resolveRefetch: (value: unknown) => void = () => {};

        fetchMock.mockReturnValueOnce(
            new Promise((resolve) => {
                resolveRefetch = resolve;
            })
        );

        rerender({contentRevision: '2'});

        expect(fetchMock).toHaveBeenLastCalledWith('/api/automation/internal/asset-files/9/content?revision=2', {
            credentials: 'include',
        });
        expect(result.current).toEqual({content: 'old', loading: false, mimeType: 'text/plain'});

        resolveRefetch(createResponse({body: 'restored', contentType: 'text/plain'}));

        await waitFor(() => expect(result.current.content).toBe('restored'));
    });

    it('shows the loading state again when the file changes', async () => {
        fetchMock.mockResolvedValueOnce(createResponse({body: 'first', contentType: 'text/plain'}));

        const {rerender, result} = renderHook(({fileId}: {fileId: string}) => useAssetFileContent(fileId), {
            initialProps: {fileId: '10'},
        });

        await waitFor(() => expect(result.current.content).toBe('first'));

        fetchMock.mockReturnValueOnce(new Promise(() => {}));

        rerender({fileId: '11'});

        expect(result.current).toEqual({content: '', loading: true, mimeType: ''});
    });

    it('ignores a response that arrives after unmount', async () => {
        let resolveFetch: (value: unknown) => void = () => {};

        fetchMock.mockReturnValue(
            new Promise((resolve) => {
                resolveFetch = resolve;
            })
        );

        const {result, unmount} = renderHook(() => useAssetFileContent('8'));

        unmount();

        resolveFetch(createResponse({body: 'late', contentType: 'text/plain'}));

        await Promise.resolve();

        expect(result.current.loading).toBe(true);
    });

    it('ignores a binary response and a failure that arrive after unmount', async () => {
        let resolveBinary: (value: unknown) => void = () => {};
        let rejectFailure: (reason: unknown) => void = () => {};

        fetchMock
            .mockReturnValueOnce(
                new Promise((resolve) => {
                    resolveBinary = resolve;
                })
            )
            .mockReturnValueOnce(
                new Promise((_resolve, reject) => {
                    rejectFailure = reject;
                })
            );

        const binaryHook = renderHook(() => useAssetFileContent('9'));
        const failureHook = renderHook(() => useAssetFileContent('10'));

        binaryHook.unmount();
        failureHook.unmount();

        resolveBinary(createResponse({contentType: 'image/png'}));
        rejectFailure(new Error('late failure'));

        await waitFor(() => expect(console.error).toHaveBeenCalled());

        expect(binaryHook.result.current.loading).toBe(true);
        expect(failureHook.result.current.loading).toBe(true);
    });
});
