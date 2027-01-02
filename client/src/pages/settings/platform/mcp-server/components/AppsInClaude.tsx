import McpServerConfigurationCode from '@/shared/components/mcp-server/McpServerConfigurationCode';

interface AppsInClaudeProps {
    mcpServerUrl: string;
}

const HEADING_ID = 'mcp-server-apps-in-claude';

const AppsInClaude = ({mcpServerUrl}: AppsInClaudeProps) => (
    <section aria-labelledby={HEADING_ID} className="space-y-3">
        <h2 className="font-semibold text-foreground" id={HEADING_ID}>
            See in-app apps inside Claude
        </h2>

        <p className="text-sm text-muted-foreground">
            Add this address to Claude as a second connector, beside the one above, and sign in. Then ask Claude to open
            an app: its draft appears in the chat with sample data, and it follows each change.
        </p>

        <McpServerConfigurationCode codeSnippet={`${mcpServerUrl}/apps`} sensitive={false} />
    </section>
);

export default AppsInClaude;
