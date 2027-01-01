import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {LINKED, UNLINKABLE_PROVIDERS, getLinkError} from '@/pages/account/settings/linked-account-utils';
import {rememberLoginRedirect} from '@/shared/auth/login-redirect-utils';
import {getCookie} from '@/shared/util/cookie-utils';
import {LinkIcon, UnlinkIcon} from 'lucide-react';
import {useCallback, useEffect, useState} from 'react';
import {useLocation, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';

interface LinkedAccountI {
    authProvider: string;
    hasPassword: boolean;
    managed: boolean;
    providerId: string | null;
}

const AccountProfileLinkedAccounts = () => {
    const [isLinkPending, setIsLinkPending] = useState(false);
    const [isUnlinkPending, setIsUnlinkPending] = useState(false);
    const [linkedAccount, setLinkedAccount] = useState<LinkedAccountI | null>(null);
    const [showUnlinkDialog, setShowUnlinkDialog] = useState(false);

    const {pathname} = useLocation();

    const [searchParams, setSearchParams] = useSearchParams();

    const linkResult = searchParams.get('link');

    const fetchLinkedAccounts = useCallback(async () => {
        try {
            const response = await fetch('/api/account/linked-accounts');

            if (response.ok) {
                const data = await response.json();

                setLinkedAccount(data);
            } else {
                toast.error('Failed to fetch linked accounts.');
            }
        } catch {
            toast.error('Failed to fetch linked accounts.');
        }
    }, []);

    useEffect(() => {
        void fetchLinkedAccounts();
    }, [fetchLinkedAccounts]);

    useEffect(() => {
        if (!linkResult) {
            return;
        }

        if (linkResult === LINKED) {
            toast('Provider has been linked.', {id: 'account-link'});
        } else {
            toast.error(getLinkError(linkResult), {id: 'account-link'});
        }

        setSearchParams(
            (currentSearchParams) => {
                currentSearchParams.delete('link');

                return currentSearchParams;
            },
            {replace: true}
        );
    }, [linkResult, setSearchParams]);

    const handleLink = async (provider: 'github' | 'google') => {
        setIsLinkPending(true);

        try {
            const response = await fetch(`/api/account/linked-accounts/${provider.toUpperCase()}`, {
                headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                method: 'POST',
            });

            if (response.ok) {
                rememberLoginRedirect(pathname);

                window.location.assign(`/oauth2/authorization/${provider}?link=true`);

                return;
            }

            toast.error('Failed to link provider.');
        } catch {
            toast.error('Failed to link provider.');
        }

        setIsLinkPending(false);
    };

    const handleUnlink = async (provider: string) => {
        setIsUnlinkPending(true);

        try {
            const response = await fetch(`/api/account/linked-accounts/${provider}`, {
                headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                method: 'DELETE',
            });

            if (response.ok) {
                toast('Provider has been unlinked.');

                await fetchLinkedAccounts();
            } else {
                toast.error('Failed to unlink provider.');
            }
        } catch {
            toast.error('Failed to unlink provider.');
        } finally {
            setIsUnlinkPending(false);
            setShowUnlinkDialog(false);
        }
    };

    const isLinked = linkedAccount !== null && linkedAccount.authProvider !== 'LOCAL';

    const canUnlink = isLinked && !linkedAccount.managed && UNLINKABLE_PROVIDERS.has(linkedAccount.authProvider);

    return (
        <div className="py-12">
            <h2 className="text-base leading-7 font-semibold text-content-neutral-primary">Linked Accounts</h2>

            <p className="mt-1 text-sm leading-6 text-content-neutral-secondary">
                Manage external identity providers linked to your account.
            </p>

            <div className="mt-6 space-y-4">
                {linkedAccount && (
                    <div className="flex items-center justify-between rounded-lg border p-4">
                        <div className="flex items-center gap-3">
                            <LinkIcon className="size-5 text-muted-foreground" />

                            <div>
                                <p className="text-sm font-medium">
                                    {isLinked ? linkedAccount.authProvider : 'No provider linked'}
                                </p>

                                {isLinked && linkedAccount.providerId && (
                                    <p className="text-xs text-muted-foreground">{linkedAccount.providerId}</p>
                                )}
                            </div>

                            {isLinked && <Badge label={linkedAccount.authProvider} styleType="secondary-filled" />}
                        </div>

                        {canUnlink && (
                            <>
                                <Button
                                    disabled={!linkedAccount.hasPassword}
                                    label="Unlink"
                                    onClick={() => setShowUnlinkDialog(true)}
                                    variant="outline"
                                />

                                <AlertDialog
                                    confirmButtonVariant="default"
                                    confirmLabel="Unlink"
                                    description={`Are you sure you want to unlink ${linkedAccount.authProvider}? You will need to use your password to log in.`}
                                    isPending={isUnlinkPending}
                                    onCancel={() => setShowUnlinkDialog(false)}
                                    onConfirm={() => void handleUnlink(linkedAccount.authProvider)}
                                    open={showUnlinkDialog}
                                    title="Unlink Provider"
                                />
                            </>
                        )}

                        {!isLinked && !linkedAccount.managed && (
                            <div className="flex gap-2">
                                <Button
                                    disabled={isLinkPending}
                                    label="Link Google"
                                    onClick={() => void handleLink('google')}
                                    variant="outline"
                                />

                                <Button
                                    disabled={isLinkPending}
                                    label="Link GitHub"
                                    onClick={() => void handleLink('github')}
                                    variant="outline"
                                />
                            </div>
                        )}
                    </div>
                )}

                {canUnlink && !linkedAccount.hasPassword && (
                    <div className="flex items-center gap-2 rounded-lg border border-stroke-warning-secondary bg-surface-warning-secondary p-3">
                        <UnlinkIcon className="size-4 text-content-warning-primary" />

                        <p className="text-sm text-content-warning-primary">
                            Set a password before unlinking your provider to maintain account access.
                        </p>
                    </div>
                )}
            </div>
        </div>
    );
};

export default AccountProfileLinkedAccounts;
