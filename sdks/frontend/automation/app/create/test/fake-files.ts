import {vi} from 'vitest';

import type * as files from '../../library/src/files';

export type * from '../../library/src/files';
export {FileError} from '../../library/src/files/fileErrors';
export {formatFileSize} from '../../library/src/generated/pictures/fileChecks';
export {getBusyFileMessage, getFailedFileMessage} from '../../library/src/generated/pictures/fileMessages';

export const downloadFile = vi.fn<typeof files.downloadFile>();
export const loadPicture = vi.fn<typeof files.loadPicture>();
export const uploadFile = vi.fn<typeof files.uploadFile>();
