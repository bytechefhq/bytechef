import {Dialog, DialogContent, DialogTitle} from '@/components/Dialog';
import {DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger} from '@/components/ui/dropdown-menu';
import {Popover, PopoverContent, PopoverTrigger} from '@/components/ui/popover';
import {Sheet, SheetContent, SheetTitle} from '@/components/ui/sheet';
import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {type ActionCommandI, type CommandContextI} from '@/shared/command-bar/types';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandBarWiring} from '@/shared/command-bar/useCommandBarWiring';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import * as commandSourceRegistry from '@/shared/command-bar/useCommandSourceRegistry';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {act, fireEvent, render, renderHook} from '@testing-library/react';
import {FolderIcon, PlugIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {MemoryRouter, useNavigate} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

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
    return commandSourceRegistry.useCommandSourceRegistry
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

function registerShortcutCommand(
    run: () => void,
    chords: string[],
    when?: (context: CommandContextI) => boolean
): void {
    const command: ActionCommandI = {
        actions: [{run, type: 'callback'}],
        id: 'test.shortcut',
        shortcut: {chords},
        title: 'Shortcut command',
        when,
    };

    commandSourceRegistry.registerCommandSource({getCommands: () => [command], id: 'test-shortcut'});
}

function press(selector: string): void {
    document.querySelector(selector)!.dispatchEvent(new MouseEvent('pointerdown', {bubbles: true}));
}

function pressKey(init: KeyboardEventInit, target: Element | Document = document): KeyboardEvent {
    const keyDownEvent = new KeyboardEvent('keydown', {bubbles: true, cancelable: true, ...init});

    target.dispatchEvent(keyDownEvent);

    return keyDownEvent;
}

describe('useCommandBarWiring', () => {
    beforeEach(() => {
        useCommandBarStore.getState().setOpen(false);
        useCommandIntentStore.getState().reset();
        commandSourceRegistry.useCommandSourceRegistry.getState().reset();
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    it('registers the Automation navigation and the built-in sources on an Automation page', () => {
        renderWiring('/automation/projects');

        expect(registeredCommandIds()).toContain('navigation./automation/projects');
        expect(registeredCommandIds()).not.toContain('navigation./embedded/integrations');
        expect(commandSourceRegistry.useCommandSourceRegistry.getState().sources.map((source) => source.id)).toEqual(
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

describe('useCommandBarWiring shortcuts', () => {
    beforeEach(() => {
        useCommandBarStore.getState().setOpen(false);
        commandSourceRegistry.useCommandSourceRegistry.getState().reset();
        usePlatformTypeStore.setState({currentType: PlatformType.AUTOMATION});
    });

    afterEach(() => {
        document.body.innerHTML = '';

        vi.restoreAllMocks();
    });

    it('runs the available command whose shortcut matches', () => {
        const run = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);

        const keyDownEvent = pressKey({ctrlKey: true, key: 'z'});

        expect(run).toHaveBeenCalledTimes(1);
        expect(keyDownEvent.defaultPrevented).toBe(true);
    });

    it('does not run a command whose when is false', () => {
        const run = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z'], () => false);

        const keyDownEvent = pressKey({ctrlKey: true, key: 'z'});

        expect(run).not.toHaveBeenCalled();
        expect(keyDownEvent.defaultPrevented).toBe(false);
    });

    it('does not run while the palette is open', () => {
        const run = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);
        useCommandBarStore.getState().setOpen(true);

        pressKey({ctrlKey: true, key: 'z'});

        expect(run).not.toHaveBeenCalled();
    });

    it('does not run from a text field', () => {
        const run = vi.fn();
        const input = document.createElement('input');

        document.body.appendChild(input);

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);

        input.focus();

        pressKey({ctrlKey: true, key: 'z'}, input);

        expect(run).not.toHaveBeenCalled();
    });

    it('does not run inside a dialog or menu', () => {
        const run = vi.fn();
        const menu = document.createElement('div');
        const button = document.createElement('button');

        menu.setAttribute('role', 'menu');
        menu.appendChild(button);
        document.body.appendChild(menu);

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);

        button.focus();

        pressKey({ctrlKey: true, key: 'z'}, button);

        expect(run).not.toHaveBeenCalled();
    });

    it('does not run a canvas-only key with focus on a panel button', () => {
        const run = vi.fn();
        const button = document.createElement('button');

        document.body.appendChild(button);

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['d']);

        button.focus();

        pressKey({key: 'd'}, button);

        expect(run).not.toHaveBeenCalled();

        button.blur();

        pressKey({key: 'd'});

        expect(run).toHaveBeenCalledTimes(1);
    });

    describe('around a panel that blocks canvas keys', () => {
        const run = vi.fn();

        beforeEach(() => {
            run.mockClear();

            document.body.innerHTML = `
                <div class="react-flow"><div id="canvas"></div><button id="node"></button></div>
                <div data-canvas-keys-blocked="" id="panel"><button id="test"></button></div>
                <div data-canvas-keys-blocked="" id="data-pill-panel"></div>
                <div role="listbox"><div id="option"></div></div>
                <div id="overlay"></div>
            `;

            renderWiring('/automation/projects');
            registerShortcutCommand(run, ['d']);
        });

        it('runs a canvas-only key before any press', () => {
            pressKey({key: 'd'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);
        });

        it('stays off after a press in the panel until the canvas is pressed', () => {
            press('#panel');
            pressKey({key: 'd'}, document.body);

            expect(run).not.toHaveBeenCalled();

            press('#canvas');
            pressKey({key: 'd'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);
        });

        it.each([
            ['a menu option', '#option'],
            ['a dialog overlay', '#overlay'],
        ])('stays off after a press in the panel and then on %s', (_target, selector) => {
            press('#panel');
            press(selector);
            pressKey({key: 'd'}, document.body);

            expect(run).not.toHaveBeenCalled();
        });

        it('stays off when the pressed panel closes while another panel is open', () => {
            press('#data-pill-panel');

            document.querySelector('#data-pill-panel')!.remove();

            pressKey({key: 'd'}, document.body);

            expect(run).not.toHaveBeenCalled();
        });

        it('runs again once no panel is open', () => {
            press('#panel');

            document.querySelector('#panel')!.remove();
            document.querySelector('#data-pill-panel')!.remove();

            pressKey({key: 'd'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);
        });

        it('runs for a panel opened from outside the canvas after the used one closed', () => {
            const panel = document.querySelector('#panel')!;

            press('#panel');

            panel.remove();
            document.querySelector('#data-pill-panel')!.remove();

            press('#overlay');

            document.body.appendChild(panel);

            pressKey({key: 'd'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);
        });

        it('stays off when a panel button reached with the keyboard loses focus', () => {
            const testButton = document.querySelector<HTMLButtonElement>('#test')!;

            testButton.focus();
            testButton.blur();

            pressKey({key: 'd'}, document.body);

            expect(run).not.toHaveBeenCalled();
        });

        it('runs again when focus moves from the panel to a canvas node', () => {
            const nodeButton = document.querySelector<HTMLButtonElement>('#node')!;

            press('#panel');

            nodeButton.focus();

            pressKey({key: 'd'}, nodeButton);

            expect(run).toHaveBeenCalledTimes(1);
        });
    });

    it('runs mod+z with focus on a panel button', () => {
        const run = vi.fn();
        const button = document.createElement('button');

        document.body.appendChild(button);

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);

        button.focus();

        pressKey({ctrlKey: true, key: 'z'}, button);

        expect(run).toHaveBeenCalledTimes(1);
    });

    it('leaves mod+c to the browser when page text is selected', () => {
        const run = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+c']);

        vi.spyOn(window, 'getSelection').mockReturnValue({toString: () => 'selected'} as Selection);

        const keyDownEvent = pressKey({ctrlKey: true, key: 'c'});

        expect(run).not.toHaveBeenCalled();
        expect(keyDownEvent.defaultPrevented).toBe(false);

        vi.spyOn(window, 'getSelection').mockReturnValue({toString: () => ''} as Selection);

        pressKey({ctrlKey: true, key: 'c'});

        expect(run).toHaveBeenCalledTimes(1);
    });

    it('repeats zoom on key repeat but not delete', () => {
        const runZoom = vi.fn();
        const runDelete = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(runZoom, ['+', '=']);
        commandSourceRegistry.registerCommandSource({
            getCommands: () => [
                {
                    actions: [{run: runDelete, type: 'callback'}],
                    id: 'test.delete',
                    shortcut: {chords: ['delete']},
                    title: 'Delete',
                },
            ],
            id: 'test-delete',
        });

        pressKey({key: '=', repeat: true});
        pressKey({key: 'Delete', repeat: true});

        expect(runZoom).toHaveBeenCalledTimes(1);
        expect(runDelete).not.toHaveBeenCalled();
    });

    it('skips handled and composing events', () => {
        const run = vi.fn();

        renderWiring('/automation/projects');
        registerShortcutCommand(run, ['mod+z']);

        const handledEvent = new KeyboardEvent('keydown', {bubbles: true, cancelable: true, ctrlKey: true, key: 'z'});

        handledEvent.preventDefault();

        document.dispatchEvent(handledEvent);

        pressKey({ctrlKey: true, isComposing: true, key: 'z'});

        expect(run).not.toHaveBeenCalled();
    });

    it.each(['dialog', 'alertdialog', 'menu', 'listbox'])(
        'ignores shortcuts with focus on the body until an open %s closes',
        (role) => {
            const run = vi.fn();

            registerShortcutCommand(run, ['mod+z', 'delete']);

            renderWiring('/automation/projects');

            const surface = document.createElement('div');

            surface.setAttribute('data-state', 'open');
            surface.setAttribute('role', role);

            document.body.appendChild(surface);

            expect(document.activeElement).toBe(document.body);

            const ignoredEvent = pressKey({ctrlKey: true, key: 'z'}, document.body);

            pressKey({key: 'Delete'}, document.body);

            expect(ignoredEvent.defaultPrevented).toBe(false);
            expect(run).not.toHaveBeenCalled();

            surface.setAttribute('data-state', 'closed');

            pressKey({ctrlKey: true, key: 'z'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);

            surface.setAttribute('data-state', 'open');

            pressKey({ctrlKey: true, key: 'z'}, document.body);

            expect(run).toHaveBeenCalledTimes(1);

            surface.remove();

            pressKey({ctrlKey: true, key: 'z'}, document.body);

            expect(run).toHaveBeenCalledTimes(2);
        }
    );

    it('keeps shortcuts working next to a list that is always visible', () => {
        const run = vi.fn();

        registerShortcutCommand(run, ['mod+z']);

        renderWiring('/automation/projects');

        document.body.innerHTML = '<div role="listbox"></div>';

        pressKey({ctrlKey: true, key: 'z'}, document.body);

        expect(run).toHaveBeenCalledTimes(1);
    });

    it.each([
        [
            'sheet',
            <Sheet key="sheet" open>
                <SheetContent>
                    <SheetTitle>Execution</SheetTitle>
                </SheetContent>
            </Sheet>,
        ],
        [
            'dialog',
            <Dialog key="dialog" open>
                <DialogContent>
                    <DialogTitle>Cluster elements</DialogTitle>
                </DialogContent>
            </Dialog>,
        ],
        [
            'popover',
            <Popover key="popover" open>
                <PopoverTrigger>Add node</PopoverTrigger>

                <PopoverContent>Components</PopoverContent>
            </Popover>,
        ],
        [
            'dropdown menu',
            <DropdownMenu key="dropdown-menu" modal={false} open>
                <DropdownMenuTrigger>Node menu</DropdownMenuTrigger>

                <DropdownMenuContent>
                    <DropdownMenuItem>Copy</DropdownMenuItem>
                </DropdownMenuContent>
            </DropdownMenu>,
        ],
    ])('ignores shortcuts while a %s of the component library is open', (_surfaceName, surfaceElement) => {
        const run = vi.fn();

        registerShortcutCommand(run, ['mod+z']);

        renderWiring('/automation/projects');

        const {unmount} = render(surfaceElement);

        act(() => (document.activeElement as HTMLElement).blur());

        expect(document.activeElement).toBe(document.body);

        pressKey({ctrlKey: true, key: 'z'}, document.body);

        expect(run).not.toHaveBeenCalled();

        unmount();

        pressKey({ctrlKey: true, key: 'z'}, document.body);

        expect(run).toHaveBeenCalledTimes(1);
    });

    it('opens the palette on mod+k while a dialog is open', () => {
        renderWiring('/automation/projects');

        document.body.innerHTML = '<div data-state="open" role="dialog"></div>';

        pressKey({key: 'k', metaKey: true}, document.body);

        expect(useCommandBarStore.getState().open).toBe(true);
    });

    it('does not collect commands for keys no shortcut uses', () => {
        const collectCommandsSpy = vi.spyOn(commandSourceRegistry, 'collectCommands');

        renderWiring('/automation/projects');

        pressKey({key: 'a'});

        expect(collectCommandsSpy).not.toHaveBeenCalled();
    });

    it('still opens the palette on mod+k', () => {
        renderWiring('/automation/projects');

        pressKey({key: 'k', metaKey: true});

        expect(useCommandBarStore.getState().open).toBe(true);
    });

    it('treats Cmd as the mod key in a Chromium browser on macOS', () => {
        const run = vi.fn();

        Object.defineProperty(window.navigator, 'userAgentData', {configurable: true, value: {platform: 'macOS'}});

        try {
            renderWiring('/automation/projects');
            registerShortcutCommand(run, ['mod+z']);

            pressKey({ctrlKey: true, key: 'z'});

            expect(run).not.toHaveBeenCalled();

            pressKey({key: 'z', metaKey: true});

            expect(run).toHaveBeenCalledTimes(1);
        } finally {
            Reflect.deleteProperty(window.navigator, 'userAgentData');
        }
    });
});
