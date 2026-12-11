import useIntegrationsLeftSidebarStore from '@/ee/pages/embedded/integration/stores/useIntegrationsLeftSidebarStore';
import {useEffect} from 'react';

const INTEGRATION_PAGE_PATHNAME_PATTERN = /\/embedded\/integrations\/\d+\/integration-workflows\//;

export const useCloseIntegrationsLeftSidebarOnLeave = (pathname: string) => {
    const setLeftSidebarOpen = useIntegrationsLeftSidebarStore((state) => state.setLeftSidebarOpen);

    const onIntegrationPage = INTEGRATION_PAGE_PATHNAME_PATTERN.test(pathname);

    useEffect(() => {
        if (!onIntegrationPage) {
            setLeftSidebarOpen(false);
        }
    }, [onIntegrationPage, setLeftSidebarOpen]);
};
