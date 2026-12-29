import {PlatformType} from '@/pages/home/stores/usePlatformTypeStore';
import {getDisabledPlatformTypeRedirectPath} from '@/shared/navigation/platformMode';
import {Navigate, Outlet, useLocation} from 'react-router-dom';

interface PlatformTypeRouteProps {
    type: PlatformType;
}

/**
 * Sends the pages of a disabled part of the platform to the enabled one.
 */
const PlatformTypeRoute = ({type}: PlatformTypeRouteProps) => {
    const {pathname} = useLocation();

    const redirectPath = getDisabledPlatformTypeRedirectPath(type, pathname);

    if (redirectPath === undefined) {
        return <Outlet />;
    }

    return <Navigate replace to={redirectPath} />;
};

export default PlatformTypeRoute;
