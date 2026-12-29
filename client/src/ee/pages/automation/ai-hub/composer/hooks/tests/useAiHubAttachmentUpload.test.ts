import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useAiHubAttachmentUpload} from '../useAiHubAttachmentUpload';

const {toastErrorMock} = vi.hoisted(() => ({toastErrorMock: vi.fn()}));

vi.mock('sonner', () => ({toast: {error: toastErrorMock}}));

const WORKSPACE_ID = 42;
const ENVIRONMENT_ID = 2;

const PNG_FILE = new File(['data'], 'diagram.png', {type: 'image/png'});

const fetchMock = vi.fn();

const okResponse = (id: number, name: string) => ({json: async () => ({id, name}), ok: true, status: 201}) as Response;

const errorResponse = (body: () => Promise<unknown>) =>
    ({json: body, ok: false, status: 413, statusText: 'Content Too Large'}) as Response;

const getSentFormData = () => fetchMock.mock.calls[0][1].body as FormData;

const renderUploadHook = () =>
    renderHook(({environmentId, workspaceId}) => useAiHubAttachmentUpload(workspaceId, environmentId), {
        initialProps: {environmentId: ENVIRONMENT_ID, workspaceId: WORKSPACE_ID},
    });

describe('useAiHubAttachmentUpload', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        aiHubTabsStore.getState().reset();

        fetchMock.mockReset();

        vi.stubGlobal('fetch', fetchMock);
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('uploads a file and opens it as a file tab in the chat context', async () => {
        fetchMock.mockResolvedValue(okResponse(7, 'diagram (1).png'));

        const {result} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        expect(result.current.isUploading).toBe(true);

        await waitFor(() => expect(result.current.uploads).toHaveLength(0));

        const {openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs[0]).toMatchObject({kind: 'file', name: 'diagram (1).png', resourceId: '7'});
        expect(openTabs[0].excludedFromContext).toBeUndefined();
        expect(result.current.isUploading).toBe(false);

        const formData = getSentFormData();

        expect(fetchMock.mock.calls[0][0]).toBe('/api/automation/internal/asset-files/upload');
        expect(formData.get('workspaceId')).toBe('42');
        expect(formData.get('environment')).toBe('2');
        expect((formData.get('file') as File).name).toBe('diagram.png');
    });

    it.each([
        ['orders.csv', 'application/vnd.ms-excel'],
        ['notes.md', ''],
        ['config.yaml', 'application/x-yaml'],
    ])('accepts %s whatever type the browser reports', async (name, browserType) => {
        fetchMock.mockResolvedValue(okResponse(8, name));

        const {result} = renderUploadHook();

        act(() => result.current.upload([new File(['data'], name, {type: browserType})]));

        await waitFor(() => expect(result.current.uploads).toHaveLength(0));

        expect((getSentFormData().get('file') as File).name).toBe(name);
        expect(toastErrorMock).not.toHaveBeenCalled();
    });

    it('uploads the supported files and names the unsupported ones once', async () => {
        fetchMock.mockResolvedValue(okResponse(7, 'diagram.png'));

        const {result} = renderUploadHook();

        act(() =>
            result.current.upload([
                new File(['data'], 'archive.zip', {type: 'application/zip'}),
                PNG_FILE,
                new File(['data'], 'song.mp3', {type: 'audio/mpeg'}),
            ])
        );

        await waitFor(() => expect(result.current.uploads).toHaveLength(0));

        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(toastErrorMock).toHaveBeenCalledTimes(1);
        expect(toastErrorMock).toHaveBeenCalledWith('This file type cannot be attached: archive.zip, song.mp3');
    });

    it('keeps a failed upload with the server message and uploads it again on retry', async () => {
        fetchMock.mockResolvedValueOnce(errorResponse(async () => ({message: 'The workspace storage is full'})));
        fetchMock.mockResolvedValueOnce(okResponse(7, 'diagram.png'));

        const {result} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        await waitFor(() => expect(result.current.uploads[0].status).toBe('error'));

        expect(result.current.uploads[0].error).toBe('The workspace storage is full');
        expect(result.current.isUploading).toBe(false);
        expect(toastErrorMock).toHaveBeenCalledWith('diagram.png: The workspace storage is full');
        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);

        act(() => void result.current.retry(result.current.uploads[0].file));

        await waitFor(() => expect(result.current.uploads).toHaveLength(0));

        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({resourceId: '7'});
    });

    it.each([
        ['detail', 'You do not have access'],
        ['error', 'Asset file not found'],
    ])('shows the reason from the %s field of the error response', async (field, reason) => {
        fetchMock.mockResolvedValue(errorResponse(async () => ({[field]: reason})));

        const {result} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        await waitFor(() => expect(result.current.uploads[0].error).toBe(reason));
    });

    it('aborts a running upload when the composer goes away', () => {
        fetchMock.mockReturnValue(new Promise<Response>(() => undefined));

        const {result, unmount} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        unmount();

        expect(fetchMock.mock.calls[0][1].signal.aborted).toBe(true);
    });

    it('shows the status when the error response is not JSON', async () => {
        vi.spyOn(console, 'warn').mockImplementation(() => undefined);

        fetchMock.mockResolvedValue(errorResponse(async () => Promise.reject(new SyntaxError('Unexpected token'))));

        const {result} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        await waitFor(() => expect(result.current.uploads[0].error).toBe('Upload failed: 413 Content Too Large'));
    });

    it.each([
        ['dismissed', 'dismiss'],
        ['dropped with the chat', 'dismissAll'],
        ['left behind in another workspace', 'workspace'],
        ['left behind in another environment', 'environment'],
    ])('opens no tab for an upload that was %s before it finished', async (_description, action) => {
        let resolveUpload: (response: Response) => void = () => undefined;

        fetchMock.mockReturnValue(
            new Promise<Response>((resolve) => {
                resolveUpload = resolve;
            })
        );

        const {rerender, result} = renderUploadHook();

        act(() => result.current.upload([PNG_FILE]));

        const {key} = result.current.uploads[0];

        act(() => {
            if (action === 'dismiss') {
                result.current.dismiss(key);
            } else if (action === 'dismissAll') {
                result.current.dismissAll();
            } else {
                rerender({
                    environmentId: action === 'environment' ? 0 : ENVIRONMENT_ID,
                    workspaceId: action === 'workspace' ? 43 : WORKSPACE_ID,
                });
            }
        });

        expect(result.current.uploads).toHaveLength(0);
        expect(fetchMock.mock.calls[0][1].signal.aborted).toBe(true);

        await act(async () => resolveUpload(okResponse(7, 'diagram.png')));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        expect(toastErrorMock).not.toHaveBeenCalled();
    });
});
