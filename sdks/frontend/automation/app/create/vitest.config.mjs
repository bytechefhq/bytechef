import {fileURLToPath} from 'node:url';

const testFolder = fileURLToPath(new URL('./test', import.meta.url));

export default {
    oxc: {jsx: {runtime: 'automatic'}},
    resolve: {
        alias: [
            {find: /^@\/components\/ui\//, replacement: `${testFolder}/ui/`},
            {find: /^@bytechef\/app\/files$/, replacement: `${testFolder}/fake-files.ts`},
        ],
        dedupe: ['react', 'react-dom'],
    },
    test: {include: ['test/**/*.test.{mjs,ts,tsx}']},
};
