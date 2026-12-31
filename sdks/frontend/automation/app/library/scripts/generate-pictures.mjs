import {existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync} from 'node:fs';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {parseArgs} from 'node:util';

import ts from 'typescript';

const REPAIR = 'run "npm run generate:pictures" in sdks/frontend/automation/app/library';

const SETS = [
    {
        files: [
            'chatFiles',
            'fileChecks',
            'fileMessages',
            'fileNames',
            'pictureHeader',
            'pictureSize',
            'prepareFile',
            'preparePicture',
            'readPictureFile',
            'timeLimit',
        ],
        sourceFolder: '.',
        targetFolder: 'pictures',
    },
    {
        files: ['addedFiles', 'appChat', 'callErrors', 'chatTexts', 'chatTypes', 'followAnswer', 'questionAnswers'],
        sourceFolder: 'chat',
        targetFolder: 'chat',
    },
];

const {values: options} = parseArgs({
    options: {
        check: {default: false, type: 'boolean'},
        source: {
            default: fileURLToPath(new URL('../../../../../../client/src/app-runtime/shared', import.meta.url)),
            type: 'string',
        },
        target: {default: fileURLToPath(new URL('../src/generated', import.meta.url)), type: 'string'},
    },
});

function readFile(folder, fileName) {
    const path = join(folder, fileName);

    return existsSync(path) ? readFileSync(path) : undefined;
}

function toCopiedSet({files, sourceFolder, targetFolder}) {
    const fileNames = files.map((file) => `${file}.ts`);
    const source = join(options.source, sourceFolder);
    const target = join(options.target, targetFolder);

    const findFileProblems = (fileName) => {
        const content = readFile(source, fileName);

        if (content === undefined) {
            return [`${fileName} is missing in ${source}. Correct SETS in generate-pictures.mjs, then ${REPAIR}.`];
        }

        const {importedFiles} = ts.preProcessFile(content.toString('utf8'), true, true);

        return importedFiles
            .filter((importedFile) => !files.some((file) => importedFile.fileName === `./${file}`))
            .map(
                (importedFile) =>
                    `${fileName} imports ${importedFile.fileName}, which is not copied. ` +
                    `Remove the import or add the file to SETS in generate-pictures.mjs, then ${REPAIR}.`
            );
    };

    const findOtherNames = () => {
        const copiedNames = existsSync(target) ? readdirSync(target) : [];

        return copiedNames.filter((copiedName) => !fileNames.includes(copiedName));
    };

    const findCopyProblems = () => {
        const changedNames = fileNames.filter((fileName) => {
            const copy = readFile(target, fileName);

            return copy === undefined || !copy.equals(readFileSync(join(source, fileName)));
        });

        return [
            ...changedNames.map(
                (fileName) => `${fileName} is missing or differs from the file of the client: ${REPAIR}.`
            ),
            ...findOtherNames().map((fileName) => `${fileName} is not a file of the client: ${REPAIR}.`),
        ];
    };

    const writeCopies = () => {
        mkdirSync(target, {recursive: true});

        for (const fileName of fileNames) {
            writeFileSync(join(target, fileName), readFileSync(join(source, fileName)));
        }

        for (const fileName of findOtherNames()) {
            rmSync(join(target, fileName), {recursive: true});
        }
    };

    return {findCopyProblems, findSourceProblems: () => fileNames.flatMap(findFileProblems), writeCopies};
}

const copiedSets = SETS.map(toCopiedSet);

const sourceProblems = copiedSets.flatMap(({findSourceProblems}) => findSourceProblems());

const problems =
    sourceProblems.length === 0 && options.check
        ? copiedSets.flatMap(({findCopyProblems}) => findCopyProblems())
        : sourceProblems;

if (problems.length > 0) {
    console.error(problems.join('\n'));

    process.exitCode = 1;
} else if (!options.check) {
    for (const {writeCopies} of copiedSets) {
        writeCopies();
    }
}
