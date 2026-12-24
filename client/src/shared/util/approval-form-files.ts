import {formatFileSize} from '@/shared/util/file-upload-utils';

export const MAX_APPROVAL_FILE_SIZE = 10 * 1024 * 1024;

const readBase64Content = (file: File): Promise<string> =>
    new Promise((resolve, reject) => {
        const reader = new FileReader();

        reader.onerror = () => reject(new Error(`Failed to read ${file.name}.`));
        reader.onload = () => {
            const dataUrl = String(reader.result);
            const separatorIndex = dataUrl.indexOf(',');

            resolve(separatorIndex === -1 ? '' : dataUrl.slice(separatorIndex + 1));
        };

        reader.readAsDataURL(file);
    });

export const encodeApprovalFiles = async (values: Record<string, unknown>): Promise<Record<string, unknown>> => {
    const encodedValues = {...values};

    for (const [fieldName, value] of Object.entries(values)) {
        if (!(value instanceof File)) {
            continue;
        }

        if (value.size > MAX_APPROVAL_FILE_SIZE) {
            throw new Error(`${value.name} is too large. The limit is ${formatFileSize(MAX_APPROVAL_FILE_SIZE)}.`);
        }

        encodedValues[fieldName] = {content: await readBase64Content(value), name: value.name};
    }

    return encodedValues;
};

export const omitApprovalFiles = (values: Record<string, unknown>): Record<string, unknown> =>
    Object.fromEntries(Object.entries(values).filter(([, value]) => !(value instanceof File)));
