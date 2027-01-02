import Button from '@/components/Button/Button';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {getCookie} from '@/shared/util/cookie-utils';
import {MailCheckIcon} from 'lucide-react';
import {useState} from 'react';
import {toast} from 'sonner';

interface AccountProfilePendingEmailProps {
    pendingEmail: string;
}

const AccountProfilePendingEmail = ({pendingEmail}: AccountProfilePendingEmailProps) => {
    const [isPending, setIsPending] = useState(false);

    const getAccount = useAuthenticationStore((state) => state.getAccount);

    const sendRequest = async (path: string, method: string, successMessage: string, errorMessage: string) => {
        setIsPending(true);

        try {
            const response = await fetch(path, {
                headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                method,
            });

            if (response.ok) {
                toast(successMessage);
            } else {
                toast.error(errorMessage);
            }
        } catch {
            toast.error(errorMessage);
        }

        await getAccount().catch(() => undefined);

        setIsPending(false);
    };

    const handleCancel = () =>
        sendRequest(
            '/api/account/email-change',
            'DELETE',
            'Email change has been canceled.',
            'Failed to cancel the email change.'
        );

    const handleResend = () =>
        sendRequest(
            '/api/account/email-change/resend',
            'POST',
            'Confirmation email has been sent.',
            'Failed to send the confirmation email.'
        );

    return (
        <div className="flex items-center justify-between gap-4 rounded-lg border p-4">
            <div className="flex items-center gap-3">
                <MailCheckIcon className="size-5 shrink-0 text-muted-foreground" />

                <p className="text-sm">
                    {`Waiting for confirmation of ${pendingEmail}. Open the link we sent there. It is valid for 24 hours. Until you confirm, your current email stays in use.`}
                </p>
            </div>

            <div className="flex shrink-0 gap-2">
                <Button
                    disabled={isPending}
                    label="Send again"
                    onClick={() => void handleResend()}
                    type="button"
                    variant="outline"
                />

                <Button
                    disabled={isPending}
                    label="Cancel change"
                    onClick={() => void handleCancel()}
                    type="button"
                    variant="outline"
                />
            </div>
        </div>
    );
};

export default AccountProfilePendingEmail;
