import {formatBytes} from '@/pages/automation/asset-files/utils/assetFileFormat';

import type {FileValueI} from '../components/cell-renderers/types';

export const isDataTableFile = (value: unknown): value is FileValueI => {
    if (typeof value !== 'object' || value === null) {
        return false;
    }

    const {isPicture, name, size} = value as Partial<Record<keyof FileValueI, unknown>>;

    return typeof isPicture === 'boolean' && typeof name === 'string' && typeof size === 'number';
};

export const formatDataTableFile = ({name, size}: FileValueI): string => `${name} (${formatBytes(size)})`;
