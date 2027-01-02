import {createElement, useEffect} from 'react';

import {cutText} from './cutText';
import {reportError} from './errors';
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
const WRONG_FILE_MESSAGE =
    'The prop file of Picture must be the value of a File column, such as row.photo, or null. ' +
    "It is undefined when the row has no such column or the row isn't loaded yet.";

export const Picture = ({alt, column, file, rowId, size = 'medium', tableKey}: PictureProps) => {
    const fileId = isFileValue(file) && 'id' in file && file.isPicture ? file.id : null;

    const isMistake = file !== null && !isFileValue(file);

    const description: PictureDescriptionI = {
        alt: typeof alt === 'string' ? cutText(alt, MAXIMUM_ALT_LENGTH) : '',
        column,
        fileId,
        rowId: fileId === null ? 0 : rowId,
        size,
        tableKey,
    };

    useEffect(() => {
        if (isMistake) {
            reportError(new Error(WRONG_FILE_MESSAGE), 'render');
        }
    }, [isMistake]);

    return createElement('picture', {picture: JSON.stringify(description)});
};
