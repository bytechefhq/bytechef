import * as path from 'node:path';
import {defineConfig} from 'vite';

export default defineConfig({
    build: {
        emptyOutDir: true,
        lib: {
            entry: path.resolve(import.meta.dirname, 'src/app-runtime/worker/main.ts'),
            fileName: () => 'worker.js',
            formats: ['iife'],
            name: 'appRuntime',
        },
        outDir: 'dist-app-runtime',
        target: 'es2022',
    },
    define: {
        'process.env.NODE_ENV': JSON.stringify('production'),
    },
    publicDir: false,
});
