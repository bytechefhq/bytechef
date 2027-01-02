import Button from '@/components/Button/Button';
import {Input} from '@/components/Input/Input';
import {Form, FormControl, FormDescription, FormField, FormItem, FormLabel, FormMessage} from '@/components/ui/form';
import AccountProfilePendingEmail from '@/pages/account/settings/AccountProfilePendingEmail';
import {useAccountStore} from '@/pages/account/settings/stores/useAccountStore';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {zodResolver} from '@hookform/resolvers/zod';
import {useEffect} from 'react';
import {useForm} from 'react-hook-form';
import {toast} from 'sonner';
import {z} from 'zod';
import {useShallow} from 'zustand/react/shallow';

export const formSchema = z.object({
    email: z.email().min(5, 'Email is required').max(191),
    firstName: z.string().min(1, 'First name is required'),
    lastName: z.string().min(1, 'Second name is required'),
});

const AccountProfileDetails = () => {
    const {reset, updateAccount, updateFailure, updateSuccess} = useAccountStore(
        useShallow((state) => ({
            reset: state.reset,
            updateAccount: state.updateAccount,
            updateFailure: state.updateFailure,
            updateSuccess: state.updateSuccess,
        }))
    );
    const {account, getAccount} = useAuthenticationStore(
        useShallow((state) => ({
            account: state.account,
            getAccount: state.getAccount,
        }))
    );

    const form = useForm<z.infer<typeof formSchema>>({
        defaultValues: {
            email: account?.email,
            firstName: account?.firstName,
            lastName: account?.lastName,
        },
        resolver: zodResolver(formSchema),
    });

    const {dirtyFields} = form.formState;

    const handleSubmit = async ({email, firstName, lastName}: z.infer<typeof formSchema>) => {
        let currentEmail: string | undefined = email;

        if (!dirtyFields.email) {
            try {
                const currentAccount = await getAccount();

                currentEmail = currentAccount?.email ?? email;
            } catch {
                toast.error('Failed to save your account. Try again.');

                return;
            }
        }

        updateAccount({
            ...account,
            email: currentEmail,
            firstName,
            lastName,
        });
    };

    useEffect(() => {
        return () => {
            reset();
        };

        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    useEffect(() => {
        if (updateSuccess) {
            toast('Account has been updated.');

            getAccount()
                .then((updatedAccount) => {
                    if (updatedAccount?.email) {
                        form.resetField('email', {defaultValue: updatedAccount.email});
                    }
                })
                .catch(() => toast.error('Failed to load your account. Reload the page.'));
        }

        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [updateSuccess]);

    useEffect(() => {
        if (updateFailure) {
            getAccount().catch(() => undefined);
        }

        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [updateFailure]);

    return (
        <div className="pb-12">
            <h2 className="text-base leading-7 font-semibold text-content-neutral-primary">Profile</h2>

            {account && (
                <Form {...form}>
                    <form className="mt-10 grid w-full gap-4" onSubmit={form.handleSubmit(handleSubmit)}>
                        <FormField
                            control={form.control}
                            name="firstName"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>First name</FormLabel>

                                    <FormControl>
                                        <Input placeholder="Max" {...field} />
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="lastName"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Last name</FormLabel>

                                    <FormControl>
                                        <Input placeholder="Robinson" {...field} />
                                    </FormControl>

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        <FormField
                            control={form.control}
                            name="email"
                            render={({field}) => (
                                <FormItem>
                                    <FormLabel>Email</FormLabel>

                                    <FormControl>
                                        <Input
                                            placeholder="m@example.com"
                                            readOnly={account.emailManaged}
                                            type="email"
                                            {...field}
                                        />
                                    </FormControl>

                                    {account.emailManaged && (
                                        <FormDescription>Your identity provider manages this email.</FormDescription>
                                    )}

                                    <FormMessage />
                                </FormItem>
                            )}
                        />

                        {account.pendingEmail && <AccountProfilePendingEmail pendingEmail={account.pendingEmail} />}

                        <div className="flex justify-end">
                            <Button label="Save" type="submit" />
                        </div>
                    </form>
                </Form>
            )}
        </div>
    );
};

export default AccountProfileDetails;
