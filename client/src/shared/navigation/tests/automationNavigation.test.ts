import {filterAutomationNavigation} from '@/shared/navigation/automationNavigation';
import {EditionType} from '@/shared/stores/useApplicationInfoStore';
import {describe, expect, it} from 'vitest';

const baseFilter = {
    aiHubEnabled: true,
    assetFileEnabled: true,
    currentEnvironmentId: 0,
    edition: EditionType.EE,
    gettingStartedVisible: false,
    knowledgeBaseEnabled: false,
    redesignedListsEnabled: false,
};

describe('filterAutomationNavigation', () => {
    it('puts Getting Started first when it is visible', () => {
        const navigation = filterAutomationNavigation({...baseFilter, gettingStartedVisible: true});

        expect(navigation[0]).toMatchObject({href: '/automation/getting-started', name: 'Getting Started'});
        expect(navigation[1].href).toBe('/automation/ai-hub');
    });

    it('puts the AI Hub entry first on the EE edition with the AI Hub enabled', () => {
        const navigation = filterAutomationNavigation(baseFilter);

        expect(navigation[0]).toMatchObject({href: '/automation/ai-hub', name: 'AI Hub'});
        expect(navigation[1].href).toBe('/automation/projects');
    });

    it('marks the AI Hub and API Collections entries as beta', () => {
        const navigation = filterAutomationNavigation(baseFilter);

        expect(navigation.find((navItem) => navItem.href === '/automation/ai-hub')?.badge).toBe('Beta');
        expect(navigation.find((navItem) => navItem.href === '/automation/api-platform')?.badge).toBe('Beta');
        expect(navigation.find((navItem) => navItem.href === '/automation/asset-files')?.badge).toBe('Beta');
        expect(navigation.find((navItem) => navItem.href === '/automation/projects')?.badge).toBeUndefined();
    });

    it('drops the AI Hub entry when the AI Hub is disabled', () => {
        const navigation = filterAutomationNavigation({...baseFilter, aiHubEnabled: false});

        expect(navigation.map((navItem) => navItem.href)).not.toContain('/automation/ai-hub');
    });

    it('drops the AI Hub entry on the CE edition and keeps Projects first', () => {
        const navigation = filterAutomationNavigation({...baseFilter, edition: EditionType.CE});

        expect(navigation.map((navItem) => navItem.href)).not.toContain('/automation/ai-hub');
        expect(navigation[0].href).toBe('/automation/projects');
    });

    it('drops the AI Hub entry while the edition is not loaded yet', () => {
        const navigation = filterAutomationNavigation({...baseFilter, edition: undefined});

        expect(navigation.map((navItem) => navItem.href)).not.toContain('/automation/ai-hub');
    });

    it('drops the Project Deployments entry in the development environment', () => {
        const hrefs = (currentEnvironmentId: number) =>
            filterAutomationNavigation({...baseFilter, currentEnvironmentId}).map((navItem) => navItem.href);

        expect(hrefs(0)).not.toContain('/automation/deployments');
        expect(hrefs(2)).toContain('/automation/deployments');
    });

    it('opens the redesigned Projects, Deployments and Connections pages when they are enabled', () => {
        const hrefs = (currentEnvironmentId: number) =>
            filterAutomationNavigation({...baseFilter, currentEnvironmentId, redesignedListsEnabled: true}).map(
                (navItem) => navItem.href
            );

        expect(hrefs(0)).toEqual(expect.arrayContaining(['/automation/projects2', '/automation/connections2']));
        expect(hrefs(0)).not.toContain('/automation/project-deployments2');
        expect(hrefs(2)).toEqual(
            expect.arrayContaining(['/automation/project-deployments2', '/automation/connections2'])
        );
        expect(hrefs(0)).not.toContain('/automation/projects');
        expect(hrefs(2)).not.toContain('/automation/deployments');
        expect(hrefs(2)).not.toContain('/automation/connections');
    });

    it('opens the redesigned MCP and A2A Servers pages in their Servers group when they are enabled', () => {
        const navigation = filterAutomationNavigation({...baseFilter, redesignedListsEnabled: true});

        const serverNavItems = navigation.filter((navItem) => navItem.group?.name === 'Servers');

        expect(serverNavItems.map((navItem) => navItem.href)).toEqual([
            '/automation/mcp-servers2',
            '/automation/a2a-servers2',
        ]);
    });

    it('opens the redesigned API Collections page from the API Platform entry when it is enabled', () => {
        const hrefs = filterAutomationNavigation({...baseFilter, redesignedListsEnabled: true}).map(
            (navItem) => navItem.href
        );

        expect(hrefs).toContain('/automation/api-platform/api-collections2');
        expect(hrefs).not.toContain('/automation/api-platform');
    });

    it('shows the Files entry while asset files are enabled', () => {
        const hrefs = filterAutomationNavigation(baseFilter).map((navItem) => navItem.href);

        expect(hrefs).toContain('/automation/asset-files');
    });

    it('drops the Files entry when asset files are disabled', () => {
        const hrefs = filterAutomationNavigation({...baseFilter, assetFileEnabled: false}).map(
            (navItem) => navItem.href
        );

        expect(hrefs).not.toContain('/automation/asset-files');
    });

    it('opens the redesigned Data Tables page when it is enabled', () => {
        const hrefs = filterAutomationNavigation({...baseFilter, redesignedListsEnabled: true}).map(
            (navItem) => navItem.href
        );

        expect(hrefs).toContain('/automation/datatables2');
        expect(hrefs).not.toContain('/automation/datatables');
    });

    it('opens the redesigned Files page when it is enabled, and still drops it when asset files are disabled', () => {
        const hrefs = filterAutomationNavigation({...baseFilter, redesignedListsEnabled: true}).map(
            (navItem) => navItem.href
        );

        expect(hrefs).toContain('/automation/asset-files2');
        expect(hrefs).not.toContain('/automation/asset-files');

        const disabledHrefs = filterAutomationNavigation({
            ...baseFilter,
            assetFileEnabled: false,
            redesignedListsEnabled: true,
        }).map((navItem) => navItem.href);

        expect(disabledHrefs).not.toContain('/automation/asset-files2');
    });

    it('opens the redesigned Knowledge Bases page when it is enabled', () => {
        const hrefs = filterAutomationNavigation({
            ...baseFilter,
            knowledgeBaseEnabled: true,
            redesignedListsEnabled: true,
        }).map((navItem) => navItem.href);

        expect(hrefs).toContain('/automation/knowledge-bases2');
        expect(hrefs).not.toContain('/automation/knowledge-bases');
    });

    it('keeps the current pages while the redesigned ones are disabled', () => {
        const hrefs = filterAutomationNavigation({...baseFilter, currentEnvironmentId: 2}).map(
            (navItem) => navItem.href
        );

        expect(hrefs).toEqual(expect.arrayContaining(['/automation/deployments', '/automation/connections']));
        expect(hrefs).not.toContain('/automation/connections2');
    });

    it('shows the Chats entry only on the CE edition', () => {
        const hrefs = (edition: EditionType | undefined, aiHubEnabled: boolean) =>
            filterAutomationNavigation({...baseFilter, aiHubEnabled, edition}).map((navItem) => navItem.href);

        expect(hrefs(EditionType.CE, false)).toContain('/automation/chats');
        expect(hrefs(EditionType.EE, true)).not.toContain('/automation/chats');
        expect(hrefs(EditionType.EE, false)).not.toContain('/automation/chats');
        expect(hrefs(undefined, false)).not.toContain('/automation/chats');
    });

    it('shows the Apps entry only on the EE edition', () => {
        const hrefs = (edition: EditionType | undefined) =>
            filterAutomationNavigation({...baseFilter, edition}).map((navItem) => navItem.href);

        expect(hrefs(EditionType.EE)).toContain('/automation/apps');
        expect(hrefs(EditionType.CE)).not.toContain('/automation/apps');
        expect(hrefs(undefined)).not.toContain('/automation/apps');
    });

    it('shows the API Collections entry only on the EE edition', () => {
        const hrefs = (edition: EditionType | undefined) =>
            filterAutomationNavigation({...baseFilter, edition}).map((navItem) => navItem.href);

        expect(hrefs(EditionType.EE)).toContain('/automation/api-platform');
        expect(hrefs(EditionType.CE)).not.toContain('/automation/api-platform');
        expect(hrefs(undefined)).not.toContain('/automation/api-platform');
    });
});
