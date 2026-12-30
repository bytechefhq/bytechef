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

    /**
     * Optional base URL of a ByteChef browser-voice webhook. When set, the widget renders a mic button.
     * Clicking the mic opens a WebSocket to <voiceWebhookUrl>/wss after minting a session token at
     * POST <voiceWebhookUrl>/voice-session-token.
     *
     * The URL points at a workflow with a browser/v1/voiceSession trigger. See the voice quickstart
     * docs for setup: docs/voice/quickstart.md
     */
    voiceWebhookUrl?: string;
}

type Suggestion = {
    title: string;
    label: string;
    prompt: string;
};
```

### Voice support

Voice requires a modern browser (Chrome 66+, Firefox 76+, Safari 14.1+) and a secure context (HTTPS or
localhost). The widget gates the mic button automatically — on unsupported browsers no mic appears, no
silent failure at click time.

The widget supports two independent voice setups, and `AutomationChatProvider` wires both from the same
`AutomationChatConfig`:

- **`voiceWebhookUrl`** — a separate voice trigger next to your text `webhookUrl`'s chat trigger. Set it to
  add a mic button alongside the regular chat thread; clicking it opens a voice session against
  `voiceWebhookUrl` while typed messages keep going to `webhookUrl` as usual.
- **`voiceMode: true`** — the workflow behind `webhookUrl` itself has a `browser/v1/voiceSession` trigger
  (no separate voice webhook). Set this when the whole widget IS the voice experience — it renders
  `VoiceModeLayout`'s full-screen voice UI instead of the text thread, minting tokens against `webhookUrl`.

If you embed the widget inside an `<iframe>`, the iframe MUST grant microphone access via the `allow`
attribute or `getUserMedia` is silently denied by the browser:

```html
<iframe src="https://your-site.com/chat-widget" allow="microphone"></iframe>
```

The voice session is bound to the workflow's webhook — the widget hits
`POST <voiceWebhookUrl>/voice-session-token` to mint a single-use token, then opens
`WSS <voiceWebhookUrl>/wss?sessionToken=…`. The token TTL is 60 seconds; on expiry or replay the server
closes the WebSocket with a `POLICY_VIOLATION` and the widget shows the error.

If the connection drops unexpectedly, the widget reconnects automatically: it mints a fresh session token
(a new `POST .../voice-session-token`) and re-opens the socket with `resumeSessionId` set to the
server-assigned `sessionId` from the original `connected` frame, so the workflow splices the new connection
back onto the same in-flight session. Reconnects back off (1s, 2s, 4s, …) and give up after a few attempts,
surfacing a single terminal error. Either a successful reconnect or a graceful end is reported to the host
app as a `session_end` event carrying a `reason` (e.g. `silence_timeout`, `session_limit`, `client_closed`).

The target workflow's trigger is `browser/v1/voiceSession`, with the voice agent and any tools it can call
declared as cluster elements — the voice agent under `clusterElements.voiceAgent`, tools as a **sibling**
list under `clusterElements.tools` (not nested inside the voice agent):

```json
{
    "triggers": [
        {
            "name": "trigger_1",
            "type": "browser/v1/voiceSession",
            "parameters": {"sampleRate": 16000, "silenceTimeoutSeconds": 120},
            "clusterElements": {
                "voiceAgent": {
                    "name": "voiceAgent_1",
                    "type": "deepgram/v1/voiceAgent",
                    "parameters": {"prompt": "…", "greeting": "…"}
                },
                "tools": [{"name": "getOrder_1", "type": "shopify/v1/getOrder", "parameters": {}}]
            }
        }
    ]
}
```

If you need to detect voice support before mounting the widget (e.g. to render a different UI on
unsupported browsers), import the helper:

```tsx
import {checkVoiceSupport} from '@bytechef/chat';

const voiceReason = checkVoiceSupport();
// null = voice works
// string = human-readable reason voice does not work in this browser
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
