import Button from '@/components/Button/Button';
import {EmailChangeFailureType, getEmailChangeFailure} from '@/pages/account/email-change-utils';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {getCookie} from '@/shared/util/cookie-utils';
import {MailCheckIcon} from 'lucide-react';
import {useState} from 'react';
import {toast} from 'sonner';

const RESEND_FAILURE_MESSAGES: Record<EmailChangeFailureType, string> = {
    emailUsed: 'This address can no longer be used. Cancel the change and choose another one.',
    failed: 'Failed to send the confirmation email.',
    notFound: 'This email change is no longer waiting for confirmation.',
};

interface AccountProfilePendingEmailProps {
    pendingEmail: string;
}

const AccountProfilePendingEmail = ({pendingEmail}: AccountProfilePendingEmailProps) => {
    const [isPending, setIsPending] = useState(false);

    const getAccount = useAuthenticationStore((state) => state.getAccount);

    const sendRequest = async (
        path: string,
        method: string,
        successMessage: string,
        getErrorMessage: (response?: Response) => Promise<string>
    ) => {
        setIsPending(true);

        try {
            const response = await fetch(path, {
                headers: {'X-XSRF-TOKEN': getCookie('XSRF-TOKEN') || ''},
                method,
            });

            if (response.ok) {
                toast(successMessage);
            } else {
                toast.error(await getErrorMessage(response));
            }
        } catch {
            toast.error(await getErrorMessage());
        }

        await getAccount().catch(() => undefined);

        setIsPending(false);
    };

    const handleCancel = () =>
        sendRequest(
            '/api/account/email-change',
            'DELETE',
            'Email change has been canceled.',
            async () => 'Failed to cancel the email change.'
        );

    const handleResend = () =>
        sendRequest(
            '/api/account/email-change/resend',
            'POST',
            'Confirmation email has been sent.',
            async (response) => RESEND_FAILURE_MESSAGES[response ? await getEmailChangeFailure(response) : 'failed']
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
