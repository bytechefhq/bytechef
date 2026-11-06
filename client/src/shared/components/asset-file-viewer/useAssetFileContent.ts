import {useEffect, useRef, useState} from 'react';

import {getAssetFileContentUrl} from './assetFileContentUrl';

interface FileContentResultI {
    content: string;
    error?: string;
    loading: boolean;
    mimeType: string;
}

export default function useFileContent(fileId: string, contentRevision?: string): FileContentResultI {
    const [state, setState] = useState<FileContentResultI>({content: '', loading: true, mimeType: ''});

    const loadedFileIdRef = useRef<string | null>(null);

    useEffect(() => {
        let cancelled = false;
        let observedMimeType = '';

        if (loadedFileIdRef.current !== fileId) {
            setState({content: '', loading: true, mimeType: ''});
        }

        fetch(getAssetFileContentUrl(fileId, {contentRevision}), {
            credentials: 'include',
        })
            .then(async (response) => {
                observedMimeType = response.headers.get('Content-Type') ?? 'application/octet-stream';

                if (!response.ok) {
                    throw new Error(`Failed to load file (${response.status})`);
                }

                if (!observedMimeType.startsWith('text/') && observedMimeType !== 'application/json') {
                    if (!cancelled) {
                        loadedFileIdRef.current = fileId;

                        setState({content: '', loading: false, mimeType: observedMimeType});
                    }

                    return;
                }

                const content = await response.text();

                if (!cancelled) {
                    loadedFileIdRef.current = fileId;

                    setState({content, loading: false, mimeType: observedMimeType});
                }
            })
            .catch((error) => {
                const isHttpStatusError = error instanceof Error && /^Failed to load file \(\d+\)$/.test(error.message);

                if (isHttpStatusError) {
                    console.warn('[useFileContent] Non-2xx response loading file', {error, fileId});
                } else {
                    console.error('[useFileContent] Failed to load file', {error, fileId});
                }

                if (!cancelled) {
                    const message = error instanceof Error ? error.message : String(error);

                    loadedFileIdRef.current = fileId;

                    setState({content: '', error: message, loading: false, mimeType: observedMimeType});
                }
            });

        return () => {
            cancelled = true;
        };
    }, [contentRevision, fileId]);

    return state;
}
