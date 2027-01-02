import {readdirSync, readFileSync} from 'node:fs';
import {describe, expect, it} from 'vitest';

const PACKAGES = {
    chat: [
        '@assistant-ui/react',
        '@assistant-ui/react-markdown',
        '@bytechef/app/chat',
        'lucide-react',
        'react',
        'remark-gfm',
    ],
    files: ['@bytechef/app/files', 'react'],
};

describe.each(Object.entries(PACKAGES))('the %s components of the template', (name, packages) => {
    const folder = new URL(`../template/src/components/${name}/`, import.meta.url);

    it.each(readdirSync(folder))('%s imports only the UI parts and the packages they need', (fileName) => {
        const source = readFileSync(new URL(fileName, folder), 'utf8');

        const modules = [...source.matchAll(/(?:from|import)\s*\(?\s*['"]([^'"]+)['"]/g)].map(([, module]) => module);

        expect(modules.filter((module) => !packages.includes(module) && !isOwnPart(module))).toEqual([]);
    });
});

function isOwnPart(module) {
    return /^(?:@\/components\/ui|\.)\/[a-z-]+$/.test(module);
}
