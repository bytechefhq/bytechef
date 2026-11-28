import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {ReactNode} from 'react';
import {Navigate} from 'react-router-dom';

interface PrebuiltTemplatesRouteProps {
    children: ReactNode;
}

const PrebuiltTemplatesRoute = ({children}: PrebuiltTemplatesRouteProps) => {
    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    if (!workflowTemplatesEnabled) {
        return <Navigate replace to="/automation/projects" />;
    }

    return <>{children}</>;
};

export default PrebuiltTemplatesRoute;
