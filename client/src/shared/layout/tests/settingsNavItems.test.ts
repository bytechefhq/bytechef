import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {describe, expect, it} from 'vitest';

import {SettingsNavItemI} from '../Settings';
import {getSettingsNavItems} from '../settingsNavItems';

const flattenHrefs = (navItems: SettingsNavItemI[]): string[] =>
    navItems.flatMap((navItem) => (navItem.items ? flattenHrefs(navItem.items) : navItem.href ? [navItem.href] : []));

const findAiGroup = (navItems: SettingsNavItemI[]) => navItems.find((navItem) => navItem.title === 'AI');

const splitAtOrganization = (navItems: SettingsNavItemI[]) => {
    const organizationIndex = navItems.findIndex((navItem) => navItem.title === 'Organization');

    return {organization: navItems.slice(organizationIndex), section: navItems.slice(0, organizationIndex)};
};

describe('getSettingsNavItems', () => {
    it.each([
        ['/settings/components', 'Components'],
        ['/settings/mcp-server', 'MCP Server'],
    ])('marks the Organization page %s as beta in both modes', (href, title) => {
        [PlatformType.AUTOMATION, PlatformType.EMBEDDED].forEach((mode) => {
            const betaNavItem = getSettingsNavItems(mode).find((navItem) => navItem.href === href);

            expect(betaNavItem).toMatchObject({badge: 'Beta', title});
        });
    });

    it('lists Agents in the AI groups of the Automation current workspace and of the Organization', () => {
        const {organization, section} = splitAtOrganization(getSettingsNavItems(PlatformType.AUTOMATION));

        expect(findAiGroup(section)?.items).toEqual([
            {badge: 'Beta', href: '/automation/settings/ai/agents', title: 'Agents'},
            {badge: 'Beta', href: '/automation/settings/ai/hub', title: 'Hub'},
        ]);
        expect(findAiGroup(organization)?.items?.map((item) => item.title)).toEqual([
            'Providers',
            'Web Search',
            'Skills',
            'Agents',
        ]);
    });

    it('marks the AI group of the Automation current workspace as beta', () => {
        const {section} = splitAtOrganization(getSettingsNavItems(PlatformType.AUTOMATION));

        expect(findAiGroup(section)).toMatchObject({badge: 'Beta', title: 'AI'});
    });

    it('marks the Organization Agents page as beta in both modes', () => {
        [PlatformType.AUTOMATION, PlatformType.EMBEDDED].forEach((mode) => {
            const {organization} = splitAtOrganization(getSettingsNavItems(mode));

            const agentsNavItem = findAiGroup(organization)?.items?.find((item) => item.title === 'Agents');

            expect(agentsNavItem).toMatchObject({badge: 'Beta', href: '/settings/ai/rules'});
        });
    });

    it('lists the Embedded Memories page in Embedded, and not the Automation one', () => {
        const hrefs = flattenHrefs(getSettingsNavItems(PlatformType.EMBEDDED));

        expect(hrefs).toContain('/embedded/settings/ai/memories');
        expect(hrefs).not.toContain('/automation/settings/ai/agents');
    });

    it('lists the Embedded Memories page under an AI group of the Embedded section', () => {
        const {organization, section} = splitAtOrganization(getSettingsNavItems(PlatformType.EMBEDDED));

        expect(findAiGroup(section)?.items).toEqual([{href: '/embedded/settings/ai/memories', title: 'Memories'}]);
        expect(findAiGroup(organization)?.items?.map((item) => item.title)).toEqual([
            'Providers',
            'Web Search',
            'Skills',
            'Agents',
        ]);
    });

    it('lists no AI Hub group in Automation', () => {
        const navItems = getSettingsNavItems(PlatformType.AUTOMATION);

        expect(navItems.find((navItem) => navItem.title === 'AI Hub')).toBeUndefined();
    });

    it('lists no Embedded Memories page in Automation', () => {
        const hrefs = flattenHrefs(getSettingsNavItems(PlatformType.AUTOMATION));

        expect(hrefs).not.toContain('/embedded/settings/ai/memories');
    });

    it('lists the Embedded section pages first', () => {
        const hrefs = flattenHrefs(getSettingsNavItems(PlatformType.EMBEDDED));

        expect(hrefs.slice(0, 6)).toEqual([
            '/embedded/settings/signing-keys',
            '/embedded/settings/api-keys',
            '/embedded/settings/variables',
            '/embedded/settings/trigger-events',
            '/embedded/settings/ai/memories',
            '/embedded/settings/trusted-logins',
        ]);
    });

    it('lists the Variables page of each section after its API Keys page', () => {
        const automationHrefs = flattenHrefs(getSettingsNavItems(PlatformType.AUTOMATION));
        const embeddedHrefs = flattenHrefs(getSettingsNavItems(PlatformType.EMBEDDED));

        expect(automationHrefs.indexOf('/automation/settings/variables')).toBe(
            automationHrefs.indexOf('/automation/settings/workspace-api-keys') + 1
        );
        expect(embeddedHrefs.indexOf('/embedded/settings/variables')).toBe(
            embeddedHrefs.indexOf('/embedded/settings/api-keys') + 1
        );
    });

    it.each([
        [PlatformType.AUTOMATION, '/automation/settings/variables'],
        [PlatformType.EMBEDDED, '/embedded/settings/variables'],
    ])('marks the Variables page of section %s as Beta', (mode, href) => {
        const variablesNavItem = getSettingsNavItems(mode).find((navItem) => navItem.href === href);

        expect(variablesNavItem).toMatchObject({badge: 'Beta', title: 'Variables'});
    });

    it('links every Organization page under /settings in both modes', () => {
        for (const mode of [PlatformType.AUTOMATION, PlatformType.EMBEDDED]) {
            const navItems = getSettingsNavItems(mode);

            const organizationIndex = navItems.findIndex((navItem) => navItem.title === 'Organization');

            const organizationHrefs = flattenHrefs(navItems.slice(organizationIndex + 1)).filter(
                (href) => href !== '/automation/settings/workspaces'
            );

            expect(organizationHrefs).toContain('/settings/users');
            expect(organizationHrefs.every((href) => href.startsWith('/settings/'))).toBe(true);
        }
    });
});
