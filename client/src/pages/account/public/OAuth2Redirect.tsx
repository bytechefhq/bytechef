import LoadingIcon from '@/components/LoadingIcon';
import {consumeLoginRedirect, requiresFullPageLoad} from '@/shared/auth/login-redirect-utils';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useEffect, useState} from 'react';
import {Navigate, useNavigate, useSearchParams} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

const DEFAULT_PROFILE_PATH = '/automation/account';

const getRedirect = (link: string | null) => {
    const loginRedirect = consumeLoginRedirect();

    if (link) {
        return `${loginRedirect ?? DEFAULT_PROFILE_PATH}?link=${encodeURIComponent(link)}`;
    }

    return loginRedirect ?? '/';
};

const OAuth2Redirect = () => {
    const {authenticated, getAccount} = useAuthenticationStore(
        useShallow((state) => ({
            authenticated: state.authenticated,
            getAccount: state.getAccount,
        }))
    );

    const analytics = useAnalytics();

    const navigate = useNavigate();

    const [searchParams] = useSearchParams();

    const link = searchParams.get('link');

    const [redirect] = useState(() => getRedirect(link));

    const loginPath = link ? '/login' : '/login?error=oauth2';

    useEffect(() => {
        getAccount()
            .then((account) => {
                if (account) {
                    analytics.identify(account);

                    if (requiresFullPageLoad(redirect)) {
                        window.location.assign(redirect);
                    } else {
                        void navigate(redirect, {replace: true});
                    }
                } else {
                    void navigate(loginPath, {replace: true});
                }
            })
            .catch(() => {
                void navigate(loginPath, {replace: true});
            });
    }, [analytics, getAccount, loginPath, navigate, redirect]);

    if (authenticated && !requiresFullPageLoad(redirect)) {
        return <Navigate replace to={redirect} />;
    }

    return (
        <div className="flex h-screen items-center justify-center">
            <LoadingIcon />
        </div>
    );
};

export default OAuth2Redirect;
