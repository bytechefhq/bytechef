import {readdirSync, readFileSync} from 'node:fs';
import {describe, expect, it} from 'vitest';

const folder = new URL('../template/src/components/files/', import.meta.url);

describe('file components of the template', () => {
    it.each(readdirSync(folder))('%s imports only the UI parts, React and the browser part of the SDK', (name) => {
        const source = readFileSync(new URL(name, folder), 'utf8');

        const modules = [...source.matchAll(/(?:from|import)\s*\(?\s*['"]([^'"]+)['"]/g)].map(([, module]) => module);

        expect(modules).not.toEqual([]);

        for (const module of modules) {
            expect(module).toMatch(/^(react|@bytechef\/app\/files|@\/components\/ui\/[a-z-]+)$/);
        }
    });
});
