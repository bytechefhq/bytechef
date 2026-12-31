import {createHash} from 'node:crypto';
import {readFile} from 'node:fs/promises';
import * as path from 'node:path';
import {type Plugin, type Rollup, build} from 'vite';

const MODULE_ID = 'virtual:app-runtime';
const RESOLVED_MODULE_ID = `\0${MODULE_ID}`;
const VIEWER_PAGE = 'app-viewer.html';

export function appRuntime(): Plugin {
    let frameScriptPromise: Promise<string> | undefined;
    let isBuild = false;

    const getFrameScript = () => (frameScriptPromise ??= buildScript('frame'));

    return {
        configResolved: ({command}) => {
            isBuild = command === 'build';
        },
        load: async (id) => {
            if (id !== RESOLVED_MODULE_ID) {
                return;
            }

            const [frameScript, workerScript, frameStyle] = await Promise.all([
                getFrameScript(),
                buildScript('worker'),
                readFile(path.resolve(import.meta.dirname, 'src/app-runtime/frame/frame.css'), 'utf8'),
            ]);

            return [
                `export const frameScript = ${JSON.stringify(frameScript)};`,
                `export const frameStyle = ${JSON.stringify(frameStyle)};`,
                `export const workerScript = ${JSON.stringify(workerScript)};`,
            ].join('\n');
        },
        name: 'bytechef:app-runtime',
        resolveId: (id) => (id === MODULE_ID ? RESOLVED_MODULE_ID : undefined),
        transformIndexHtml: {
            handler: async (html, {filename}) => {
                if (!isBuild || path.basename(filename) !== VIEWER_PAGE) {
                    return html;
                }

                return {
                    html,
                    tags: [
                        {
                            attrs: {
                                content: await createViewerPolicy(getFrameScript),
                                'http-equiv': 'Content-Security-Policy',
                            },
                            injectTo: 'head-prepend',
                            tag: 'meta',
                        },
                    ],
                };
            },
            order: 'post',
        },
    };
}

async function buildScript(mode: 'frame' | 'worker') {
    const output = (await build({
        build: {write: false},
        configFile: path.resolve(import.meta.dirname, 'vite.config.app-runtime.mts'),
        logLevel: 'warn',
        mode,
    })) as Rollup.RollupOutput | Rollup.RollupOutput[];

    const [
        {
            output: [{code}],
        },
    ] = [output].flat();

    if (mode === 'frame' && /[^\n\t\x20-\x7e]|<\/script|<!--/i.test(code)) {
        throw new Error('The script of the app frame cannot be put in a page unchanged.');
    }

    return code;
}

async function createViewerPolicy(getFrameScript: () => Promise<string>) {
    const hash = createHash('sha256')
        .update(await getFrameScript(), 'utf8')
        .digest('base64');

    return (
        `default-src 'none'; frame-src 'none'; script-src 'self' 'sha256-${hash}'; worker-src blob:; ` +
        "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self' data:; connect-src 'self'; " +
        "form-action 'none'; base-uri 'none'"
    );
}
