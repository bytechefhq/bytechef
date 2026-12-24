import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {ORGANIZATION_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {isStandaloneRoute} from '@/shared/navigation/standaloneRoutes';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {redirect} from 'react-router-dom';

const getUrlPlatformMode = (pathname: string): PlatformType | undefined => {
    if (pathname.startsWith('/automation/') || pathname === '/automation') {
        return PlatformType.AUTOMATION;
    }

    if (pathname.startsWith('/embedded/') || pathname === '/embedded') {
        return PlatformType.EMBEDDED;
    }

    return undefined;
};

export function isPlatformTypeEnabled(type: PlatformType): boolean {
    const {automationEnabled, embeddedEnabled} = applicationInfoStore.getState().platformType;

    return type === PlatformType.EMBEDDED ? embeddedEnabled : automationEnabled;
}

/**
 * The only part of the platform this server offers, or undefined when it offers both.
 */
export function getOnlyEnabledPlatformType(): PlatformType | undefined {
    const {automationEnabled, embeddedEnabled} = applicationInfoStore.getState().platformType;

    if (automationEnabled === embeddedEnabled) {
        return undefined;
    }

    return automationEnabled ? PlatformType.AUTOMATION : PlatformType.EMBEDDED;
}

/**
 * The path of the enabled part when the given part is disabled, or undefined when the page may be shown. Standalone
 * pages stay reachable: Approval Tasks also lists the approvals of Embedded workflows.
 */
export function getDisabledPlatformTypeRedirectPath(type: PlatformType, pathname: string): string | undefined {
    const onlyEnabledPlatformType = getOnlyEnabledPlatformType();

    if (onlyEnabledPlatformType === undefined || onlyEnabledPlatformType === type || isStandaloneRoute(pathname)) {
        return undefined;
    }

    return onlyEnabledPlatformType === PlatformType.EMBEDDED ? '/embedded' : '/automation';
}

/**
 * Redirects before the page loads its data: the API of a disabled part answers 404, and a loader that fails on it
 * would show the error page instead.
 */
export function redirectWhenPlatformTypeDisabled(type: PlatformType, request: Request): Response | null {
    const redirectPath = getDisabledPlatformTypeRedirectPath(type, new URL(request.url).pathname);

    return redirectPath === undefined ? null : redirect(redirectPath);
}

export function resolvePlatformMode(pathname: string, storedType: PlatformType | undefined): PlatformType {
    return getUrlPlatformMode(pathname) ?? storedType ?? PlatformType.AUTOMATION;
}

export function resolveShellPlatformMode(
    pathname: string,
    storedType: PlatformType | undefined
): PlatformType | undefined {
    const isOrganizationSettingsPath =
        pathname === ORGANIZATION_SETTINGS_PATH || pathname.startsWith(`${ORGANIZATION_SETTINGS_PATH}/`);

    if (isOrganizationSettingsPath) {
        return resolvePlatformMode(pathname, storedType);
    }

    return getUrlPlatformMode(pathname);
}
