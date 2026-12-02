import CopyButton from '@/components/CopyButton/CopyButton';
import {A2aServer} from '@/shared/middleware/graphql';

interface A2aServerConnectUrlProps {
    description: string;
    label: string;
    url: string;
}

const A2aServerConnectUrl = ({description, label, url}: A2aServerConnectUrlProps) => (
    <fieldset className="space-y-2 border-0">
        <h3 className="font-semibold text-foreground">{label}</h3>

        <p className="text-sm text-muted-foreground">{description}</p>

        <div className="flex items-center gap-2 rounded-md border border-border bg-muted/30 px-3 py-2">
            <code className="flex-1 font-mono text-sm break-all text-foreground">{url}</code>

            <CopyButton aria-label={`Copy ${label}`} value={url} variant="ghost" />
        </div>
    </fieldset>
);

interface A2aServerConnectProps {
    a2aServer: A2aServer;
}

const A2aServerConnect = ({a2aServer}: A2aServerConnectProps) => {
    if (!a2aServer.secretKey) {
        return <p className="text-sm text-muted-foreground">This server has no URL yet.</p>;
    }

    const endpointUrl = `${window.location.origin}/api/automation/a2a/${a2aServer.secretKey}`;

    return (
        <div className="space-y-6">
            <A2aServerConnectUrl
                description="Point an A2A client at this URL to discover the agent and the skills it exposes."
                label="Agent Card URL"
                url={`${endpointUrl}/.well-known/agent-card.json`}
            />

            <A2aServerConnectUrl
                description="The JSON-RPC endpoint the client sends messages to."
                label="Endpoint URL"
                url={endpointUrl}
            />

            {a2aServer.authenticationRequired ? (
                <div className="space-y-2">
                    <A2aServerConnectUrl
                        description="Every request, including the agent card request, must send a workspace API key from this server's workspace and environment. Create one under Settings → API Keys and replace YOUR_API_KEY with it."
                        label="Authorization header"
                        url="Authorization: Bearer YOUR_API_KEY"
                    />

                    <p className="text-sm text-muted-foreground">
                        A client that also sends an X-ENVIRONMENT header must name this server&apos;s environment, or
                        the request is rejected.
                    </p>
                </div>
            ) : (
                <p className="text-sm text-muted-foreground">
                    This server does not require authentication, so the URLs can be used as is.
                </p>
            )}
        </div>
    );
};

export default A2aServerConnect;
