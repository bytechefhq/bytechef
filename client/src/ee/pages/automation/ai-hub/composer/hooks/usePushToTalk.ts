import {getCookie} from '@/shared/util/cookie-utils';
import {readProblemDetail} from '@/shared/util/problem-detail-utils';
import {useCallback, useEffect, useRef, useState} from 'react';

type PushToTalkStatusType = 'idle' | 'recording' | 'starting' | 'transcribing';

interface UsePushToTalkPropsI {
    chatId: string | undefined;
    environmentId: number;
    locale?: string;
    onError?: (error: Error) => void;
    onTranscript: (text: string) => void;
    workspaceId: number | undefined;
}

const NO_SPEECH_MESSAGE = 'No speech was detected.';
const UNSUPPORTED_MESSAGE = 'It needs a secure (HTTPS) connection and a browser that can record audio.';

const isVoiceInputSupported = () => !!navigator.mediaDevices?.getUserMedia && typeof MediaRecorder !== 'undefined';

const stopTracks = (stream: MediaStream) => stream.getTracks().forEach((track) => track.stop());

export const usePushToTalk = ({
    chatId,
    environmentId,
    locale,
    onError,
    onTranscript,
    workspaceId,
}: UsePushToTalkPropsI) => {
    const [status, setStatus] = useState<PushToTalkStatusType>('idle');

    const abortControllerRef = useRef<AbortController | null>(null);
    const mediaRecorderRef = useRef<MediaRecorder | null>(null);
    const statusRef = useRef<PushToTalkStatusType>('idle');

    const updateStatus = useCallback((newStatus: PushToTalkStatusType) => {
        statusRef.current = newStatus;

        setStatus(newStatus);
    }, []);

    const cancel = useCallback(() => {
        abortControllerRef.current?.abort();

        abortControllerRef.current = null;

        const mediaRecorder = mediaRecorderRef.current;

        if (mediaRecorder) {
            mediaRecorder.ondataavailable = null;
            mediaRecorder.onerror = null;
            mediaRecorder.onstop = null;

            if (mediaRecorder.state !== 'inactive') {
                mediaRecorder.stop();
            }

            stopTracks(mediaRecorder.stream);

            mediaRecorderRef.current = null;
        }

        updateStatus('idle');
    }, [updateStatus]);

    const transcribe = useCallback(
        async (blob: Blob, signal: AbortSignal) => {
            updateStatus('transcribing');

            try {
                if (blob.size === 0) {
                    throw new Error(NO_SPEECH_MESSAGE);
                }

                const formData = new FormData();

                formData.append('file', blob, 'audio.webm');
                formData.append('environmentId', String(environmentId));

                if (locale) {
                    formData.append('locale', locale);
                }

                if (workspaceId !== undefined) {
                    formData.append('workspaceId', String(workspaceId));
                }

                const response = await fetch('/api/platform/internal/ai/transcribe', {
                    body: formData,
                    headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                    method: 'POST',
                    signal,
                });

                if (!response.ok) {
                    const problemDetail = await readProblemDetail(response);

                    throw new Error(problemDetail?.detail || `Transcription failed with status ${response.status}`);
                }

                const result = (await response.json()) as {text?: string};

                if (signal.aborted) {
                    return;
                }

                const text = result.text?.trim();

                if (!text) {
                    throw new Error(NO_SPEECH_MESSAGE);
                }

                onTranscript(text);
            } catch (error) {
                if (!signal.aborted) {
                    onError?.(error as Error);
                }
            } finally {
                if (!signal.aborted) {
                    updateStatus('idle');
                }
            }
        },
        [environmentId, locale, onError, onTranscript, updateStatus, workspaceId]
    );

    const start = useCallback(async () => {
        if (statusRef.current !== 'idle') {
            return;
        }

        if (!isVoiceInputSupported()) {
            onError?.(new Error(UNSUPPORTED_MESSAGE));

            return;
        }

        const abortController = new AbortController();
        const {signal} = abortController;

        abortControllerRef.current = abortController;

        updateStatus('starting');

        let stream: MediaStream | undefined;

        try {
            const microphoneStream = await navigator.mediaDevices.getUserMedia({audio: true});

            stream = microphoneStream;

            if (signal.aborted) {
                stopTracks(microphoneStream);

                return;
            }

            const mimeType = MediaRecorder.isTypeSupported('audio/webm;codecs=opus')
                ? 'audio/webm;codecs=opus'
                : MediaRecorder.isTypeSupported('audio/webm')
                  ? 'audio/webm'
                  : 'audio/mp4';

            const chunks: Blob[] = [];
            const mediaRecorder = new MediaRecorder(microphoneStream, {mimeType});

            mediaRecorder.ondataavailable = (event) => {
                if (event.data.size > 0) {
                    chunks.push(event.data);
                }
            };

            mediaRecorder.onerror = () => {
                cancel();

                onError?.(new Error('The recording stopped unexpectedly.'));
            };

            mediaRecorder.onstop = () => {
                stopTracks(microphoneStream);

                mediaRecorderRef.current = null;

                void transcribe(new Blob(chunks, {type: mimeType}), signal);
            };

            mediaRecorder.start();

            mediaRecorderRef.current = mediaRecorder;

            updateStatus('recording');
        } catch (error) {
            if (stream) {
                stopTracks(stream);
            }

            if (!signal.aborted) {
                updateStatus('idle');

                onError?.(error as Error);
            }
        }
    }, [cancel, onError, transcribe, updateStatus]);

    const stop = useCallback(() => {
        const mediaRecorder = mediaRecorderRef.current;

        if (mediaRecorder && mediaRecorder.state !== 'inactive') {
            mediaRecorder.stop();
        }
    }, []);

    useEffect(() => cancel, [cancel, chatId]);

    return {
        isRecording: status === 'recording',
        isStarting: status === 'starting',
        isTranscribing: status === 'transcribing',
        start,
        stop,
    };
};
