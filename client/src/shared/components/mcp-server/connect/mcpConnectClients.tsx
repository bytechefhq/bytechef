import {BotIcon, CodeXmlIcon} from 'lucide-react';
import {ComponentType} from 'react';

import AnthropicLogo from './client-logos/AnthropicLogo';
import CursorLogo from './client-logos/CursorLogo';
import McpLogo from './client-logos/McpLogo';
import OpenAiLogo from './client-logos/OpenAiLogo';
import {MCP_API_KEY_PLACEHOLDER, McpConnectAuthModeType} from './mcpConnectAuthMode';
import {buildCursorInstallUrl, buildVsCodeInstallUrl} from './mcpConnectDeepLinks';

export const CHATGPT_API_KEY_NOTICE =
    "ChatGPT can't send API keys. Ask your ByteChef administrator to enable the OAuth authorization server so ChatGPT can sign in.";

const BEARER_HEADER_VALUE = `Bearer ${MCP_API_KEY_PLACEHOLDER}`;

const BYTECHEF_SKILLS_REPOSITORY = 'bytechefhq/bytechef';

const BYTECHEF_SKILLS_PATH = 'claude-code-plugin/bytechef/skills';

const CLAUDE_CODE_PLUGIN_STEPS: McpConnectStepI[] = [
    {
        codeSnippet: `/plugin marketplace add ${BYTECHEF_SKILLS_REPOSITORY}`,
        description: 'In Claude Code, run this to add the marketplace that holds the ByteChef plugin.',
        title: 'Add the ByteChef plugin marketplace',
    },
    {
        codeSnippet: '/plugin install bytechef@bytechef',
        description:
            'Then run this to install the ByteChef skills. They teach Claude Code how to build, connect and publish workflows with these tools.',
        title: 'Install the ByteChef plugin',
    },
];

const CODEX_SKILLS_STEP: McpConnectStepI = {
    codeSnippet: [
        'rm -rf /tmp/bytechef-skills',
        `git clone --depth 1 --filter=blob:none --sparse https://github.com/${BYTECHEF_SKILLS_REPOSITORY} /tmp/bytechef-skills`,
        `git -C /tmp/bytechef-skills sparse-checkout set ${BYTECHEF_SKILLS_PATH}`,
        'mkdir -p ~/.codex/skills',
        `cp -R /tmp/bytechef-skills/${BYTECHEF_SKILLS_PATH}/. ~/.codex/skills/`,
    ].join('\n'),
    description:
        'Run this in your terminal to install the ByteChef skills. They teach Codex how to build, connect and publish workflows with these tools.',
    title: 'Install the ByteChef skills',
};

export interface McpConnectStepI {
    action?: {href: string; label: string};
    apiKeyNote?: string[];
    codeSnippet?: string;
    description?: string;
    path?: string[];
    title: string;
}

export interface McpConnectTabI {
    id: 'MANUAL' | 'ONE_CLICK';
    label: 'Manual' | 'One click';
    notice?: string;
    steps: McpConnectStepI[];
}

export interface McpConnectContextI {
    apiKeyAlternative?: string;
    apiKeySource: string;
    bytechefSkills?: boolean;
    mode: McpConnectAuthModeType;
    url: string;
}

export interface McpConnectClientI {
    docsUrl: string;
    getTabs: (context: McpConnectContextI) => McpConnectTabI[];
    id: string;
    logo: ComponentType<{className?: string}>;
    subtitle?: string;
    title: string;
}

const oneClickTab = (steps: McpConnectStepI[]): McpConnectTabI => ({id: 'ONE_CLICK', label: 'One click', steps});

const manualTab = (steps: McpConnectStepI[]): McpConnectTabI => ({id: 'MANUAL', label: 'Manual', steps});

const describeApiKey = ({apiKeyAlternative, apiKeySource}: McpConnectContextI) =>
    apiKeyAlternative ? `${apiKeySource} or ${apiKeyAlternative}` : apiKeySource;

const replaceApiKeyText = ({apiKeyAlternative, apiKeySource}: McpConnectContextI): string[] =>
    apiKeyAlternative
        ? [`Replace ${MCP_API_KEY_PLACEHOLDER} with ${apiKeySource}`, `or ${apiKeyAlternative}.`]
        : [`Replace ${MCP_API_KEY_PLACEHOLDER} with ${apiKeySource}.`];

const toJson = (value: unknown) => JSON.stringify(value, null, 2);

const getClaudeTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {mode, url} = context;

    const addConnectorStep: McpConnectStepI = {
        codeSnippet: url,
        description:
            'Name it ByteChef and paste the server URL. On Team and Enterprise plans, an Owner adds it under Organization settings → Connectors.',
        path: ['Customize', 'Connectors', 'Add custom connector'],
        title: 'Add a custom connector',
    };

    if (mode === 'URL_ONLY') {
        return [
            oneClickTab([
                addConnectorStep,
                {
                    description: 'Choose No sign-in and save. ByteChef tools are now available in your chats.',
                    title: 'Connect',
                },
            ]),
        ];
    }

    const manual = manualTab([
        addConnectorStep,
        {
            apiKeyNote: replaceApiKeyText(context),
            codeSnippet: BEARER_HEADER_VALUE,
            description:
                'Choose No sign-in, then under Request headers add the name authorization with the value below. Request headers are in beta and may not be available to your organization yet.',
            title: 'Add the API key header',
        },
        {
            apiKeyNote: replaceApiKeyText(context),
            codeSnippet: toJson({
                mcpServers: {
                    bytechef: {
                        args: ['-y', 'mcp-remote', url, '--header', `Authorization: ${BEARER_HEADER_VALUE}`],
                        command: 'npx',
                    },
                },
            }),
            description:
                'If request headers are not available, paste this into claude_desktop_config.json, then quit and restart Claude.',
            path: ['Settings', 'Developer', 'Edit Config'],
            title: 'Or use Claude Desktop',
        },
    ]);

    if (mode === 'API_KEY') {
        return [manual];
    }

    return [
        oneClickTab([
            addConnectorStep,
            {
                description: 'Choose Sign in now, then approve access when ByteChef opens in your browser.',
                title: 'Sign in',
            },
        ]),
        manual,
    ];
};

const getClaudeCodeTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {bytechefSkills, mode, url} = context;

    const addCommand = `claude mcp add --transport http bytechef ${url}`;

    const pluginSteps = bytechefSkills ? CLAUDE_CODE_PLUGIN_STEPS : [];

    if (mode === 'URL_ONLY') {
        return [
            oneClickTab([
                {codeSnippet: addCommand, description: 'Run this in your terminal.', title: 'Add the server'},
                ...pluginSteps,
            ]),
        ];
    }

    const manual = manualTab([
        {
            apiKeyNote: replaceApiKeyText(context),
            codeSnippet: `${addCommand} --header "Authorization: ${BEARER_HEADER_VALUE}"`,
            description: 'Run this in your terminal.',
            title: 'Add the server with your API key',
        },
        {
            apiKeyNote: replaceApiKeyText(context),
            codeSnippet: toJson({
                mcpServers: {bytechef: {headers: {Authorization: BEARER_HEADER_VALUE}, type: 'http', url}},
            }),
            description: 'Or share it with your team: add this to .mcp.json in your project.',
            title: 'Or add it to .mcp.json',
        },
        ...pluginSteps,
    ]);

    if (mode === 'API_KEY') {
        return [manual];
    }

    return [
        oneClickTab([
            {codeSnippet: addCommand, description: 'Run this in your terminal.', title: 'Add the server'},
            ...pluginSteps,
            {
                description: 'In Claude Code, run /mcp, select bytechef and choose Authenticate to sign in.',
                title: 'Sign in',
            },
        ]),
        manual,
    ];
};

const getCursorTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {mode, url} = context;

    const apiKeyHeader = mode === 'API_KEY';

    const oneClickDescriptions: Record<McpConnectAuthModeType, string> = {
        API_KEY: `Opens Cursor and adds the ByteChef server. Then open ~/.cursor/mcp.json and replace ${MCP_API_KEY_PLACEHOLDER} with ${describeApiKey(context)}.`,
        API_KEY_OR_OAUTH:
            'Opens Cursor and adds the ByteChef server. Cursor asks you to sign in to ByteChef when it connects.',
        URL_ONLY: 'Opens Cursor and adds the ByteChef server.',
    };

    const withHeaders = mode !== 'URL_ONLY';

    return [
        oneClickTab([
            {
                action: {href: buildCursorInstallUrl({apiKeyHeader, url}), label: 'Add to Cursor'},
                description: oneClickDescriptions[mode],
                title: 'Install in Cursor',
            },
            {
                description:
                    'Cursor loads the new server only after a reload. The server then shows up under Cursor Settings → Tools & MCPs.',
                path: ['Command Palette', 'Developer: Reload Window'],
                title: 'Reload Cursor',
            },
        ]),
        manualTab([
            {
                apiKeyNote: withHeaders ? replaceApiKeyText(context) : undefined,
                codeSnippet: toJson({
                    mcpServers: {
                        bytechef: withHeaders ? {headers: {Authorization: BEARER_HEADER_VALUE}, url} : {url},
                    },
                }),
                description: 'Paste this into ~/.cursor/mcp.json (or .cursor/mcp.json in a project) and save.',
                title: 'Add to mcp.json',
            },
        ]),
    ];
};

const getVsCodeTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {mode, url} = context;

    const oneClickDescriptions: Record<McpConnectAuthModeType, string> = {
        API_KEY: `Opens VS Code and adds the ByteChef server. VS Code asks for ${describeApiKey(context)} the first time the server starts.`,
        API_KEY_OR_OAUTH:
            'Opens VS Code and adds the ByteChef server. VS Code asks you to sign in to ByteChef when the server starts.',
        URL_ONLY: 'Opens VS Code and adds the ByteChef server.',
    };

    const withHeaders = mode !== 'URL_ONLY';

    return [
        oneClickTab([
            {
                action: {href: buildVsCodeInstallUrl({apiKeyHeader: mode === 'API_KEY', url}), label: 'Add to VS Code'},
                description: oneClickDescriptions[mode],
                title: 'Install in VS Code',
            },
        ]),
        manualTab([
            {
                codeSnippet: toJson(
                    withHeaders
                        ? {
                              inputs: [
                                  {
                                      description: 'ByteChef API key',
                                      id: 'bytechef-api-key',
                                      password: true,
                                      type: 'promptString',
                                  },
                              ],
                              servers: {
                                  bytechef: {
                                      headers: {Authorization: 'Bearer ${input:bytechef-api-key}'},
                                      type: 'http',
                                      url,
                                  },
                              },
                          }
                        : {servers: {bytechef: {type: 'http', url}}}
                ),
                description: withHeaders
                    ? `Paste this into .vscode/mcp.json in your workspace, or run MCP: Open User Configuration to add it everywhere. VS Code asks for ${describeApiKey(context)} when the server starts.`
                    : 'Paste this into .vscode/mcp.json in your workspace, or run MCP: Open User Configuration to add it everywhere.',
                title: 'Add to mcp.json',
            },
        ]),
    ];
};

const getChatGptTabs = ({mode, url}: McpConnectContextI): McpConnectTabI[] => {
    if (mode === 'API_KEY') {
        return [{...oneClickTab([]), notice: CHATGPT_API_KEY_NOTICE}];
    }

    const addServerStep: McpConnectStepI = {
        codeSnippet: url,
        description:
            mode === 'URL_ONLY'
                ? 'Name it ByteChef, paste the server URL and choose No authentication.'
                : 'Name it ByteChef, paste the server URL and choose OAuth.',
        path: ['Plugins', '+', 'Add custom MCP server'],
        title: 'Add a custom MCP server',
    };

    if (mode === 'URL_ONLY') {
        return [oneClickTab([addServerStep])];
    }

    return [
        oneClickTab([
            addServerStep,
            {description: 'Approve access when ByteChef opens in your browser to sign in.', title: 'Sign in'},
        ]),
    ];
};

const getCodexCliTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {bytechefSkills, mode, url} = context;

    const skillsSteps = bytechefSkills ? [CODEX_SKILLS_STEP] : [];

    const addStep: McpConnectStepI = {
        codeSnippet: `codex mcp add bytechef --url ${url}`,
        description: 'Run this in your terminal.',
        title: 'Add the server',
    };

    if (mode === 'URL_ONLY') {
        return [oneClickTab([addStep, ...skillsSteps])];
    }

    const manual = manualTab([
        {
            codeSnippet: `[mcp_servers.bytechef]\nurl = "${url}"\nbearer_token_env_var = "BYTECHEF_API_KEY"`,
            description: 'Paste this into ~/.codex/config.toml.',
            title: 'Add to config.toml',
        },
        {
            apiKeyNote: replaceApiKeyText(context),
            codeSnippet: `export BYTECHEF_API_KEY=${MCP_API_KEY_PLACEHOLDER}`,
            description: 'Set BYTECHEF_API_KEY before starting Codex.',
            title: 'Set your API key',
        },
        ...skillsSteps,
    ]);

    if (mode === 'API_KEY') {
        return [manual];
    }

    return [
        oneClickTab([
            addStep,
            ...skillsSteps,
            {
                codeSnippet: 'codex mcp login bytechef',
                description: 'Run this to sign in to ByteChef.',
                title: 'Sign in',
            },
        ]),
        manual,
    ];
};

const getDevinDesktopTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {mode, url} = context;

    const apiKeyHeader = mode !== 'URL_ONLY';

    return [
        manualTab([
            {
                apiKeyNote: apiKeyHeader ? replaceApiKeyText(context) : undefined,
                codeSnippet: toJson({
                    mcpServers: {
                        bytechef: apiKeyHeader
                            ? {headers: {Authorization: BEARER_HEADER_VALUE}, serverUrl: url}
                            : {serverUrl: url},
                    },
                }),
                description: 'Add a custom server, paste this configuration and save.',
                path: ['Agents', 'Customize', 'MCPs'],
                title: 'Add a custom server',
            },
        ]),
    ];
};

const getAnyMcpClientTabs = (context: McpConnectContextI): McpConnectTabI[] => {
    const {mode, url} = context;

    const descriptions: Record<McpConnectAuthModeType, string> = {
        API_KEY: `This URL requires ${describeApiKey(context)}, sent with every request as an Authorization: Bearer header.`,
        API_KEY_OR_OAUTH: `Sign in with a ByteChef account if your client supports MCP OAuth, or send ${describeApiKey(context)} with every request as an Authorization: Bearer header.`,
        URL_ONLY: 'This server does not require authentication, so the URL can be used as is.',
    };

    return [manualTab([{codeSnippet: url, description: descriptions[mode], title: 'Server URL'}])];
};

export const MCP_CONNECT_CLIENTS: McpConnectClientI[] = [
    {
        docsUrl: 'https://claude.com/docs/connectors/custom/add-unlisted',
        getTabs: getClaudeTabs,
        id: 'claude',
        logo: AnthropicLogo,
        title: 'Claude',
    },
    {
        docsUrl: 'https://code.claude.com/docs/en/mcp',
        getTabs: getClaudeCodeTabs,
        id: 'claude-code',
        logo: AnthropicLogo,
        title: 'Claude Code',
    },
    {
        docsUrl: 'https://cursor.com/docs/context/mcp',
        getTabs: getCursorTabs,
        id: 'cursor',
        logo: CursorLogo,
        title: 'Cursor',
    },
    {
        docsUrl: 'https://code.visualstudio.com/docs/copilot/reference/mcp-configuration',
        getTabs: getVsCodeTabs,
        id: 'vs-code',
        logo: CodeXmlIcon,
        title: 'VS Code',
    },
    {
        docsUrl: 'https://developers.openai.com/apps-sdk/deploy/connect-chatgpt',
        getTabs: getChatGptTabs,
        id: 'chatgpt',
        logo: OpenAiLogo,
        title: 'ChatGPT',
    },
    {
        docsUrl: 'https://developers.openai.com/codex/mcp',
        getTabs: getCodexCliTabs,
        id: 'codex-cli',
        logo: OpenAiLogo,
        title: 'Codex CLI',
    },
    {
        docsUrl: 'https://docs.devin.ai/desktop/cascade/mcp',
        getTabs: getDevinDesktopTabs,
        id: 'devin-desktop',
        logo: BotIcon,
        subtitle: 'Formerly Windsurf',
        title: 'Devin Desktop',
    },
    {
        docsUrl: 'https://modelcontextprotocol.io/clients',
        getTabs: getAnyMcpClientTabs,
        id: 'any-mcp-client',
        logo: McpLogo,
        title: 'Any MCP client',
    },
];
