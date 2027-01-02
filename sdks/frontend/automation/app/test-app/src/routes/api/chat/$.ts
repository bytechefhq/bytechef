import {chatHandler} from '@bytechef/app/tanstack-start';
import {createFileRoute} from '@tanstack/react-router';

const handleChat = chatHandler({agents: ['support']});

export const Route = createFileRoute('/api/chat/$')({
    server: {handlers: {DELETE: handleChat, GET: handleChat, POST: handleChat}},
});
