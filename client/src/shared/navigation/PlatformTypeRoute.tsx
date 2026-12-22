import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {getOnlyEnabledPlatformType} from '@/shared/navigation/platformMode';
import {isStandaloneRoute} from '@/shared/navigation/standaloneRoutes';
import {Navigate, Outlet, useLocation} from 'react-router-dom';

interface PlatformTypeRouteProps {
    type: PlatformType;
}

/**
 * Sends the pages of a disabled part of the platform to the enabled one. Standalone pages stay reachable: Approval
 * Tasks also lists the approvals of Embedded workflows.
 */
const PlatformTypeRoute = ({type}: PlatformTypeRouteProps) => {
    const {pathname} = useLocation();

    const onlyEnabledPlatformType = getOnlyEnabledPlatformType();

    if (onlyEnabledPlatformType === undefined || onlyEnabledPlatformType === type || isStandaloneRoute(pathname)) {
        return <Outlet />;
    }

    return <Navigate replace to={onlyEnabledPlatformType === PlatformType.EMBEDDED ? '/embedded' : '/automation'} />;
};

export default PlatformTypeRoute;
