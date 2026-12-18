import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {Navigate} from 'react-router-dom';

const ComponentsIndexRedirect = () => {
    const tenantAdmin = useIsTenantAdmin();

    return <Navigate replace to={tenantAdmin ? 'component-visibility' : 'custom'} />;
};

export default ComponentsIndexRedirect;
