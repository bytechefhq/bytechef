import {fileLimitHandler, uploadFileHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

import {bytechef} from '@/server/bytechef';
import {fileOptions} from '@/server/files';

export const Route = createFileRoute('/api/files/uploads')({
    server: {
        handlers: {GET: fileLimitHandler(fileOptions), POST: uploadFileHandler(fileOptions)},
        middleware: [bytechef],
    },
});
