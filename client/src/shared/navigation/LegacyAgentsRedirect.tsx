import {
    AGENTS_SETTINGS_PATH,
    MEMORIES_SETTINGS_PATH,
    WORKSPACE_AGENT_RULES_SETTINGS_PATH,
} from '@/shared/navigation/settingsPaths';
import {Navigate, useLocation} from 'react-router-dom';

const LEGACY_PATH_PATTERN = /^\/automation\/settings\/ai\/(memories2?|rules)(\/.*)?$/;

const toAgentsPath = (pathname: string) => {
    const match = LEGACY_PATH_PATTERN.exec(pathname);

    if (!match) {
        return AGENTS_SETTINGS_PATH;
    }

    const [, page, rest = ''] = match;

    return page === 'rules' ? `${WORKSPACE_AGENT_RULES_SETTINGS_PATH}${rest}` : MEMORIES_SETTINGS_PATH;
};

const LegacyAgentsRedirect = () => {
    const {hash, pathname, search, state} = useLocation();

    return <Navigate replace state={state} to={{hash, pathname: toAgentsPath(pathname), search}} />;
};

export default LegacyAgentsRedirect;
