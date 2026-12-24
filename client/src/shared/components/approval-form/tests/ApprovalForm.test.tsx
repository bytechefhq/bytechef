import {ResponseError} from '@/shared/middleware/platform/workflow/execution';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {fireEvent, render, screen} from '@testing-library/react';
import {MemoryRouter, Route, Routes, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const {handleSubmitMock, searchParamsState, useApprovalFormMock} = vi.hoisted(() => ({
    handleSubmitMock: vi.fn(),
    searchParamsState: {query: 'approved=true'},
    useApprovalFormMock: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useSearchParams: () => [new URLSearchParams(searchParamsState.query), vi.fn()],
}));

vi.mock('@/shared/hooks/useApprovalForm', () => ({
    default: useApprovalFormMock,
}));

vi.mock('@/components/ui/form', () => ({
    Form: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/shared/components/form/renderFormField', () => ({
    renderFormField: (_form: unknown, _input: unknown, name: string) => <div data-testid={`field-${name}`} />,
}));

import ApprovalForm from '../ApprovalForm';

const formStub = {
    getValues: () => ({}),
    handleSubmit: (onValid: (values: Record<string, unknown>) => void) => () => onValid({}),
};

const returnFromHook = (overrides: Record<string, unknown>) => ({
    approved: null,
    definition: {},
    error: null,
    form: formStub,
    handleSubmit: handleSubmitMock,
    loading: false,
    pauseDelayed: false,
    submitError: null,
    submitted: false,
    submitting: false,
    uiDefinition: {description: '', inputs: [], title: 'Approve budget'},
    ...overrides,
});

describe('ApprovalForm', () => {
    beforeEach(() => {
        searchParamsState.query = 'approved=true';
        handleSubmitMock.mockReset();
        useApprovalFormMock.mockReset();
    });

    it('does NOT submit on load for a one-click ?approved= link — only on the Confirm click', () => {
        useApprovalFormMock.mockReturnValue(returnFromHook({}));

        render(<ApprovalForm id="abc123" />);

        expect(handleSubmitMock).not.toHaveBeenCalled();

        const confirmButton = screen.getByRole('button', {name: 'Confirm approval'});

        fireEvent.click(confirmButton);

        expect(handleSubmitMock).toHaveBeenCalledTimes(1);
        expect(handleSubmitMock.mock.calls[0][1]).toBe(true);
    });

    it('explains why the viewer cannot approve and still lets them discard', () => {
        searchParamsState.query = '';

        useApprovalFormMock.mockReturnValue(returnFromHook({}));

        render(<ApprovalForm approveDisabledReason="You started this run." id="abc123" />);

        expect(screen.getByText('You started this run.')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeDisabled();

        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        expect(handleSubmitMock).toHaveBeenCalledWith(expect.anything(), false);
    });

    it('disables the one-click confirmation when the viewer cannot approve', () => {
        useApprovalFormMock.mockReturnValue(returnFromHook({}));

        render(<ApprovalForm approveDisabledReason="You started this run." id="abc123" />);

        expect(screen.getByRole('button', {name: 'Confirm approval'})).toBeDisabled();
        expect(screen.getByText('You started this run.')).toBeInTheDocument();
    });

    it('ignores the ?approved= shortcut when the approval has form fields', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                uiDefinition: {description: '', inputs: [{fieldName: 'amount', fieldType: 0}], title: 'Approve budget'},
            })
        );

        render(<ApprovalForm id="abc123" />);

        expect(screen.queryByRole('button', {name: 'Confirm approval'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Approve'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Discard'})).toBeInTheDocument();
        expect(handleSubmitMock).not.toHaveBeenCalled();
    });

    it('suppresses the built-in comment box when a user-defined "comment" field exists', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                uiDefinition: {
                    description: '',
                    inputs: [{fieldName: 'comment', fieldType: 0}],
                    title: 'Approve budget',
                },
            })
        );

        render(<ApprovalForm id="abc123" />);

        expect(screen.queryByLabelText('Comment (optional)')).not.toBeInTheDocument();
    });

    it('binds each one-click form comment label to its own textarea when several forms render', () => {
        useApprovalFormMock.mockReturnValue(returnFromHook({}));

        render(
            <>
                <ApprovalForm id="first" />

                <ApprovalForm id="second" />
            </>
        );

        const [firstComment, secondComment] = screen.getAllByLabelText('Comment (optional)');

        expect(firstComment.tagName).toBe('TEXTAREA');
        expect(secondComment.tagName).toBe('TEXTAREA');
        expect(firstComment).not.toBe(secondComment);
    });

    it('binds each form comment label to its own textarea when several forms with fields render', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                uiDefinition: {description: '', inputs: [{fieldName: 'amount', fieldType: 0}], title: 'Approve budget'},
            })
        );

        render(
            <>
                <ApprovalForm id="first" />

                <ApprovalForm id="second" />
            </>
        );

        const [firstComment, secondComment] = screen.getAllByLabelText('Comment (optional)');

        expect(firstComment.tagName).toBe('TEXTAREA');
        expect(secondComment.tagName).toBe('TEXTAREA');
        expect(firstComment).not.toBe(secondComment);
    });

    it('says the request is still open while the run has not paused for it', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                definition: undefined,
                loading: true,
                pauseDelayed: true,
                uiDefinition: null,
            })
        );

        render(<ApprovalForm id="abc123" />);

        expect(screen.getByRole('heading', {name: 'Waiting for the run'})).toBeInTheDocument();
        expect(screen.getByText(/This request is still open/)).toBeInTheDocument();
        expect(screen.queryByText('Form no longer available')).not.toBeInTheDocument();
    });

    it('says the form is no longer available when the approval is over', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                definition: undefined,
                error: new ResponseError(new Response(null, {status: 404})),
                uiDefinition: null,
            })
        );

        render(<ApprovalForm id="abc123" />);

        expect(screen.getByRole('heading', {name: 'Form no longer available'})).toBeInTheDocument();
    });

    it('renders a submit error inline without unmounting the form', () => {
        useApprovalFormMock.mockReturnValue(
            returnFromHook({submitError: 'This approval has expired or was already resolved.'})
        );

        render(<ApprovalForm id="abc123" />);

        expect(screen.getByRole('alert')).toHaveTextContent('expired');
        expect(screen.getByRole('button', {name: 'Confirm approval'})).toBeInTheDocument();
    });

    it('shows a loading state while the form definition loads', () => {
        useApprovalFormMock.mockReturnValue(returnFromHook({loading: true}));

        render(<ApprovalForm id="abc123" />);

        expect(screen.getByRole('status')).toHaveTextContent('Loading form...');
    });

    it('confirms a one-click discard link with the trimmed comment', () => {
        searchParamsState.query = 'approved=false';

        useApprovalFormMock.mockReturnValue(returnFromHook({}));

        render(<ApprovalForm id="abc123" />);

        expect(screen.getByText('Confirm to discard this request.')).toBeInTheDocument();

        fireEvent.change(screen.getByLabelText('Comment (optional)'), {target: {value: '  wrong vendor '}});
        fireEvent.click(screen.getByRole('button', {name: 'Confirm discard'}));

        expect(handleSubmitMock).toHaveBeenCalledWith({comment: 'wrong vendor'}, false);
    });

    it('submits the form values with the comment on approve and on discard', () => {
        const formValues = {amount: '5'};

        useApprovalFormMock.mockReturnValue(
            returnFromHook({
                form: {
                    getValues: () => formValues,
                    handleSubmit: (onValid: (values: Record<string, unknown>) => void) => () => onValid(formValues),
                },
                uiDefinition: {description: '', inputs: [{fieldName: 'amount', fieldType: 0}], title: 'Approve budget'},
            })
        );

        render(<ApprovalForm id="abc123" />);

        fireEvent.change(screen.getByLabelText('Comment (optional)'), {target: {value: 'looks fine'}});
        fireEvent.click(screen.getByRole('button', {name: 'Approve'}));
        fireEvent.click(screen.getByRole('button', {name: 'Discard'}));

        expect(handleSubmitMock).toHaveBeenNthCalledWith(1, {amount: '5', comment: 'looks fine'}, true);
        expect(handleSubmitMock).toHaveBeenNthCalledWith(2, {amount: '5', comment: 'looks fine'}, false);
    });

    describe('for a form', () => {
        const formDefinition = {
            description: '',
            inputs: [{fieldName: 'name', fieldType: 0}],
            title: 'Order details',
        };

        it('shows Send for a form', () => {
            searchParamsState.query = '';

            useApprovalFormMock.mockReturnValue(
                returnFromHook({answering: true, formRequest: true, uiDefinition: formDefinition})
            );

            render(<ApprovalForm id="abc123" />);

            expect(screen.getByRole('button', {name: 'Send'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Send answer'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Discard'})).not.toBeInTheDocument();
        });

        it('sends the values without a decision', () => {
            searchParamsState.query = '';

            useApprovalFormMock.mockReturnValue(
                returnFromHook({answering: true, formRequest: true, uiDefinition: formDefinition})
            );

            render(<ApprovalForm id="abc123" />);

            fireEvent.click(screen.getByRole('button', {name: 'Send'}));

            expect(handleSubmitMock).toHaveBeenCalledWith({});
        });

        it('confirms that the form was sent', () => {
            useApprovalFormMock.mockReturnValue(
                returnFromHook({answering: true, formRequest: true, submitted: true, uiDefinition: formDefinition})
            );

            render(<ApprovalForm id="abc123" />);

            expect(screen.getByRole('status')).toHaveTextContent('Your response has been sent.');
        });
    });

    describe('for a question', () => {
        const questionDefinition = {
            description: '',
            inputs: [{fieldName: 'question_0', fieldType: 0}],
            title: 'Which region?',
        };

        it('shows only Send answer for a question', () => {
            searchParamsState.query = '';

            useApprovalFormMock.mockReturnValue(returnFromHook({answering: true, uiDefinition: questionDefinition}));

            render(<ApprovalForm id="abc123" />);

            expect(screen.getByRole('button', {name: 'Send answer'})).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Approve'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Discard'})).not.toBeInTheDocument();
            expect(screen.queryByLabelText('Comment (optional)')).not.toBeInTheDocument();
        });

        it('ignores the approved link parameter for a question', () => {
            searchParamsState.query = 'approved=true';

            useApprovalFormMock.mockReturnValue(
                returnFromHook({answering: true, uiDefinition: {...questionDefinition, inputs: []}})
            );

            render(<ApprovalForm id="abc123" />);

            expect(screen.queryByRole('button', {name: 'Confirm approval'})).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Send answer'})).toBeInTheDocument();
        });

        it('sends the answers without a decision', () => {
            searchParamsState.query = '';

            const formValues = {question_0: 'option_1'};

            useApprovalFormMock.mockReturnValue(
                returnFromHook({
                    answering: true,
                    form: {
                        getValues: () => formValues,
                        handleSubmit: (onValid: (values: Record<string, unknown>) => void) => () => onValid(formValues),
                    },
                    uiDefinition: questionDefinition,
                })
            );

            render(<ApprovalForm id="abc123" />);

            fireEvent.click(screen.getByRole('button', {name: 'Send answer'}));

            expect(handleSubmitMock).toHaveBeenCalledWith(formValues);
        });

        it('shows why the answer was refused', () => {
            searchParamsState.query = '';

            useApprovalFormMock.mockReturnValue(
                returnFromHook({
                    answering: true,
                    submitError: 'Answer at least one question.',
                    uiDefinition: questionDefinition,
                })
            );

            render(<ApprovalForm id="abc123" />);

            expect(screen.getByRole('alert')).toHaveTextContent('Answer at least one question.');
        });

        it('confirms that the answer was sent', () => {
            useApprovalFormMock.mockReturnValue(
                returnFromHook({answering: true, submitted: true, uiDefinition: questionDefinition})
            );

            render(<ApprovalForm id="abc123" />);

            expect(screen.getByRole('heading', {name: 'Answer sent'})).toBeInTheDocument();
            expect(screen.queryByText('Discarded')).not.toBeInTheDocument();
        });
    });

    describe('for a restricted request', () => {
        const CurrentLocation = () => {
            const {pathname, search} = useLocation();

            return <div data-testid="location">{`${pathname}${search}`}</div>;
        };

        const renderAt = (path: string, props: {formUrl?: string; inChat?: boolean} = {}) =>
            render(
                <QueryClientProvider client={new QueryClient()}>
                    <MemoryRouter initialEntries={[path]}>
                        <Routes>
                            <Route element={<ApprovalForm id="abc" {...props} />} path="/resume/:id" />

                            <Route element={<CurrentLocation />} path="/login" />
                        </Routes>
                    </MemoryRouter>
                </QueryClientProvider>
            );

        const refusedFromHook = (accessProblem: string) =>
            returnFromHook({accessProblem, definition: undefined, error: new Error('refused'), uiDefinition: null});

        it('sends a signed-out person to the sign-in page and back', () => {
            useApprovalFormMock.mockReturnValue(refusedFromHook('SIGN_IN_REQUIRED'));

            renderAt('/resume/abc?approved=true');

            expect(screen.getByTestId('location')).toHaveTextContent(
                `/login?redirect=${encodeURIComponent('/resume/abc?approved=true')}`
            );
        });

        it('sends a person whose session ended before the answer to the sign-in page', () => {
            useApprovalFormMock.mockReturnValue(returnFromHook({accessProblem: 'SIGN_IN_REQUIRED'}));

            renderAt('/resume/abc');

            expect(screen.getByTestId('location')).toHaveTextContent(
                `/login?redirect=${encodeURIComponent('/resume/abc')}`
            );
        });

        it('says you cannot answer when not on the list', () => {
            useApprovalFormMock.mockReturnValue(refusedFromHook('NOT_ALLOWED'));

            renderAt('/resume/abc?approved=true');

            expect(
                screen.getByText("You can't answer this. Ask the person who set it up for access.")
            ).toBeInTheDocument();
            expect(screen.queryByText('Form no longer available')).not.toBeInTheDocument();
            expect(screen.queryByRole('button')).not.toBeInTheDocument();
        });

        it('links a refused person to the sign-in page with the way back', () => {
            useApprovalFormMock.mockReturnValue(refusedFromHook('NOT_ALLOWED'));

            renderAt('/resume/abc?approved=true');

            expect(screen.getByRole('link', {name: 'Sign in with another account'})).toHaveAttribute(
                'href',
                `/login?redirect=${encodeURIComponent('/resume/abc?approved=true')}`
            );
            expect(screen.queryByTestId('location')).not.toBeInTheDocument();
        });

        it('does not offer another account in a chat card', () => {
            useApprovalFormMock.mockReturnValue(refusedFromHook('NOT_ALLOWED'));

            renderAt('/resume/abc', {formUrl: 'https://example.com/resume/abc', inChat: true});

            expect(screen.queryByRole('link', {name: 'Sign in with another account'})).not.toBeInTheDocument();
        });

        it.each(['NOT_ALLOWED', 'SIGN_IN_REQUIRED'])('links the form from a chat card on %s', (accessProblem) => {
            useApprovalFormMock.mockReturnValue(refusedFromHook(accessProblem));

            renderAt('/resume/abc', {formUrl: 'https://example.com/resume/abc', inChat: true});

            expect(screen.queryByTestId('location')).not.toBeInTheDocument();
            expect(screen.getByRole('link', {name: 'Open the approval form'})).toHaveAttribute(
                'href',
                'https://example.com/resume/abc'
            );
        });
    });
});
