import {chatHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

import {bytechef} from '@/server/bytechef';
import {chatOptions} from '@/server/chat';

const handleChat = chatHandler(chatOptions);

export const Route = createFileRoute('/api/chat/$')({
    server: {
        handlers: {DELETE: handleChat, GET: handleChat, POST: handleChat},
        middleware: [bytechef],
    },
});
