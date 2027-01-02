import {readFileSync} from 'node:fs';
import {resolve} from 'node:path';

import {createElement} from 'react';
import {renderToString} from 'react-dom/server';
import {beforeAll, describe, expect, it} from 'vitest';

import {type BuiltEntryI, buildEntry, SOURCE} from './test/builtEntry';

const FORBIDDEN_LIST = /^const FORBIDDEN = \[([^\]]+)\];$/m;

const MAXIMUM_BYTES = 30_000;

describe('the entry point of the chat', () => {
    let builtEntry: BuiltEntryI;

    beforeAll(async () => {
        builtEntry = await buildEntry('chat');
    }, 60_000);

    it('reaches only the files for the browser and the copied ones, and loads react from the app', () => {
        const {imports, modules} = builtEntry;

        expect(modules).toContain('chat/useAgentChat.ts');
        expect(modules).toContain('generated/chat/appChat.ts');
        expect(
            modules.filter((module) => !/^(chat\.ts$|chat\/|files\/fileTexts\.ts$|generated\/chat\/)/.test(module))
        ).toEqual([]);
        expect(imports).toEqual(['react']);
    });

    it('stays small with everything it loads', () => {
        const bytes = new TextEncoder().encode(builtEntry.code);

        expect(bytes.length).toBeLessThanOrEqual(MAXIMUM_BYTES);
    });

    it('holds none of the texts a client bundle must not have', () => {
        const check = readFileSync(resolve(SOURCE, '../../test-app/scripts/check-bundle.mjs'), 'utf8');
        const [, list = ''] = FORBIDDEN_LIST.exec(check) ?? [];
        const texts = [...list.matchAll(/'([^']+)'/g)].map(([, text]) => text!);

        expect(texts).toContain('/api/app/v1');
        expect(texts.filter((text) => builtEntry.code.includes(text))).toEqual([]);
    });

    it('draws a loading chat on the server without a request', async () => {
        const {useAgentChat} = await import('./chat');

        const Chat = () => {
            const {isLoading, messages} = useAgentChat('support');

            return createElement('p', null, `${isLoading} ${messages.length}`);
        };

        expect(renderToString(createElement(Chat))).toBe('<p>true 0</p>');
    });
});
