import {toRedesignedListPath} from '@/shared/navigation/automationNavigation';
import {toRedesignedEmbeddedListPath} from '@/shared/navigation/embeddedNavigation';
import {toRedesignedSettingsPath} from '@/shared/navigation/settingsPaths';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import {type ReactNode} from 'react';
import {Navigate, useLocation} from 'react-router-dom';

interface RedesignedListRedirectProps {
    children: ReactNode;
}

const RedesignedListRedirect = ({children}: RedesignedListRedirectProps) => {
    const location = useLocation();

    const redesignedListsEnabled = useFeatureFlagsStore()('ff-7980');

    if (!redesignedListsEnabled) {
        return children;
    }

    const redesignedPath = toRedesignedSettingsPath(
        toRedesignedEmbeddedListPath(toRedesignedListPath(location.pathname))
    );

    if (redesignedPath === location.pathname) {
        return children;
    }

    return <Navigate replace state={location.state} to={{pathname: redesignedPath, search: location.search}} />;
};

export default RedesignedListRedirect;
