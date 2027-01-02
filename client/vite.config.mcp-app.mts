import {lingui} from '@lingui/vite-plugin';
import babelPlugin from '@rolldown/plugin-babel';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import * as path from 'node:path';
import {type Plugin, defineConfig} from 'vite';
import {viteSingleFile} from 'vite-plugin-singlefile';
import svgr from 'vite-plugin-svgr';

import {appRuntime} from './vite.app-runtime-plugin.mjs';

const MCP_APP_NAMES = [
    'ai-agent-viewer',
    'api-collection-viewer',
    'app-viewer',
    'code-workflow-viewer',
    'custom-component-viewer',
    'data-table-viewer',
    'file-viewer',
    'workflow-execution-viewer',
    'workflow-viewer',
];

const APP_VIEWER_NAME = 'app-viewer';
const ENGLISH_LOCALE_ID = '\0bytechef:zod-english-locale';
const CHAT_DIRECTORY = '/src/app-runtime/viewer/chat/ChatPane';
const MAXIMUM_APP_VIEWER_BYTES = 1_600_000;
const STYLE_SOURCES = [
    'app-runtime/viewer/*.tsx',
    'components/Badge',
    'components/Button',
    'components/Tooltip',
    'components/ui/{alert-dialog,button,tooltip}.tsx',
    'mcp-apps/app-viewer',
    'mcp-apps/shared',
];

function reduceAppViewer(): Plugin {
    return {
        enforce: 'pre',
        load: (id) => (id === ENGLISH_LOCALE_ID ? "export {default as en} from 'zod/v4/locales/en.js';" : undefined),
        name: 'bytechef:reduce-app-viewer',
        resolveId: (source, importer) =>
            source === '../locales/index.js' && importer?.includes('/node_modules/zod/v4/')
                ? ENGLISH_LOCALE_ID
                : undefined,
        transform: (code, id) => {
            if (!id.endsWith('/src/styles/index.css')) {
                return undefined;
            }

            const sources = STYLE_SOURCES.map((source) => `@source '../${source}';`).join('\n');

            return code
                .replace("@import 'tailwindcss';", "@import 'tailwindcss' source(none);")
                .replace(
                    "@config '../../tailwind.config.js';",
                    `@config '../../tailwind.config.app-viewer.js';\n${sources}`
                );
        },
    };
}

function checkAppViewer(): Plugin {
    return {
        enforce: 'post',
        generateBundle(_options, bundle) {
            const size = Object.values(bundle)
                .map((output) => Buffer.byteLength(output.type === 'chunk' ? output.code : output.source))
                .reduce((sum, outputSize) => sum + outputSize, 0);

            if (size > MAXIMUM_APP_VIEWER_BYTES) {
                this.error(`The view has ${size} bytes, more than ${MAXIMUM_APP_VIEWER_BYTES}.`);
            }

            if ([...this.getModuleIds()].some((moduleId) => moduleId.includes(CHAT_DIRECTORY))) {
                this.error('The chat of apps must not be part of the view.');
            }
        },
        name: 'bytechef:check-app-viewer',
    };
}

export default defineConfig(({mode}) => {
    if (!MCP_APP_NAMES.includes(mode)) {
        throw new Error(`Unknown MCP App '${mode}'; pass --mode with one of: ${MCP_APP_NAMES.join(', ')}`);
    }

    return {
        base: '',
        build: {
            cssCodeSplit: false,
            emptyOutDir: true,
            outDir: `dist-mcp-apps/${mode}`,
            rollupOptions: {
                input: path.resolve(import.meta.dirname, `mcp-${mode}.html`),
            },
            target: 'es2022',
        },
        plugins: [
            ...(mode === APP_VIEWER_NAME ? [reduceAppViewer()] : []),
            react(),
            tailwindcss(),
            babelPlugin({
                plugins: ['@lingui/babel-plugin-lingui-macro'],
            }),
            lingui(),
            svgr(),
            ...(mode === APP_VIEWER_NAME ? [appRuntime()] : []),
            viteSingleFile(),
            ...(mode === APP_VIEWER_NAME ? [checkAppViewer()] : []),
        ],
        publicDir: false,
        resolve: {
            alias: {
                '@': path.resolve(import.meta.dirname, './src'),
                '@bytechef/embedded-api': path.resolve(
                    import.meta.dirname,
                    '../sdks/api/typescript/src/configuration/index.ts'
                ),
                '@dagrejs/dagre': path.resolve(import.meta.dirname, 'node_modules/@dagrejs/dagre/dist/dagre.cjs'),
            },
            dedupe: ['react', 'react-dom'],
            tsconfigPaths: true,
        },
    };
});
