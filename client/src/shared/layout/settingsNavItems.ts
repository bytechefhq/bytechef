import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {
    AGENTS_SETTINGS_PATH,
    AGENT_RULES_SETTINGS_PATH,
    AI_HUB_SETTINGS_PATH,
    AI_PROVIDERS_SETTINGS_PATH,
    AI_SKILLS_SETTINGS_PATH,
    BILLING_SETTINGS_PATH,
    EMBEDDED_MEMORIES_SETTINGS_PATH,
    ORGANIZATION_SETTINGS_PATH,
    WEB_SEARCH_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';

import {SettingsNavItemI} from './Settings';

const AUTOMATION_SETTINGS_PATH = '/automation/settings';

const EMBEDDED_SETTINGS_PATH = '/embedded/settings';

const automationSectionNavItems: SettingsNavItemI[] = [
    {
        title: 'Current Workspace',
    },
    {
        href: `${AUTOMATION_SETTINGS_PATH}/workspace-users`,
        title: 'Users',
    },
    {
        href: `${AUTOMATION_SETTINGS_PATH}/git-configuration`,
        title: 'Git Configuration',
    },
    {
        href: `${AUTOMATION_SETTINGS_PATH}/workspace-api-keys`,
        title: 'API Keys',
    },
    {
        badge: 'Beta',
        items: [
            {
                badge: 'Beta',
                href: AGENTS_SETTINGS_PATH,
                title: 'Agents',
            },
            {
                badge: 'Beta',
                href: AI_HUB_SETTINGS_PATH,
                title: 'Hub',
            },
        ],
        title: 'AI',
    },
];

const embeddedSectionNavItems: SettingsNavItemI[] = [
    {
        href: `${EMBEDDED_SETTINGS_PATH}/members`,
        title: 'Members',
    },
    {
        href: `${EMBEDDED_SETTINGS_PATH}/signing-keys`,
        title: 'Signing Keys',
    },
    {
        href: `${EMBEDDED_SETTINGS_PATH}/api-keys`,
        title: 'API Keys',
    },
    {
        href: `${EMBEDDED_SETTINGS_PATH}/trigger-events`,
        title: 'Trigger Events',
    },
    {
        items: [
            {
                href: EMBEDDED_MEMORIES_SETTINGS_PATH,
                title: 'Memories',
            },
        ],
        title: 'AI',
    },
    {
        badge: 'Beta',
        href: `${EMBEDDED_SETTINGS_PATH}/trusted-logins`,
        title: 'Trusted Logins',
    },
];

const organizationNavItems: SettingsNavItemI[] = [
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/users`,
        title: 'Users',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/global-custom-roles`,
        title: 'Roles',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/connections`,
        title: 'Connections',
    },
    {
        href: BILLING_SETTINGS_PATH,
        title: 'Billing',
    },
    {
        items: [
            {
                href: AI_PROVIDERS_SETTINGS_PATH,
                title: 'Providers',
            },
            {
                href: WEB_SEARCH_SETTINGS_PATH,
                title: 'Web Search',
            },
            {
                href: AI_SKILLS_SETTINGS_PATH,
                title: 'Skills',
            },
            {
                badge: 'Beta',
                href: AGENT_RULES_SETTINGS_PATH,
                title: 'Agents',
            },
        ],
        title: 'AI',
    },
    {
        badge: 'Beta',
        href: `${ORGANIZATION_SETTINGS_PATH}/mcp-server`,
        title: 'MCP Server',
    },
    {
        badge: 'Beta',
        href: `${ORGANIZATION_SETTINGS_PATH}/components`,
        title: 'Components',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/notifications`,
        title: 'Notifications',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/identity-providers`,
        title: 'Identity Providers',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/registered-clients`,
        title: 'OAuth2 Clients',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/admin-api-keys`,
        title: 'Admin API Keys',
    },
    {
        href: `${ORGANIZATION_SETTINGS_PATH}/audit-events`,
        title: 'Audit Events',
    },
];

export function getSettingsNavItems(mode: PlatformType): SettingsNavItemI[] {
    if (mode === PlatformType.EMBEDDED) {
        return [...embeddedSectionNavItems, {title: 'Organization'}, ...organizationNavItems];
    }

    return [
        ...automationSectionNavItems,
        {title: 'Organization'},
        {
            href: `${AUTOMATION_SETTINGS_PATH}/workspaces`,
            title: 'Workspaces',
        },
        ...organizationNavItems,
    ];
}
