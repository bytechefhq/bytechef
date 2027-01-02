import * as path from 'node:path';
import {defineConfig} from 'vite';

export default defineConfig(({mode}) => ({
    build: {
        emptyOutDir: mode === 'worker',
        lib: {
            entry: path.resolve(import.meta.dirname, `src/app-runtime/${mode}/main.ts`),
            fileName: () => `${mode}.js`,
            formats: ['iife'],
            name: 'appRuntime',
        },
        outDir: 'dist-app-runtime',
        rolldownOptions: {
            output: {
                charset: 'ascii',
            },
        },
        target: 'es2022',
    },
    define: {
        'process.env.NODE_ENV': JSON.stringify('production'),
    },
    publicDir: false,
}));
