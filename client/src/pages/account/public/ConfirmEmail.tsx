import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import {Card, CardDescription, CardHeader, CardTitle} from '@/components/ui/card';
import {buildLoginPath} from '@/shared/auth/login-redirect-utils';
import PublicLayoutContainer from '@/shared/layout/PublicLayoutContainer';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {getCookie} from '@/shared/util/cookie-utils';
import {CircleCheckBigIcon, XCircleIcon} from 'lucide-react';
import {useEffect, useRef, useState} from 'react';
import {Link, Navigate, useLocation, useSearchParams} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

type ConfirmationStatusType = 'confirmed' | 'emailUsed' | 'failed' | 'invalidLink' | 'pending';

const CONFIRMATION_MESSAGES: Record<ConfirmationStatusType, {description: string; title: string}> = {
    confirmed: {
        description: 'Use the new address the next time you sign in.',
        title: 'Your new email is confirmed',
    },
    emailUsed: {
        description: 'This address can no longer be used. Choose another one on your profile page.',
        title: 'Email could not be confirmed',
    },
    failed: {
        description: 'Something went wrong. Open the link from the email again.',
        title: 'Email could not be confirmed',
    },
    invalidLink: {
        description:
            'The link is invalid, expired, already used or belongs to another account. Sign in to the account that asked for the change, or send a new link from your profile page.',
        title: 'Email could not be confirmed',
    },
    pending: {
        description: 'Please wait a moment.',
        title: 'Confirming your new email...',
    },
};

const EMAIL_ALREADY_USED_ERROR_KEY = 101;
const EMAIL_CHANGE_NOT_FOUND_ERROR_KEY = 116;

const getFailureStatus = async (response: Response): Promise<ConfirmationStatusType> => {
    const error = await response.json().catch(() => undefined);

    if (error?.entityClass === 'AdminUserDTO' && error.errorKey === EMAIL_CHANGE_NOT_FOUND_ERROR_KEY) {
        return 'invalidLink';
    }

    if (error?.entityClass === 'User' && error.errorKey === EMAIL_ALREADY_USED_ERROR_KEY) {
        return 'emailUsed';
    }

    return 'failed';
};

const ConfirmEmail = () => {
    const [status, setStatus] = useState<ConfirmationStatusType>('pending');

    const requestedKeyRef = useRef<string | null>(null);

    const {authenticated, getAccount} = useAuthenticationStore(
        useShallow((state) => ({
            authenticated: state.authenticated,
            getAccount: state.getAccount,
        }))
    );

    const location = useLocation();

    const [searchParams] = useSearchParams();

    const key = searchParams.get('key');

    useEffect(() => {
        if (!authenticated || !key || requestedKeyRef.current === key) {
            return;
        }

        requestedKeyRef.current = key;

        const confirmEmail = async () => {
            try {
                const response = await fetch('/api/account/email-change/confirm', {
                    body: JSON.stringify({key}),
                    headers: {
                        'Content-Type': 'application/json',
                        'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || '',
                    },
                    method: 'POST',
                });

                if (!response.ok) {
                    setStatus(await getFailureStatus(response));

                    return;
                }

                setStatus('confirmed');
            } catch {
                setStatus('failed');

                return;
            }

            await getAccount().catch(() => undefined);
        };

        void confirmEmail();
    }, [authenticated, getAccount, key]);

    if (!authenticated && status === 'pending') {
        return <Navigate replace to={buildLoginPath(location)} />;
    }

    const {description, title} = CONFIRMATION_MESSAGES[status];

    return (
        <PublicLayoutContainer>
            <Card className="mx-auto flex max-w-sm flex-col gap-6 rounded-xl p-6 text-center shadow-none">
                {status === 'pending' && <LoadingIcon className="mx-auto size-12 text-content-neutral-secondary" />}

                {status === 'confirmed' && <CircleCheckBigIcon className="mx-auto size-12 text-success" />}

                {status !== 'pending' && status !== 'confirmed' && (
                    <XCircleIcon className="mx-auto size-12 text-destructive" />
                )}

                <CardHeader className="p-0">
                    <CardTitle className="self-center text-xl font-bold text-content-neutral-primary">
                        {title}
                    </CardTitle>

                    <CardDescription className="self-center text-center text-content-neutral-secondary">
                        {description}
                    </CardDescription>
                </CardHeader>

                {status !== 'pending' && (
                    <Link to="/automation/account">
                        <Button label="Go to your profile" size="lg" />
                    </Link>
                )}
            </Card>
        </PublicLayoutContainer>
    );
};

export default ConfirmEmail;
