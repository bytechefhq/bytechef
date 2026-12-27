import {createElement} from 'react';

import {cutText} from './cutText';
import {type FileValueI, isFileValue} from './files';

import type {PictureDescriptionI, PictureSizeType, RowIdType, UploadedFileI} from './protocol';

export interface PictureProps {
    alt: string;
    column: string;
    file: FileValueI | UploadedFileI | null;
    rowId: RowIdType;
    size?: PictureSizeType;
    tableKey: string;
}

const MAXIMUM_ALT_LENGTH = 500;

export const Picture = ({alt, column, file, rowId, size = 'medium', tableKey}: PictureProps) => {
    const fileId = isFileValue(file) && 'id' in file && file.isPicture ? file.id : null;

    const description: PictureDescriptionI = {
        alt: typeof alt === 'string' ? cutText(alt, MAXIMUM_ALT_LENGTH) : '',
        column,
        fileId,
        rowId: fileId === null ? 0 : rowId,
        size,
        tableKey,
    };

    return createElement('picture', {picture: JSON.stringify(description)});
};
