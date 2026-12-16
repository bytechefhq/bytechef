import babelPlugin from '@rolldown/plugin-babel';
import tailwindcss from '@tailwindcss/vite';
import basicSsl from '@vitejs/plugin-basic-ssl';
import react from '@vitejs/plugin-react';
import * as path from 'node:path';
import {resolve} from 'node:path';
import {defineConfig, loadEnv} from 'vite';
import svgr from 'vite-plugin-svgr';
import {lingui} from '@lingui/vite-plugin';

import {appRuntime} from './vite.app-runtime-plugin.mjs';

const getVendorChunkName = (id: string) => {
    if (id.includes('posthog-js')) {
        return 'vendor-analytics';
    }

    if (id.includes('@tanstack/react-query')) {
        return 'vendor-query';
    }

    if (id.includes('/react/') || id.includes('/react-dom/') || id.includes('/react-router-dom/')) {
        return 'vendor-react';
    }

    if (id.includes('@radix-ui/react-icons') || id.includes('lucide-react')) {
        return 'vendor-ui';
    }
};

// https://vitejs.dev/config/
export default ({mode}) => {
    // Make Vite env vars available.
    // https://stackoverflow.com/a/66389044
    process.env = {...process.env, ...loadEnv(mode, process.cwd())};

    const isHttps = () => process.env.VITE_HTTPS === 'true';

    return defineConfig({
        build: {
            rollupOptions: {
                input: {
                    appViewer: resolve(__dirname, 'app-viewer.html'),
                    automationHub: resolve(__dirname, 'automation-hub.html'),
                    connect: resolve(__dirname, 'connect.html'),
                    integrationMarketplace: resolve(__dirname, 'integration-marketplace.html'),
                    main: resolve(__dirname, 'index.html'),
                    workflowBuilder: resolve(__dirname, 'workflow-builder.html'),
                },
                output: {
                    codeSplitting: {
                        groups: [
                            {
                                name: 'vendor-react-core',
                                priority: 1,
                                test: /node_modules\/(@radix-ui\/react-(compose-refs|slot)|react|react-dom|scheduler)\//,
                            },
                            {
                                name: getVendorChunkName,
                            },
                        ],
                    },
                },
            },
        },
        plugins: [
            react(),
            tailwindcss(),
            babelPlugin({
                plugins: ['@lingui/babel-plugin-lingui-macro'],
            }),
            lingui(),
            svgr(),
            isHttps() && basicSsl(),
            appRuntime(),
        ],
        resolve: {
            dedupe: ['react', 'react-dom'],
            tsconfigPaths: true,
            alias: {
                '@': path.resolve(__dirname, './src'),
                '@bytechef/embedded': path.resolve(__dirname, '../sdks/frontend/embedded/library/src/main.ts'),
                '@bytechef/embedded-api': path.resolve(__dirname, '../sdks/api/typescript/src/configuration/index.ts'),
                'monaco-editor/esm/vs/editor/editor.worker.js': path.resolve(
                    __dirname,
                    'node_modules/monaco-editor/esm/vs/editor/editor.worker.js'
                ),
            },
        },
        server: {
            allowedHosts: ['.ngrok-free.app', '.ngrok-free.dev', '.ngrok.app', '.ngrok.dev'],
            host: '127.0.0.1',
            proxy: {
                '/.well-known': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/actuator': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/api': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/approvals': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/callback': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/client-metadata.json': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/graphql': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/icons': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
                '/job/resume': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/authorize': {
                    changeOrigin: false,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/introspect': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/jwks': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/register': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/revoke': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/oauth2/token': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                },
                '/webhooks': {
                    changeOrigin: true,
                    secure: false,
                    target: 'http://localhost:9555',
                    // rewrite: (path) => path.replace(/^\/api/, ""),
                },
            },
        },
    });
};
