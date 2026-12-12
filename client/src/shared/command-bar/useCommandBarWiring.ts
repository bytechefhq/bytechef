import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {bootstrapCommandBar} from '@/shared/command-bar/commandBarBootstrap';
import {ALL_SHORTCUT_CHORDS} from '@/shared/command-bar/commandShortcuts';
import {executeCommand} from '@/shared/command-bar/executeCommand';
import {reportCommandError} from '@/shared/command-bar/reportCommandError';
import {CANVAS_ONLY_CHORDS, getMatchingChord, isMacPlatform, matchesShortcut} from '@/shared/command-bar/shortcuts';
import {type ActionCommandI, type CommandContextI} from '@/shared/command-bar/types';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandContext} from '@/shared/command-bar/useCommandContext';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {collectCommands, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {useRegisterNavigationCommands} from '@/shared/command-bar/useRegisterNavigationCommands';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {resolvePlatformMode} from '@/shared/navigation/platformMode';
import {
    isCanvasFocus,
    isCanvasKeysBlockingPanelOpen,
    isInsideCanvas,
    isInsideCanvasKeysBlockingPanel,
    isInsideLayeredSurface,
    isLayeredSurfaceOpen,
    isTextEntryElement,
} from '@/shared/util/keyboardFocusGuards';
import {useEffect, useMemo, useRef} from 'react';
import {type NavigateFunction, useLocation, useNavigate} from 'react-router-dom';

const NO_NAVIGATION_ITEMS: NavigationType[] = [];

const REPEATABLE_CHORDS: ReadonlySet<string> = new Set(['+', '=', '-']);

const SELECTION_CHORDS: ReadonlySet<string> = new Set(['mod+c', 'mod+x']);

const SHORTCUT_CHORDS = {chords: [...ALL_SHORTCUT_CHORDS]};

interface UseCommandBarWiringProps {
    automationNavigation: NavigationType[];
    embeddedNavigation: NavigationType[];
    enabled: boolean;
}

export function useCommandBarWiring({
    automationNavigation,
    embeddedNavigation,
    enabled,
}: UseCommandBarWiringProps): void {
    const contextRef = useRef<CommandContextI | undefined>(undefined);
    const navigateRef = useRef<NavigateFunction | undefined>(undefined);
    const usingPanelRef = useRef(false);

    const currentType = usePlatformTypeStore((state) => state.currentType);
    const discardIntentUnlessAt = useCommandIntentStore((state) => state.discardUnlessAt);
    const setCommandBarOpen = useCommandBarStore((state) => state.setOpen);

    const context = useCommandContext();
    const navigate = useNavigate();

    const {pathname} = useLocation();

    contextRef.current = context;
    navigateRef.current = navigate;

    const platformMode = resolvePlatformMode(pathname, currentType);

    const navigationItems = useMemo(() => {
        if (!enabled) {
            return NO_NAVIGATION_ITEMS;
        }

        return platformMode === PlatformType.EMBEDDED ? embeddedNavigation : automationNavigation;
    }, [automationNavigation, embeddedNavigation, enabled, platformMode]);

    useRegisterNavigationCommands(navigationItems);

    useEffect(() => {
        if (enabled) {
            bootstrapCommandBar();
        }
    }, [enabled]);

    useEffect(() => {
        discardIntentUnlessAt(pathname);
    }, [discardIntentUnlessAt, pathname]);

    useEffect(() => {
        if (!enabled) {
            return;
        }

        const isMac = isMacPlatform();

        const handlePressOrFocus = ({target}: Event) => {
            const element = target instanceof Element ? target : null;

            if (isInsideCanvasKeysBlockingPanel(element)) {
                usingPanelRef.current = true;
            } else if (
                !isCanvasKeysBlockingPanelOpen() ||
                (isInsideCanvas(element) && !isInsideLayeredSurface(element))
            ) {
                usingPanelRef.current = false;
            }
        };

        const handleKeyDown = (event: KeyboardEvent) => {
            if (event.defaultPrevented) {
                return;
            }

            if ((event.metaKey || event.ctrlKey) && event.key === 'k') {
                event.preventDefault();

                setCommandBarOpen(true);

                return;
            }

            const chord = getMatchingChord(event, SHORTCUT_CHORDS, isMac);

            if (chord === undefined || event.isComposing || (event.repeat && !REPEATABLE_CHORDS.has(chord))) {
                return;
            }

            if (useCommandBarStore.getState().open) {
                return;
            }

            const activeElement = document.activeElement;

            if (isTextEntryElement(activeElement) || isInsideLayeredSurface(activeElement)) {
                return;
            }

            if (
                CANVAS_ONLY_CHORDS.has(chord) &&
                (!isCanvasFocus(activeElement) || (usingPanelRef.current && isCanvasKeysBlockingPanelOpen()))
            ) {
                return;
            }

            if (isLayeredSurfaceOpen()) {
                return;
            }

            if (SELECTION_CHORDS.has(chord) && window.getSelection()?.toString()) {
                return;
            }

            const currentContext = contextRef.current!;

            const command = collectCommands(useCommandSourceRegistry.getState().sources, currentContext).find(
                (candidate): candidate is ActionCommandI =>
                    !candidate.children &&
                    candidate.shortcut !== undefined &&
                    matchesShortcut(event, candidate.shortcut, isMac)
            );

            if (!command) {
                return;
            }

            event.preventDefault();

            void executeCommand(command, {
                closePalette: () => {},
                context: currentContext,
                navigate: navigateRef.current!,
                onError: (error) => reportCommandError(command, error),
                recordRecent: () => {},
            });
        };

        document.addEventListener('keydown', handleKeyDown);
        document.addEventListener('focusin', handlePressOrFocus, true);
        document.addEventListener('pointerdown', handlePressOrFocus, true);

        return () => {
            document.removeEventListener('keydown', handleKeyDown);
            document.removeEventListener('focusin', handlePressOrFocus, true);
            document.removeEventListener('pointerdown', handlePressOrFocus, true);

            usingPanelRef.current = false;
        };
    }, [enabled, setCommandBarOpen]);
}
