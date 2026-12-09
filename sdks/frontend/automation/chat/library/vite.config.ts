/// <reference types="vite/client" />
/// <reference types="vitest" />
import path, {resolve} from 'node:path';
import {fileURLToPath} from 'node:url';
import {defineConfig} from 'vite';
import react from '@vitejs/plugin-react';
import dts from 'vite-plugin-dts';
import {libInjectCss} from 'vite-plugin-lib-inject-css';
import tailwindcss from '@tailwindcss/vite';

// https://vitejs.dev/config/
export default defineConfig({
    plugins: [
        react(),
        tailwindcss(),
        libInjectCss(),
        dts({
            entryRoot: 'src',
            exclude: ['**/*.stories.tsx', 'src/test', '**/tests/**', '**/*.test.ts', '**/*.test.tsx'],
            tsconfigPath: 'tsconfig.app.json',
        }),
    ],
    resolve: {
        alias: [
            {find: '@', replacement: resolve(__dirname, './src')},
            {
                find: /^use-sync-external-store\/shim$/,
                replacement: resolve(__dirname, './src/shims/use-sync-external-store-shim.ts'),
            },
        ],
    },
    build: {
        lib: {
            entry: resolve(__dirname, 'src/main.ts'),
            formats: ['es'],
            fileName: 'index',
        },
        rollupOptions: {
            external: ['react', 'react-dom', 'react/jsx-runtime', '@emotion/is-prop-valid'],
            output: {
                assetFileNames: (assetInfo) => {
                    if (assetInfo.name && assetInfo.name.endsWith('.css')) return 'style.css';
                    return 'assets/[name][extname]';
                },
                globals: {
                    react: 'React',
                    'react-dom': 'ReactDOM',
                },
            },
        },
    },
    test: {
        globals: true,
        environment: 'jsdom',
        setupFiles: './src/test/setup.ts',
        css: true,
        coverage: {
            provider: 'v8',
            include: ['src/components', 'src/hooks', 'src/utils'],
            exclude: ['**/*.stories.tsx', '**/*.test.tsx'],
        },
    },
});
