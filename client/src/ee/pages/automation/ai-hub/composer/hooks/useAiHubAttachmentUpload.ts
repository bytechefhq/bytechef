import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useCallback, useEffect, useRef, useState} from 'react';
import {toast} from 'sonner';

const TEXT_MIME_TYPES_BY_EXTENSION: Record<string, string> = {
    css: 'text/css',
    csv: 'text/csv',
    htm: 'text/html',
    html: 'text/html',
    java: 'text/x-java',
    js: 'text/javascript',
    json: 'application/json',
    markdown: 'text/markdown',
    md: 'text/markdown',
    py: 'text/x-python',
    txt: 'text/plain',
    yaml: 'text/yaml',
    yml: 'text/yaml',
};

const ALLOWED_MIME_TYPES = [
    ...new Set(Object.values(TEXT_MIME_TYPES_BY_EXTENSION)),
    'application/pdf',
    'application/vnd.openxmlformats-officedocument.presentationml.presentation',
    'image/gif',
    'image/jpeg',
    'image/png',
    'image/webp',
];

export const ATTACHMENT_ACCEPT = [
    ...ALLOWED_MIME_TYPES,
    ...Object.keys(TEXT_MIME_TYPES_BY_EXTENSION).map((extension) => `.${extension}`),
].join(',');

export interface AttachmentUploadI {
    error?: string;
    file: File;
    key: string;
    status: 'error' | 'uploading';
}

interface UploadResponseI {
    id: number;
    name: string;
}

const getAttachmentKey = (file: File) => `${file.name}-${file.size}-${file.lastModified}`;

const toAttachmentFile = (file: File): File | undefined => {
    const extension = file.name.split('.').pop()?.toLowerCase() ?? '';
    const mimeType = TEXT_MIME_TYPES_BY_EXTENSION[extension] ?? file.type;

    if (!ALLOWED_MIME_TYPES.includes(mimeType)) {
        return undefined;
    }

    return mimeType === file.type
        ? file
        : new File([file], file.name, {lastModified: file.lastModified, type: mimeType});
};

const getErrorMessage = async (response: Response): Promise<string> => {
    try {
        const body = await response.json();

        if (typeof body?.message === 'string') {
            return body.message;
        }
    } catch (error) {
        console.warn('The upload error response is not JSON', error);
    }

    return `Upload failed: ${response.status} ${response.statusText}`;
};

const uploadFile = async (
    workspaceId: number,
    environmentId: number,
    file: File,
    signal: AbortSignal
): Promise<UploadResponseI> => {
    const formData = new FormData();

    formData.append('workspaceId', String(workspaceId));
    formData.append('environment', String(environmentId));
    formData.append('file', file);

    const response = await fetch('/api/automation/internal/asset-files/upload', {
        body: formData,
        method: 'POST',
        signal,
    });

    if (!response.ok) {
        throw new Error(await getErrorMessage(response));
    }

    return response.json();
};

export const useAiHubAttachmentUpload = (workspaceId: number | undefined, environmentId: number) => {
    const [uploads, setUploads] = useState<AttachmentUploadI[]>([]);

    const controllersRef = useRef<Map<string, AbortController>>(new Map());

    const dismiss = useCallback((key: string) => {
        controllersRef.current.get(key)?.abort();
        controllersRef.current.delete(key);

        setUploads((previous) => previous.filter((upload) => upload.key !== key));
    }, []);

    const dismissAll = useCallback(() => {
        controllersRef.current.forEach((controller) => controller.abort());
        controllersRef.current.clear();

        setUploads([]);
    }, []);

    const startUpload = useCallback(
        async (file: File) => {
            if (!isWorkspaceIdKnown(workspaceId)) {
                return;
            }

            const key = getAttachmentKey(file);
            const controller = new AbortController();

            controllersRef.current.get(key)?.abort();
            controllersRef.current.set(key, controller);

            setUploads((previous) => [
                ...previous.filter((upload) => upload.key !== key),
                {file, key, status: 'uploading'},
            ]);

            try {
                const response = await uploadFile(workspaceId, environmentId, file, controller.signal);

                if (controller.signal.aborted) {
                    return;
                }

                aiHubTabsStore
                    .getState()
                    .openResourceTab({kind: 'file', name: response.name, resourceId: String(response.id)});

                dismiss(key);
            } catch (error) {
                if (controller.signal.aborted) {
                    return;
                }

                const message = error instanceof Error ? error.message : 'Upload failed';

                toast.error(message);

                setUploads((previous) =>
                    previous.map((upload) =>
                        upload.key === key ? {...upload, error: message, status: 'error'} : upload
                    )
                );
            }
        },
        [dismiss, environmentId, workspaceId]
    );

    const upload = useCallback(
        (files: File[]) => {
            const rejectedNames: string[] = [];

            for (const file of files) {
                const attachmentFile = toAttachmentFile(file);

                if (attachmentFile) {
                    void startUpload(attachmentFile);
                } else {
                    rejectedNames.push(file.name);
                }
            }

            if (rejectedNames.length > 0) {
                toast.error(`This file type cannot be attached: ${rejectedNames.join(', ')}`);
            }
        },
        [startUpload]
    );

    useEffect(() => dismissAll, [dismissAll, environmentId, workspaceId]);

    return {
        dismiss,
        dismissAll,
        isUploading: uploads.some((attachmentUpload) => attachmentUpload.status === 'uploading'),
        retry: startUpload,
        upload,
        uploads,
    };
};
