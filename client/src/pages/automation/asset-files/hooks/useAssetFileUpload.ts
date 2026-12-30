import {getUploadErrorMessage} from '@/shared/util/upload-error-utils';
import {useState} from 'react';

interface UploadResultI {
    id: number;
    mimeType: string;
    name: string;
    sizeBytes: number;
}

export const useAssetFileUpload = () => {
    const [progress, setProgress] = useState<number>(0);

    const upload = async (workspaceId: number, environment: number, file: File): Promise<UploadResultI> => {
        const formData = new FormData();

        formData.append('workspaceId', String(workspaceId));
        formData.append('environment', String(environment));
        formData.append('file', file);

        setProgress(0);

        const response = await fetch('/api/automation/internal/asset-files/upload', {
            body: formData,
            method: 'POST',
        });

        if (!response.ok) {
            throw new Error(await getUploadErrorMessage(response));
        }

        setProgress(100);

        return response.json();
    };

    return {progress, upload};
};
