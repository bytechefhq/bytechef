import {spawnSync} from 'node:child_process';
import {cpSync, mkdtempSync, readFileSync, readdirSync, rmSync, writeFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';

import {afterEach, beforeEach, describe, expect, it} from 'vitest';

const COMMAND = 'npm run generate:pictures';
const CHAT_FILE_NAMES = [
    'addedFiles.ts',
    'appChat.ts',
    'callErrors.ts',
    'chatTexts.ts',
    'chatTypes.ts',
    'followAnswer.ts',
    'questionAnswers.ts',
];
const FILE_NAMES = [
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
    'SETS in generate-pictures.mjs changed. Change the lists here and in client/src/app-runtime/shared/tests/sdkCopies.test.ts too.';
const SCRIPT = fileURLToPath(new URL('../scripts/generate-pictures.mjs', import.meta.url));
const SHARED_FOLDER = fileURLToPath(new URL('../../../../../../client/src/app-runtime/shared', import.meta.url));

describe('generate-pictures', {timeout: 60_000}, () => {
    let chatTarget: string;
    let folder: string;
    let source: string;
    let target: string;

    const run = (...options: string[]) => {
        const {status, stderr} = spawnSync(
            process.execPath,
            [SCRIPT, '--source', source, '--target', join(folder, 'generated'), ...options],
            {encoding: 'utf8'}
        );

        return {status, stderr};
    };

    const append = (directory: string, fileName: string, text: string) =>
        writeFileSync(join(directory, fileName), `${readFileSync(join(directory, fileName), 'utf8')}${text}`);

    beforeEach(() => {
        folder = mkdtempSync(join(tmpdir(), 'generate-pictures-'));
        source = join(folder, 'source');
        chatTarget = join(folder, 'generated', 'chat');
        target = join(folder, 'generated', 'pictures');

        cpSync(SHARED_FOLDER, source, {recursive: true});
    });

    afterEach(() => {
        rmSync(folder, {force: true, recursive: true});
    });

    it('copies the files of the list byte for byte, which the check accepts', () => {
        expect(run()).toEqual({status: 0, stderr: ''});

        expect(readdirSync(target).sort(), LIST_MESSAGE).toEqual(FILE_NAMES);

        for (const fileName of FILE_NAMES) {
            expect(readFileSync(join(target, fileName)).equals(readFileSync(join(source, fileName)))).toBe(true);
        }

        expect(readdirSync(chatTarget).sort(), LIST_MESSAGE).toEqual(CHAT_FILE_NAMES);

        for (const fileName of CHAT_FILE_NAMES) {
            const sourceFile = readFileSync(join(source, 'chat', fileName));

            expect(readFileSync(join(chatTarget, fileName)).equals(sourceFile)).toBe(true);
        }

        expect(run('--check')).toEqual({status: 0, stderr: ''});
    });

    it.each([
        ['a changed byte in a copy', () => append(target, 'timeLimit.ts', ' '), 'timeLimit.ts'],
        ['a changed byte in the client', () => append(source, 'fileChecks.ts', '\n'), 'fileChecks.ts'],
        ['a changed byte in a copy of the chat', () => append(chatTarget, 'appChat.ts', ' '), 'appChat.ts'],
        ['a missing copy', () => rmSync(join(target, 'pictureSize.ts')), 'pictureSize.ts'],
        ['a copy that is not in the list', () => writeFileSync(join(target, 'old.ts'), ''), 'old.ts'],
    ])('fails the check for %s and names the command, which repairs it', (_, change, fileName) => {
        run();

        change();

        const {status, stderr} = run('--check');

        expect(status).toBe(1);
        expect(stderr).toContain(fileName);
        expect(stderr).toContain(COMMAND);

        expect(run()).toEqual({status: 0, stderr: ''});
        expect(run('--check')).toEqual({status: 0, stderr: ''});
    });

    it.each([
        ["import {isName} from './callChecks';\n", './callChecks'],
        ["import type {DownloadContentType} from './download';\n", './download'],
        ["export * from '../viewer/turns';\n", '../viewer/turns'],
        ["void import('react');\n", 'react'],
    ])('fails for the additional import %j, writes nothing and names the command', (line, name) => {
        run();

        append(source, 'prepareFile.ts', line);

        for (const options of [[], ['--check']]) {
            const {status, stderr} = run(...options);

            expect(status).toBe(1);
            expect(stderr).toContain(`prepareFile.ts imports ${name}`);
            expect(stderr).toContain(COMMAND);
        }

        expect(readFileSync(join(target, 'prepareFile.ts'), 'utf8')).not.toContain(line);
    });

    it('fails when a file of the list is gone from the client', () => {
        run();

        rmSync(join(source, 'timeLimit.ts'));

        for (const options of [[], ['--check']]) {
            const {status, stderr} = run(...options);

            expect(status).toBe(1);
            expect(stderr).toContain('timeLimit.ts');
            expect(stderr).toContain(COMMAND);
        }
    });
});
