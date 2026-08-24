import {type CommandType} from '@/shared/command-bar/types';
import {useRegisterCommands} from '@/shared/command-bar/useRegisterCommands';
import {type NavigationType} from '@/shared/navigation/automationNavigation';
import {useMemo} from 'react';

export function useRegisterNavigationCommands(navigationItems: NavigationType[]): void {
    const commands = useMemo<CommandType[]>(
        () =>
            navigationItems.map((navigationItem) => ({
                actions: [{to: navigationItem.href, type: 'navigate'}],
                group: 'Navigation',
                icon: navigationItem.icon,
                id: `navigation.${navigationItem.href}`,
                title: `Go to ${navigationItem.name}`,
            })),
        [navigationItems]
    );

    useRegisterCommands(commands);
}
