import {existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {parseArgs} from 'node:util';

import ts from 'typescript';

const REPAIR = 'run "npm run generate:pictures" in sdks/frontend/automation/app/library';

const FILES = [
    'fileChecks',
    'fileMessages',
    'fileNames',
    'pictureHeader',
    'pictureSize',
    'prepareFile',
    'preparePicture',
    'readPictureFile',
    'timeLimit',
];

const FILE_NAMES = FILES.map((file) => `${file}.ts`);

const {values: options} = parseArgs({
    options: {
        check: {default: false, type: 'boolean'},
        source: {
            default: fileURLToPath(new URL('../../../../../../client/src/app-runtime/shared', import.meta.url)),
            type: 'string',
        },
        target: {default: fileURLToPath(new URL('../src/generated/pictures', import.meta.url)), type: 'string'},
    },
});

function readFile(folder, fileName) {
    const path = join(folder, fileName);

    return existsSync(path) ? readFileSync(path) : undefined;
}

function findSourceProblems(fileName) {
    const content = readFile(options.source, fileName);

    if (content === undefined) {
        return [`${fileName} is missing in ${options.source}. Correct FILES in generate-pictures.mjs, then ${REPAIR}.`];
    }

    const {importedFiles} = ts.preProcessFile(content.toString('utf8'), true, true);

    return importedFiles
        .filter((importedFile) => !FILES.some((file) => importedFile.fileName === `./${file}`))
        .map(
            (importedFile) =>
                `${fileName} imports ${importedFile.fileName}, which is not copied. ` +
                `Remove the import or add the file to FILES in generate-pictures.mjs, then ${REPAIR}.`
        );
}

function findOtherNames() {
    const copiedNames = existsSync(options.target) ? readdirSync(options.target) : [];

    return copiedNames.filter((copiedName) => !FILE_NAMES.includes(copiedName));
}

function findCopyProblems() {
    const changedNames = FILE_NAMES.filter((fileName) => {
        const copy = readFile(options.target, fileName);

        return copy === undefined || !copy.equals(readFileSync(join(options.source, fileName)));
    });

    return [
        ...changedNames.map((fileName) => `${fileName} is missing or differs from the file of the client: ${REPAIR}.`),
        ...findOtherNames().map((fileName) => `${fileName} is not a file of the client: ${REPAIR}.`),
    ];
}

function writeCopies() {
    mkdirSync(options.target, {recursive: true});

    for (const fileName of FILE_NAMES) {
        writeFileSync(join(options.target, fileName), readFileSync(join(options.source, fileName)));
    }

    for (const fileName of findOtherNames()) {
        rmSync(join(options.target, fileName), {recursive: true});
    }
}

const sourceProblems = FILE_NAMES.flatMap(findSourceProblems);

const problems = sourceProblems.length === 0 && options.check ? findCopyProblems() : sourceProblems;

if (problems.length > 0) {
    console.error(problems.join('\n'));

    process.exitCode = 1;
} else if (!options.check) {
    writeCopies();
}
