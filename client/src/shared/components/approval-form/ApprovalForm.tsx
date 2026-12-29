import Button from '@/components/Button/Button';
import {Form} from '@/components/ui/form';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {buildLoginPath} from '@/shared/auth/login-redirect-utils';
import {NOT_ALLOWED_MESSAGE, NOT_LISTED_MESSAGE} from '@/shared/components/ai-chat/approvalResolutionContext';
import {renderFormField} from '@/shared/components/form/renderFormField';
import useApprovalForm from '@/shared/hooks/useApprovalForm';
import {ApprovalForm as ApprovalFormType} from '@/shared/middleware/platform/workflow/execution';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useQueryClient} from '@tanstack/react-query';
import {type MouseEvent, useEffect, useId, useState} from 'react';
import {Link, Navigate, useLocation, useNavigate, useSearchParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

const SignInRedirect = () => {
    const location = useLocation();

    return <Navigate replace to={buildLoginPath(location)} />;
};

const SwitchAccountLink = () => {
    const logout = useAuthenticationStore((state) => state.logout);

    const queryClient = useQueryClient();

    const location = useLocation();
    const navigate = useNavigate();

    const loginPath = buildLoginPath(location);

    const handleClick = async (event: MouseEvent<HTMLAnchorElement>) => {
        event.preventDefault();

        await queryClient.cancelQueries();

        await logout();

        queryClient.clear();

        void navigate(loginPath, {replace: true});
    };

    return (
        <Link className="underline" onClick={handleClick} to={loginPath}>
            Sign in with another account
        </Link>
    );
};

interface ApprovalFormPropsI {
    answerHandler?: (data: Record<string, unknown>) => Promise<void>;
    approvalForm?: ApprovalFormType;
    approveDisabledReason?: string;
    disabled?: boolean;
    formUrl?: string;
    id: string | undefined;
    inChat?: boolean;
    onSubmitted?: (approved?: boolean) => void;
    setDocumentTitle?: boolean;
    showHeader?: boolean;

    submitHandler?: (data: Record<string, unknown>, approved: boolean) => Promise<void>;
}

export default function ApprovalForm({
    answerHandler,
    approvalForm,
    approveDisabledReason,
    disabled = false,
    formUrl,
    id,
    inChat = false,
    onSubmitted,
    setDocumentTitle = false,
    showHeader = true,
    submitHandler,
}: ApprovalFormPropsI) {
    const [comment, setComment] = useState('');

    const commentFieldId = useId();

    const {
        accessProblem,
        answering,
        approved,
        definition,
        error,
        form,
        formRequest,
        handleSubmit,
        loading,
        pauseDelayed,
        submitError,
        submitted,
        submitting,
        uiDefinition,
    } = useApprovalForm(id, {
        answerOverride: answerHandler,
        approvalForm,
        inChat,
        onSubmitted,
        submitOverride: submitHandler,
    });

    const [searchParams] = useSearchParams();
    const approvedParam = searchParams.get('approved');
    const presetApproved = answering
        ? null
        : approvedParam === 'true'
          ? true
          : approvedParam === 'false'
            ? false
            : null;

    const hasCommentField = answering || !!uiDefinition?.inputs?.some((formInput) => formInput.fieldName === 'comment');

    const withComment = (values: Record<string, unknown>) => {
        const trimmedComment = comment.trim();

        return trimmedComment && !hasCommentField ? {...values, comment: trimmedComment} : values;
    };

    useEffect(() => {
        if (!setDocumentTitle) {
            return;
        }

        const formTitle = uiDefinition?.title;

        document.title = formTitle ? `ByteChef - ${formTitle}` : 'ByteChef';

        return () => {
            document.title = 'ByteChef';
        };
    }, [setDocumentTitle, uiDefinition?.title]);

    if (pauseDelayed) {
        return (
            <div className="p-6 text-center" role="status">
                <h2 className="text-lg font-semibold tracking-tight">Waiting for the run</h2>

                <p className="mt-2 text-sm text-muted-foreground">
                    This request is still open, but the run is still working or waiting for another step. The form
                    appears here as soon as the run pauses for it.
                </p>
            </div>
        );
    }

    if (loading) {
        return (
            <div className="p-6 text-center text-sm text-muted-foreground" role="status">
                Loading form...
            </div>
        );
    }

    if (accessProblem === 'SIGN_IN_REQUIRED' && !inChat) {
        return <SignInRedirect />;
    }

    if (accessProblem) {
        return (
            <div className="p-6 text-center text-sm text-muted-foreground" role="alert">
                {inChat ? NOT_ALLOWED_MESSAGE : NOT_LISTED_MESSAGE}

                {!inChat && (
                    <div className="mt-2">
                        <SwitchAccountLink />
                    </div>
                )}

                {inChat && formUrl && (
                    <>
                        {' '}
                        <a className="underline" href={formUrl} rel="noreferrer" target="_blank">
                            Open the approval form
                        </a>
                    </>
                )}
            </div>
        );
    }

    if (error || !uiDefinition || !definition) {
        return (
            <div className="p-6 text-center">
                <h2 className="text-lg font-semibold tracking-tight">Form no longer available</h2>

                <p className="mt-2 text-sm text-muted-foreground">
                    This approval form is no longer available. It may have already been submitted, expired, or the link
                    is invalid.
                </p>
            </div>
        );
    }

    if (submitted && answering) {
        return (
            <div className="p-6 text-center" role="status">
                <h2 className="text-lg font-semibold tracking-tight">{formRequest ? 'Sent' : 'Answer sent'}</h2>

                <p className="mt-2 text-sm text-muted-foreground">
                    {formRequest ? 'Your response has been sent.' : 'Your answer has been sent.'}
                </p>
            </div>
        );
    }

    if (submitted) {
        return (
            <div className="p-6 text-center" role="status">
                <h2 className="text-lg font-semibold tracking-tight">{approved ? 'Approved' : 'Discarded'}</h2>

                <p className="mt-2 text-sm text-muted-foreground">
                    {approved ? 'Your approval has been submitted.' : 'The request has been discarded.'}
                </p>
            </div>
        );
    }

    if (presetApproved !== null && !uiDefinition.inputs?.length) {
        return (
            <div className="mx-auto max-w-md p-6 text-center">
                <h2 className="text-lg font-semibold tracking-tight">{uiDefinition.title || 'Approval requested'}</h2>

                {uiDefinition.description && (
                    <p className="mt-1 text-sm whitespace-pre-line text-muted-foreground">{uiDefinition.description}</p>
                )}

                <p className={twMerge('mt-1 text-sm text-muted-foreground', uiDefinition.description && 'mt-3')}>
                    {presetApproved ? 'Confirm to approve this request.' : 'Confirm to discard this request.'}
                </p>

                {!hasCommentField && (
                    <div className="mt-4 space-y-2 text-left">
                        <Label htmlFor={commentFieldId}>Comment (optional)</Label>

                        <Textarea
                            id={commentFieldId}
                            onChange={(event) => setComment(event.target.value)}
                            placeholder="Add a note for the requester — included whether you approve or discard."
                            value={comment}
                        />
                    </div>
                )}

                {presetApproved && approveDisabledReason && (
                    <p className="mt-4 text-sm text-muted-foreground">{approveDisabledReason}</p>
                )}

                {submitError && (
                    <p className="mt-4 text-sm text-destructive" role="alert">
                        {submitError}
                    </p>
                )}

                <Button
                    className="mt-6"
                    disabled={submitting || (presetApproved && !!approveDisabledReason)}
                    onClick={() => handleSubmit(withComment({}), presetApproved)}
                    type="button"
                    variant={presetApproved ? 'default' : 'outline'}
                >
                    {submitting ? 'Submitting...' : presetApproved ? 'Confirm approval' : 'Confirm discard'}
                </Button>
            </div>
        );
    }

    return (
        <div className="w-full">
            {showHeader && (
                <div className="mb-6">
                    <h2 className="text-lg font-semibold tracking-tight">{uiDefinition.title}</h2>

                    {uiDefinition.description && (
                        <p className="mt-2 text-sm whitespace-pre-line text-muted-foreground">
                            {uiDefinition.description}
                        </p>
                    )}
                </div>
            )}

            <Form {...form}>
                <form
                    onSubmit={(event) => {
                        event.preventDefault();
                    }}
                >
                    <fieldset className="min-w-0 space-y-6 border-0" disabled={disabled}>
                        {uiDefinition.inputs?.length ? (
                            uiDefinition.inputs.map((formInput, idx) => {
                                const name = formInput.fieldName || `field_${idx}`;

                                return <div key={name}>{renderFormField(form, formInput, name)}</div>;
                            })
                        ) : (
                            <p className="text-sm text-muted-foreground">No inputs defined.</p>
                        )}

                        {!hasCommentField && (
                            <div className="space-y-2">
                                <Label htmlFor={commentFieldId}>Comment (optional)</Label>

                                <Textarea
                                    id={commentFieldId}
                                    onChange={(event) => setComment(event.target.value)}
                                    placeholder="Add a note for the requester — included whether you approve or discard."
                                    value={comment}
                                />
                            </div>
                        )}

                        {!answering && approveDisabledReason && (
                            <p className="text-sm text-muted-foreground">{approveDisabledReason}</p>
                        )}

                        {submitError && !disabled && (
                            <p className="text-sm text-destructive" role="alert">
                                {submitError}

                                {formUrl && submitError === NOT_ALLOWED_MESSAGE && (
                                    <>
                                        {' '}
                                        <a className="underline" href={formUrl} rel="noreferrer" target="_blank">
                                            Open the approval form
                                        </a>
                                    </>
                                )}
                            </p>
                        )}

                        {answering ? (
                            <div className="mt-4 flex gap-3">
                                <Button
                                    disabled={submitting}
                                    onClick={form.handleSubmit((values) => handleSubmit(values))}
                                    type="button"
                                >
                                    {submitting ? 'Sending...' : formRequest ? 'Send' : 'Send answer'}
                                </Button>
                            </div>
                        ) : (
                            <div className="mt-4 flex gap-3">
                                <Button
                                    disabled={submitting || !!approveDisabledReason}
                                    onClick={form.handleSubmit((values) => handleSubmit(withComment(values), true))}
                                    type="button"
                                >
                                    {submitting ? 'Submitting...' : 'Approve'}
                                </Button>

                                <Button
                                    disabled={submitting}
                                    onClick={() => handleSubmit(withComment(form.getValues()), false)}
                                    type="button"
                                    variant="outline"
                                >
                                    {submitting ? 'Submitting...' : 'Discard'}
                                </Button>
                            </div>
                        )}
                    </fieldset>
                </form>
            </Form>
        </div>
    );
}
