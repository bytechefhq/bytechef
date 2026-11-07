import {act, renderHook, waitFor} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {usePushToTalk} from '../usePushToTalk';

class FakeMediaRecorder {
    static instances: FakeMediaRecorder[] = [];
    static isTypeSupported = vi.fn((mimeType: string) => mimeType.startsWith('audio/webm'));

    audio = 'audio';
    ondataavailable: ((event: {data: Blob}) => void) | null = null;
    onerror: (() => void) | null = null;
    onstop: (() => void) | null = null;
    state = 'inactive';

    constructor(
        public stream: unknown,
        public options: {mimeType: string}
    ) {
        FakeMediaRecorder.instances.push(this);
    }

    start(): void {
        this.state = 'recording';
    }

    stop(): void {
        this.state = 'inactive';
        this.ondataavailable?.({data: new Blob([this.audio], {type: this.options.mimeType})});
        this.onstop?.();
    }
}

const createStream = () => {
    const stopTrack = vi.fn();

    return {stopTrack, stream: {getTracks: () => [{stop: stopTrack}]}};
};

const stubMicrophone = (getUserMedia: unknown) =>
    Object.defineProperty(globalThis.navigator, 'mediaDevices', {
        configurable: true,
        value: getUserMedia ? {getUserMedia} : undefined,
    });

const stubFetch = (response: unknown) => {
    const fetchMock = vi.fn().mockResolvedValue(response);

    vi.stubGlobal('fetch', fetchMock);

    return fetchMock;
};

const renderPushToTalk = () => {
    const onError = vi.fn();
    const onTranscript = vi.fn();

    const hook = renderHook(
        ({chatId}: {chatId: string}) =>
            usePushToTalk({chatId, environmentId: 2, onError, onTranscript, workspaceId: 3}),
        {initialProps: {chatId: 'chat-a'}}
    );

    return {...hook, onError, onTranscript};
};

describe('usePushToTalk', () => {
    let microphone: ReturnType<typeof createStream>;

    beforeEach(() => {
        FakeMediaRecorder.instances = [];
        FakeMediaRecorder.isTypeSupported.mockImplementation((mimeType) => mimeType.startsWith('audio/webm'));

        microphone = createStream();

        vi.stubGlobal('MediaRecorder', FakeMediaRecorder);
        stubMicrophone(vi.fn().mockResolvedValue(microphone.stream));
        stubFetch({json: async () => ({text: 'hello world'}), ok: true});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
        stubMicrophone(undefined);
    });

    it('records, uploads the clip, and reports the transcript', async () => {
        let resolveFetch: (response: unknown) => void = () => undefined;

        const fetchMock = vi.fn(() => new Promise((resolve) => (resolveFetch = resolve)));

        vi.stubGlobal('fetch', fetchMock);

        const {onError, onTranscript, result} = renderPushToTalk();

        await act(() => result.current.start());

        expect(result.current.isRecording).toBe(true);

        act(() => result.current.stop());

        expect(result.current.isRecording).toBe(false);
        expect(result.current.isTranscribing).toBe(true);
        expect(microphone.stopTrack).toHaveBeenCalled();

        const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
        const formData = init.body as FormData;
        const file = formData.get('file') as File;

        expect(url).toBe('/api/platform/internal/ai/transcribe');
        expect(init.method).toBe('POST');
        expect(formData.get('environmentId')).toBe('2');
        expect(formData.get('workspaceId')).toBe('3');
        expect(file.size).toBeGreaterThan(0);
        expect(file.type).toBe('audio/webm;codecs=opus');

        await act(async () => resolveFetch({json: async () => ({text: 'hello world'}), ok: true}));

        await waitFor(() => expect(onTranscript).toHaveBeenCalledWith('hello world'));

        expect(result.current.isTranscribing).toBe(false);
        expect(onError).not.toHaveBeenCalled();
    });

    it('records mp4 where webm is not supported', async () => {
        FakeMediaRecorder.isTypeSupported.mockReturnValue(false);

        const fetchMock = stubFetch({json: async () => ({text: 'hello'}), ok: true});

        const {onTranscript, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => result.current.stop());

        await waitFor(() => expect(onTranscript).toHaveBeenCalledWith('hello'));

        const formData = fetchMock.mock.calls[0][1].body as FormData;

        expect((formData.get('file') as File).type).toBe('audio/mp4');
    });

    it('reports an error when the request fails', async () => {
        stubFetch({clone: () => ({json: async () => Promise.reject(new Error('no body'))}), ok: false, status: 500});

        const {onError, onTranscript, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => result.current.stop());

        await waitFor(() =>
            expect(onError).toHaveBeenCalledWith(
                expect.objectContaining({message: 'Transcription failed with status 500'})
            )
        );

        expect(onTranscript).not.toHaveBeenCalled();
        expect(result.current.isTranscribing).toBe(false);
    });

    it('reports the server problem detail when the speech-to-text key is missing', async () => {
        const detail = 'Speech-to-text is unavailable: the OpenAI API key is not configured.';

        stubFetch({clone: () => ({json: async () => ({detail, title: 'Error'})}), ok: false, status: 400});

        const {onError, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => result.current.stop());

        await waitFor(() => expect(onError).toHaveBeenCalledWith(expect.objectContaining({message: detail})));
    });

    it('reports that no speech was detected when the transcript is empty', async () => {
        stubFetch({json: async () => ({text: ' '}), ok: true});

        const {onError, onTranscript, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => result.current.stop());

        await waitFor(() =>
            expect(onError).toHaveBeenCalledWith(expect.objectContaining({message: 'No speech was detected.'}))
        );

        expect(onTranscript).not.toHaveBeenCalled();
    });

    it('does not upload an empty recording', async () => {
        const fetchMock = stubFetch({json: async () => ({text: 'hello'}), ok: true});

        const {onError, result} = renderPushToTalk();

        await act(() => result.current.start());

        FakeMediaRecorder.instances[0].audio = '';

        act(() => result.current.stop());

        await waitFor(() =>
            expect(onError).toHaveBeenCalledWith(expect.objectContaining({message: 'No speech was detected.'}))
        );

        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('reports a denied microphone without recording', async () => {
        const deniedError = new DOMException('Permission denied', 'NotAllowedError');

        stubMicrophone(vi.fn().mockRejectedValue(deniedError));

        const {onError, result} = renderPushToTalk();

        await act(() => result.current.start());

        expect(onError).toHaveBeenCalledWith(deniedError);
        expect(result.current.isRecording).toBe(false);
        expect(result.current.isStarting).toBe(false);
    });

    it('explains that voice input needs HTTPS when the browser offers no microphone access', async () => {
        stubMicrophone(undefined);

        const {onError, result} = renderPushToTalk();

        await act(() => result.current.start());

        expect(onError).toHaveBeenCalledWith(expect.objectContaining({message: expect.stringContaining('HTTPS')}));
        expect(result.current.isStarting).toBe(false);
    });

    it('ignores a second start while the browser asks for the microphone', async () => {
        let resolveStream: (stream: unknown) => void = () => undefined;

        const getUserMedia = vi.fn(() => new Promise((resolve) => (resolveStream = resolve)));

        stubMicrophone(getUserMedia);

        const {result} = renderPushToTalk();

        act(() => {
            void result.current.start();
            void result.current.start();
        });

        expect(result.current.isStarting).toBe(true);
        expect(getUserMedia).toHaveBeenCalledTimes(1);

        await act(async () => resolveStream(microphone.stream));

        expect(result.current.isRecording).toBe(true);
        expect(FakeMediaRecorder.instances).toHaveLength(1);
    });

    it('releases the microphone when it is granted after unmount', async () => {
        let resolveStream: (stream: unknown) => void = () => undefined;

        stubMicrophone(vi.fn(() => new Promise((resolve) => (resolveStream = resolve))));

        const {result, unmount} = renderPushToTalk();

        act(() => {
            void result.current.start();
        });

        unmount();

        await act(async () => resolveStream(microphone.stream));

        expect(microphone.stopTrack).toHaveBeenCalled();
        expect(FakeMediaRecorder.instances).toHaveLength(0);
    });

    it('stops the recorder and the microphone tracks on unmount without uploading', async () => {
        const fetchMock = stubFetch({json: async () => ({text: 'hello'}), ok: true});

        const {onTranscript, result, unmount} = renderPushToTalk();

        await act(() => result.current.start());

        expect(FakeMediaRecorder.instances[0].state).toBe('recording');

        unmount();

        expect(FakeMediaRecorder.instances[0].state).toBe('inactive');
        expect(microphone.stopTrack).toHaveBeenCalled();
        expect(fetchMock).not.toHaveBeenCalled();
        expect(onTranscript).not.toHaveBeenCalled();
    });

    it('discards the recording when the chat changes', async () => {
        const fetchMock = stubFetch({json: async () => ({text: 'hello'}), ok: true});

        const {rerender, result} = renderPushToTalk();

        await act(() => result.current.start());

        rerender({chatId: 'chat-b'});

        expect(result.current.isRecording).toBe(false);
        expect(microphone.stopTrack).toHaveBeenCalled();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('drops a transcript that arrives after the chat changed', async () => {
        let resolveFetch: (response: unknown) => void = () => undefined;

        const fetchMock = vi.fn(() => new Promise((resolve) => (resolveFetch = resolve)));

        vi.stubGlobal('fetch', fetchMock);

        const {onError, onTranscript, rerender, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => result.current.stop());

        rerender({chatId: 'chat-b'});

        const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];

        expect(init.signal?.aborted).toBe(true);
        expect(result.current.isTranscribing).toBe(false);

        await act(async () => resolveFetch({json: async () => ({text: 'hello'}), ok: true}));

        expect(onTranscript).not.toHaveBeenCalled();
        expect(onError).not.toHaveBeenCalled();
    });

    it('leaves the recording state when the recorder stops by itself', async () => {
        const {onTranscript, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => FakeMediaRecorder.instances[0].stop());

        expect(result.current.isRecording).toBe(false);

        await waitFor(() => expect(onTranscript).toHaveBeenCalledWith('hello world'));
    });

    it('releases the microphone and reports a recorder error', async () => {
        const {onError, result} = renderPushToTalk();

        await act(() => result.current.start());

        act(() => FakeMediaRecorder.instances[0].onerror?.());

        expect(result.current.isRecording).toBe(false);
        expect(microphone.stopTrack).toHaveBeenCalled();
        expect(onError).toHaveBeenCalledWith(expect.objectContaining({message: 'The recording stopped unexpectedly.'}));
    });
});
