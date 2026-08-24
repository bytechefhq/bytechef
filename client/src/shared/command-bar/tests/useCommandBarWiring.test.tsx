import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandBarWiring} from '@/shared/command-bar/useCommandBarWiring';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {act, fireEvent, renderHook} from '@testing-library/react';
import {FolderIcon, PlugIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {MemoryRouter, useNavigate} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

const automationNavigation: NavigationType[] = [{href: '/automation/projects', icon: FolderIcon, name: 'Projects'}];
const embeddedNavigation: NavigationType[] = [{href: '/embedded/integrations', icon: PlugIcon, name: 'Integrations'}];

function renderWiring(pathname: string, enabled = true) {
    const wrapper = ({children}: {children: ReactNode}) => (
        <MemoryRouter initialEntries={[pathname]}>{children}</MemoryRouter>
    );

    return renderHook(
        () => {
            useCommandBarWiring({automationNavigation, embeddedNavigation, enabled});

            return useNavigate();
        },
        {wrapper}
    );
}

function registeredCommandIds(): string[] {
    return useCommandSourceRegistry
        .getState()
        .sources.flatMap((source) =>
            source.getCommands({
                edition: undefined,
                isFeatureEnabled: () => true,
                knowledgeBaseEnabled: true,
                pathname: '/',
                platformMode: PlatformType.AUTOMATION,
            })
        )
        .map((command) => command.id);
}

describe('useCommandBarWiring', () => {
    beforeEach(() => {
        useCommandBarStore.getState().setOpen(false);
        useCommandIntentStore.getState().reset();
        useCommandSourceRegistry.getState().reset();
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    it('registers the Automation navigation and the built-in sources on an Automation page', () => {
        renderWiring('/automation/projects');

        expect(registeredCommandIds()).toContain('navigation./automation/projects');
        expect(registeredCommandIds()).not.toContain('navigation./embedded/integrations');
        expect(useCommandSourceRegistry.getState().sources.map((source) => source.id)).toEqual(
            expect.arrayContaining(['resource', 'create'])
        );
    });

    it('registers the Embedded navigation on an Embedded page', () => {
        renderWiring('/embedded/integrations');

        expect(registeredCommandIds()).toContain('navigation./embedded/integrations');
        expect(registeredCommandIds()).not.toContain('navigation./automation/projects');
    });

    it('uses the stored mode for navigation on a page outside both modes', () => {
        usePlatformTypeStore.setState({currentType: PlatformType.EMBEDDED});

        renderWiring('/settings/account');

        expect(registeredCommandIds()).toContain('navigation./embedded/integrations');
    });

    it('registers nothing and ignores the shortcut while disabled', () => {
        renderWiring('/automation/projects', false);

        fireEvent.keyDown(document, {key: 'k', metaKey: true});

        expect(registeredCommandIds()).toEqual([]);
        expect(useCommandBarStore.getState().open).toBe(false);
    });

    it('opens the palette on Cmd+K and on Ctrl+K', () => {
        renderWiring('/automation/projects');

        fireEvent.keyDown(document, {key: 'k', metaKey: true});

        expect(useCommandBarStore.getState().open).toBe(true);

        act(() => useCommandBarStore.getState().setOpen(false));

        fireEvent.keyDown(document, {ctrlKey: true, key: 'k'});

        expect(useCommandBarStore.getState().open).toBe(true);
    });

    it('leaves the shortcut to a handler that already took it', () => {
        renderWiring('/automation/projects');

        const keyDownEvent = new KeyboardEvent('keydown', {bubbles: true, cancelable: true, key: 'k', metaKey: true});

        keyDownEvent.preventDefault();

        document.dispatchEvent(keyDownEvent);

        expect(useCommandBarStore.getState().open).toBe(false);
    });

    it('discards a pending intent when the user navigates away from its page', () => {
        const {result} = renderWiring('/automation/projects');

        act(() => useCommandIntentStore.getState().publish('project.create', undefined, '/automation/projects'));

        expect(useCommandIntentStore.getState().intent?.key).toBe('project.create');

        act(() => result.current('/automation/connections'));

        expect(useCommandIntentStore.getState().intent).toBeUndefined();
    });
});
