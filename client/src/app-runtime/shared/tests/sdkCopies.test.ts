import {existsSync, readFileSync, readdirSync} from 'node:fs';
import * as path from 'node:path';
import {describe, expect, it} from 'vitest';

const COPIES_FOLDER = path.join(
    import.meta.dirname,
    '../../../../../sdks/frontend/automation/app/library/src/generated'
);
const CHAT_FILE_NAMES = [
    'addedFiles.ts',
    'appChat.ts',
    'callErrors.ts',
    'chatTexts.ts',
    'chatTypes.ts',
    'followAnswer.ts',
    'questionAnswers.ts',
];
const PICTURE_FILE_NAMES = [
    'chatFiles.ts',
    'fileChecks.ts',
    'fileMessages.ts',
    'fileNames.ts',
    'pictureHeader.ts',
    'pictureSize.ts',
    'prepareFile.ts',
    'preparePicture.ts',
    'readPictureFile.ts',
    'timeLimit.ts',
];
const LIST_MESSAGE =
    'The App SDK holds other files than the lists in this test. If SETS in its generate-pictures.mjs changed, change the lists here too, otherwise run "npm run generate:pictures" in sdks/frontend/automation/app/library.';
const REPAIR_MESSAGE =
    'The App SDK has a copy of this file. Run "npm run generate:pictures" in sdks/frontend/automation/app/library.';
const SHARED_FOLDER = path.join(import.meta.dirname, '..');

describe.each([
    ['chat', 'chat', CHAT_FILE_NAMES],
    ['pictures', '.', PICTURE_FILE_NAMES],
])('the copies in the folder %s of the App SDK', (copiesFolder, sourceFolder, fileNames) => {
    it('are the files of the list', () => {
        const folder = path.join(COPIES_FOLDER, copiesFolder);

        const copiedNames = existsSync(folder) ? readdirSync(folder) : [];

        expect(copiedNames.sort(), LIST_MESSAGE).toEqual(fileNames);
    });

    it.each(fileNames)('hold %s as it is here', (fileName) => {
        const copyPath = path.join(COPIES_FOLDER, copiesFolder, fileName);

        const copy = existsSync(copyPath) ? readFileSync(copyPath, 'utf8') : undefined;

        expect(copy, REPAIR_MESSAGE).toBe(readFileSync(path.join(SHARED_FOLDER, sourceFolder, fileName), 'utf8'));
    });
});
