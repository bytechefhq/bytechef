import {useTemplatesEnabled} from '@/pages/automation/templates/hooks/useTemplatesEnabled';
import {ReactNode} from 'react';
import {Navigate} from 'react-router-dom';

interface PrebuiltTemplatesRouteProps {
    catalogRequired?: boolean;
    children: ReactNode;
}

const PrebuiltTemplatesRoute = ({catalogRequired = false, children}: PrebuiltTemplatesRouteProps) => {
    const {catalogEnabled, templatesEnabled} = useTemplatesEnabled();

    if (catalogRequired ? !catalogEnabled : !templatesEnabled) {
        return <Navigate replace to="/automation/projects" />;
    }

    return <>{children}</>;
};

export default PrebuiltTemplatesRoute;
