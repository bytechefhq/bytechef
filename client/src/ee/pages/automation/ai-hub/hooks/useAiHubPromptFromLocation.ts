import {getAiHubPrompt} from '@/shared/navigation/aiHubNavigation';
import {useAui} from '@assistant-ui/react';
import {useEffect} from 'react';
import {useLocation, useNavigate} from 'react-router-dom';

const useAiHubPromptFromLocation = () => {
    const location = useLocation();
    const navigate = useNavigate();

    const aui = useAui();

    const aiHubPrompt = getAiHubPrompt(location.state);

    useEffect(() => {
        if (!aiHubPrompt) {
            return;
        }

        aui.composer.setText(aiHubPrompt);

        void navigate(`${location.pathname}${location.search}`, {replace: true, state: null});
    }, [aiHubPrompt, aui, location.pathname, location.search, navigate]);
};

export default useAiHubPromptFromLocation;
