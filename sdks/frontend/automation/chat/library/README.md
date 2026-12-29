# @bytechef/chat

ByteChef Automation Chat SDK - A React-based embeddable chat widget for workflow automation powered by assistant-ui.

## Features

- 🚀 **Easy Integration** - Simple React components that work anywhere
- 💬 **Two Modes** - Embeddable and Modal implementations
- 📡 **Real-time Streaming** - Server-Sent Events (SSE) support for live responses
- 📎 **File Attachments** - Support for image and document uploads
- 🎨 **Customizable** - Fully styled with TailwindCSS, easy to customize
- 📱 **Responsive** - Works seamlessly on desktop and mobile
- ♿ **Accessible** - Built with accessibility in mind
- 🔒 **Type-Safe** - Full TypeScript support

## Installation

```bash
npm install @bytechef/chat
```

The package needs React and React DOM 19.2 or later. It is `0.x`, so a minor version can contain breaking changes.

## Quick Start

### Embeddable Chat

```tsx
import {AutomationChat} from '@bytechef/chat';

function App() {
    return (
        <AutomationChat
            config={{
                webhookUrl: 'https://your-bytechef-instance.com/webhooks/your-webhook-id/sse',
            }}
        />
    );
}
```

### Modal Chat

```tsx
import {AutomationChatModal} from '@bytechef/chat';

function App() {
    return (
        <AutomationChatModal
            config={{
                webhookUrl: 'https://your-bytechef-instance.com/webhooks/your-webhook-id/sse',
                title: 'Chat with us',
            }}
            position="bottom-right"
        />
    );
}
```

## Configuration

### AutomationChatConfig

```typescript
interface AutomationChatConfig {
    /**
     * The full webhook URL to connect to
     * If the URL ends with '/sse', SSE streaming will be used automatically
     */
    webhookUrl: string;

    /**
     * Welcome message title
     * @default 'Hello there!'
     */
    title?: string;

    /**
     * Welcome message description
     * @default 'How can I help you today?'
     */
    description?: string;

    /**
     * Optional suggestions to display in the welcome screen
     */
    suggestions?: Suggestion[];
}

type Suggestion = {
    title: string;
    label: string;
    prompt: string;
};
```

### AutomationChatModal Additional Props

```typescript
interface AutomationChatModalConfig extends AutomationChatConfig {
    /**
     * Modal title
     * @default 'Chat'
     */
    title?: string;

    /**
     * Modal description for accessibility
     */
    description?: string;
}
```

## Components

### AutomationChat

Full-page embeddable chat component.

**Props:**

- `config: AutomationChatConfig` - Chat configuration
- `className?: string` - Custom CSS class
- `header?: React.ReactNode` - Optional header component

### AutomationChatModal

Floating modal chat component.

**Props:**

- `config: AutomationChatModalConfig` - Chat configuration
- `position?: 'bottom-right' | 'bottom-left' | 'top-right' | 'top-left'` - Modal position

## Advanced Usage

### Custom Header

```tsx
<AutomationChat
    config={config}
    header={
        <div className="p-4 border-b">
            <h1 className="text-xl font-bold">Support Chat</h1>
            <p className="text-sm text-muted-foreground">We're here to help!</p>
        </div>
    }
/>
```

### Using the Provider Directly

```tsx
import {AutomationChatProvider, Thread} from '@bytechef/chat';

function CustomChat() {
    return (
        <AutomationChatProvider config={config}>
            <div className="my-custom-layout">
                <MyHeader />
                <Thread />
                <MyFooter />
            </div>
        </AutomationChatProvider>
    );
}
```

## Pictures in Replies

A picture in a reply appears as a picture only when it is served by ByteChef, which means the server of `webhookUrl`.
A picture from any other site, including the site that embeds the widget, appears as a link, because loading a picture
can send data from the conversation to that site. Images that people attach to a message appear as pictures.

## Styling

The SDK uses TailwindCSS and CSS variables for theming. Its JavaScript imports its own stylesheet, so a bundler that
handles CSS imports (Vite, webpack, Next.js) loads the styles with the components. If yours doesn't, import the
stylesheet once in your app:

```tsx
import '@bytechef/chat/style.css';
```

### Customizing Theme

Override CSS variables in your global CSS:

```css
:root {
    --primary: 221.2 83.2% 53.3%;
    --primary-foreground: 210 40% 98%;
    --background: 0 0% 100%;
    --foreground: 222.2 84% 4.9%;
    /* ... other variables */
}
```

## Hooks

### useSSE

Hook for Server-Sent Events connections.

```tsx
import {useSSE} from '@bytechef/chat';

const {data, error, connectionState, close} = useSSE(
    {
        url: '/api/stream',
        init: {method: 'POST', body: formData},
    },
    {
        eventHandlers: {
            stream: (data) => console.log('Stream:', data),
            result: (data) => console.log('Result:', data),
            error: (data) => console.error('Error:', data),
        },
    }
);
```

### useChatStore

Zustand store for chat state management.

```tsx
import {useChatStore} from '@bytechef/chat';

const {messages, reset} = useChatStore();
```

## API Reference

See the [TypeScript definitions](https://github.com/bytechefhq/bytechef/blob/master/sdks/frontend/automation/chat/library/src/types/index.ts) for complete API documentation.

## Examples

Check out the [test-app](https://github.com/bytechefhq/bytechef/tree/master/sdks/frontend/automation/chat/test-app) directory for complete working examples of both embedded and modal implementations.

## Browser Support

- Chrome/Edge (latest)
- Firefox (latest)
- Safari (latest)
- Mobile browsers (iOS Safari, Chrome Mobile)

## Requirements

- React 19.2+
- Modern browser with ES2020 support

## License

MIT

## Support

For issues and questions:

- [GitHub Issues](https://github.com/bytechefhq/bytechef/issues)
- [Documentation](https://docs.bytechef.io/platform/automation/build/hub/workflow-chats/chat-widget)
- Email: support@bytechef.io
