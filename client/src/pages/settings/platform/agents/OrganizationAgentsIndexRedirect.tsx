import {AGENT_RULES_SETTINGS_PATH, ORGANIZATION_BUILDING_RULES_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {EditionType, useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {Navigate} from 'react-router-dom';

const OrganizationAgentsIndexRedirect = () => {
    const edition = useApplicationInfoStore((state) => state.application?.edition);

    return (
        <Navigate
            replace
            to={edition === EditionType.EE ? AGENT_RULES_SETTINGS_PATH : ORGANIZATION_BUILDING_RULES_SETTINGS_PATH}
        />
    );
};

export default OrganizationAgentsIndexRedirect;
