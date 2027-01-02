import {formatBytes} from '@/pages/automation/asset-files/utils/assetFileFormat';

import type {FileValueI} from '../components/cell-renderers/types';

export const isDataTableFile = (value: unknown): value is FileValueI => {
    if (typeof value !== 'object' || value === null) {
        return false;
    }

    const {isPicture, name, size} = value as Partial<Record<keyof FileValueI, unknown>>;

    return typeof isPicture === 'boolean' && typeof name === 'string' && (size == null || typeof size === 'number');
};

export const formatDataTableFileSize = ({size}: FileValueI): string => (size == null ? '' : formatBytes(size));

export const formatDataTableFile = (file: FileValueI): string => {
    const size = formatDataTableFileSize(file);

    return size ? `${file.name} (${size})` : file.name;
};
