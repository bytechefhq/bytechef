import {lingui} from '@lingui/vite-plugin';
import babelPlugin from '@rolldown/plugin-babel';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import * as path from 'node:path';
import {defineConfig} from 'vite';
import {viteSingleFile} from 'vite-plugin-singlefile';
import svgr from 'vite-plugin-svgr';

const MCP_APP_NAMES = [
    'ai-agent-viewer',
    'api-collection-viewer',
    'code-workflow-viewer',
    'custom-component-viewer',
    'data-table-viewer',
    'file-viewer',
    'workflow-editor',
    'workflow-execution-viewer',
];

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
            react(),
            tailwindcss(),
            babelPlugin({
                plugins: ['@lingui/babel-plugin-lingui-macro'],
            }),
            lingui(),
            svgr(),
            viteSingleFile(),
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
