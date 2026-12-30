import {Parser, type Token, tokTypes} from 'acorn';
import {createHash} from 'node:crypto';
import {existsSync, readFileSync, readdirSync} from 'node:fs';
import * as path from 'node:path';
import {describe, expect, it} from 'vitest';

const CLIENT_DIRECTORY = path.join(import.meta.dirname, '../../../..');

const DIST_DIRECTORY = path.join(CLIENT_DIRECTORY, 'dist');

const FRAME_SCRIPT_PATH = path.join(CLIENT_DIRECTORY, 'dist-app-runtime/frame.js');

const VIEWER_PAGE_PATH = path.join(DIST_DIRECTORY, 'app-viewer.html');

const IS_BUILT = existsSync(VIEWER_PAGE_PATH) && existsSync(FRAME_SCRIPT_PATH);

function readViewerPage() {
    return new DOMParser().parseFromString(readFileSync(VIEWER_PAGE_PATH, 'utf8'), 'text/html');
}

function readScriptSources(viewerPage: Document) {
    const policies = [...viewerPage.querySelectorAll('meta[http-equiv="Content-Security-Policy"]')].map(
        (meta) => meta.getAttribute('content') || ''
    );

    expect(policies).toHaveLength(1);

    const scriptDirective = policies[0]
        .split(';')
        .map((directive) => directive.trim().split(/\s+/))
        .find(([directiveName]) => directiveName === 'script-src');

    expect(scriptDirective, 'the script-src directive of the meta policy').toBeDefined();

    return scriptDirective!.slice(1);
}

function readEmbeddedStrings(viewerPage: Document) {
    const chunkPaths = [
        ...[...viewerPage.querySelectorAll('script[type="module"][src]')].map((script) => script.getAttribute('src')),
        ...[...viewerPage.querySelectorAll('link[rel="modulepreload"][href]')].map((link) => link.getAttribute('href')),
    ];

    expect(chunkPaths.length).toBeGreaterThan(0);

    const strings: string[] = [];

    for (const chunkPath of chunkPaths) {
        const tokens: Token[] = [];

        Parser.parse(readFileSync(path.join(DIST_DIRECTORY, chunkPath!), 'utf8'), {
            ecmaVersion: 'latest',
            onToken: tokens,
            sourceType: 'module',
        });

        for (const token of tokens) {
            if (token.type === tokTypes.string || token.type === tokTypes.template) {
                strings.push((token as Token & {value: string}).value);
            }
        }
    }

    return strings;
}

describe.skipIf(!IS_BUILT)(
    'the built app viewer page (skipped without client/dist and client/dist-app-runtime: run npm run build:app-runtime, then npm run build)',
    () => {
        it('allows by its meta policy exactly the frame script that its own code embeds', () => {
            const frameScript = readFileSync(FRAME_SCRIPT_PATH, 'utf8');

            const viewerPage = readViewerPage();

            const embeddedFrameScripts = readEmbeddedStrings(viewerPage).filter(
                (embeddedString) => embeddedString === frameScript
            );

            expect(embeddedFrameScripts, 'copies of dist-app-runtime/frame.js in the viewer code').toHaveLength(1);

            const scriptSources = readScriptSources(viewerPage);

            const frameScriptHash = createHash('sha256').update(frameScript, 'utf8').digest('base64');

            expect(scriptSources.filter((scriptSource) => scriptSource.startsWith("'sha256-"))).toEqual([
                `'sha256-${frameScriptHash}'`,
            ]);
            expect(scriptSources).not.toContain("'unsafe-inline'");
        });

        it('loads the code of the chat only when an app asks for it', () => {
            const viewerPage = readViewerPage();

            const loadedPaths = [...viewerPage.querySelectorAll('script[src], link[href]')].map(
                (element) => element.getAttribute('src') || element.getAttribute('href')
            );

            const chatPaths = readdirSync(path.join(DIST_DIRECTORY, 'assets')).filter((fileName) =>
                /^ChatPane-.*\.js$/.test(fileName)
            );

            expect(chatPaths).toHaveLength(1);
            expect(loadedPaths.filter((loadedPath) => loadedPath?.includes('ChatPane-'))).toEqual([]);
        });
    }
);
