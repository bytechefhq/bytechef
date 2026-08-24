import {PlatformType, usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {bootstrapCommandBar} from '@/shared/command-bar/commandBarBootstrap';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandIntentStore} from '@/shared/command-bar/useCommandIntentStore';
import {useRegisterNavigationCommands} from '@/shared/command-bar/useRegisterNavigationCommands';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {resolvePlatformMode} from '@/shared/navigation/platformMode';
import {useEffect, useMemo} from 'react';
import {useLocation} from 'react-router-dom';

const NO_NAVIGATION_ITEMS: NavigationType[] = [];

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
    const currentType = usePlatformTypeStore((state) => state.currentType);
    const discardIntentUnlessAt = useCommandIntentStore((state) => state.discardUnlessAt);
    const setCommandBarOpen = useCommandBarStore((state) => state.setOpen);

    const {pathname} = useLocation();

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

        const handleKeyDown = (event: KeyboardEvent) => {
            if (event.defaultPrevented) {
                return;
            }

            if ((event.metaKey || event.ctrlKey) && event.key === 'k') {
                event.preventDefault();

                setCommandBarOpen(true);
            }
        };

        document.addEventListener('keydown', handleKeyDown);

        return () => {
            document.removeEventListener('keydown', handleKeyDown);
        };
    }, [enabled, setCommandBarOpen]);
}
