import {relative, resolve} from 'node:path';

import {build, loadConfigFromFile, type Rolldown} from 'vite';

export const SOURCE = resolve(import.meta.dirname, '..');

export interface BuiltEntryI {
    code: string;
    imports: string[];
    modules: string[];
}

export async function buildEntry(entryName: string): Promise<BuiltEntryI> {
    const configFile = resolve(SOURCE, '../vite.config.ts');
    const loadedConfig = await loadConfigFromFile({command: 'build', mode: 'production'}, configFile);

    const result = await build({
        build: {...loadedConfig!.config.build, write: false},
        configFile: false,
        logLevel: 'silent',
    });

    const [{output}] = result as [Rolldown.RolldownOutput];
    const builtChunks = output.filter((file) => file.type === 'chunk');
    const fileNames = new Set([`${entryName}.js`]);

    for (const fileName of fileNames) {
        const chunk = builtChunks.find((builtChunk) => builtChunk.fileName === fileName);

        [...(chunk?.imports ?? []), ...(chunk?.dynamicImports ?? [])].forEach((name) => fileNames.add(name));
    }

    const chunks = builtChunks.filter(({fileName}) => fileNames.has(fileName));

    return {
        code: chunks.map((chunk) => chunk.code).join('\n'),
        imports: [...fileNames].filter((fileName) => !chunks.some((chunk) => chunk.fileName === fileName)),
        modules: chunks.flatMap((chunk) => chunk.moduleIds.map((moduleId) => relative(SOURCE, moduleId))),
    };
}
