import {FieldType} from '@/shared/constants';
import {ApprovalFormFromJSON, ResponseError} from '@/shared/middleware/platform/workflow/execution';
import {SignInRequiredError} from '@/shared/mutations/platform/resumeJobs.mutations';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';

const {mutateAsyncMock, resumeJobMutationState, useGetApprovalFormQueryMock} = vi.hoisted(() => ({
    mutateAsyncMock: vi.fn(),
    resumeJobMutationState: {error: null as Error | null, isPending: false, isSuccess: false},
    useGetApprovalFormQueryMock: vi.fn(),
}));

vi.mock('@/shared/queries/platform/approvalForms.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/platform/approvalForms.queries')>()),
    useGetApprovalFormQuery: useGetApprovalFormQueryMock,
}));

vi.mock('@/shared/mutations/platform/resumeJobs.mutations', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/mutations/platform/resumeJobs.mutations')>()),
    useResumeJobMutation: () => ({...resumeJobMutationState, mutateAsync: mutateAsyncMock}),
}));

import {MAX_APPROVAL_FILE_SIZE} from '@/shared/util/approval-form-files';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useApprovalForm, {toAnswerValues, toSubmittedValues} from '../useApprovalForm';

describe('toAnswerValues', () => {
    it('trims free text and sends the value of a choice unchanged', () => {
        const answerValues = toAnswerValues(
            [
                {fieldName: 'email', fieldType: FieldType.EMAIL_INPUT},
                {fieldName: 'note', fieldType: FieldType.TEXTAREA},
                {fieldName: 'priority', fieldType: FieldType.RADIO},
                {fieldName: 'reason', fieldType: FieldType.INPUT},
                {fieldName: 'region', fieldType: FieldType.SELECT},
                {fieldName: 'source', fieldType: FieldType.HIDDEN_FIELD},
            ],
            {
                email: ' ana@example.com ',
                note: ' Snow ',
                priority: ' urgent ',
                reason: '   ',
                region: ' EU ',
                source: ' form ',
            }
        );

        expect(answerValues).toEqual({
            email: 'ana@example.com',
            note: 'Snow',
            priority: ' urgent ',
            region: ' EU ',
            source: ' form ',
        });
    });

    it('leaves out a choice that was not made', () => {
        expect(toAnswerValues([{fieldName: 'region', fieldType: FieldType.SELECT}], {region: ''})).toEqual({});
    });
});

describe('toSubmittedValues', () => {
    it('submits a number input as a number', () => {
        const submittedValues = toSubmittedValues(
            [
                {fieldName: 'amount', fieldType: FieldType.NUMBER_INPUT},
                {fieldName: 'price', fieldType: FieldType.NUMBER_INPUT},
            ],
            {amount: '7', price: ' 7.5 '}
        );

        expect(submittedValues).toEqual({amount: 7, price: 7.5});
    });

    it('omits an empty number input and keeps an unparseable one for the server to reject', () => {
        const submittedValues = toSubmittedValues(
            [
                {fieldName: 'amount', fieldType: FieldType.NUMBER_INPUT},
                {fieldName: 'count', fieldType: FieldType.NUMBER_INPUT},
            ],
            {amount: '', count: 'seven'}
        );

        expect(submittedValues).toEqual({count: 'seven'});
    });

    it('leaves the values of other inputs untouched', () => {
        const submittedValues = toSubmittedValues(
            [
                {fieldName: 'reason', fieldType: FieldType.INPUT},
                {fieldName: 'amount', fieldType: FieldType.NUMBER_INPUT},
            ],
            {amount: 3, comment: 'ok', reason: '42'}
        );

        expect(submittedValues).toEqual({amount: 3, comment: 'ok', reason: '42'});
    });
});

describe('useApprovalForm', () => {
    const definition = {
        environmentId: 1,
        formDescription: 'Spend approval',
        formTitle: 'Approve budget',
        inputs: [
            {defaultValue: '5', fieldName: 'amount', fieldType: FieldType.NUMBER_INPUT},
            {defaultValue: 1, fieldName: 'urgent', fieldType: FieldType.CHECKBOX},
            {defaultValue: '<b>note</b>', fieldName: 'note', fieldType: FieldType.CUSTOM_HTML},
        ],
    };

    beforeEach(() => {
        mutateAsyncMock.mockReset();
        resumeJobMutationState.error = null;
        resumeJobMutationState.isPending = false;
        resumeJobMutationState.isSuccess = false;
        useGetApprovalFormQueryMock.mockReset();
        useGetApprovalFormQueryMock.mockReturnValue({data: definition, error: null, isLoading: false});
    });

    it('reports a delayed pause only after the first quick attempts', () => {
        const failureReason = new ResponseError(new Response(null, {status: 409}));

        useGetApprovalFormQueryMock.mockReturnValue({
            data: undefined,
            error: null,
            failureCount: 4,
            failureReason,
            isLoading: true,
        });

        const {rerender, result} = renderHook(() => useApprovalForm('abc123'));

        expect(result.current.pauseDelayed).toBe(false);

        useGetApprovalFormQueryMock.mockReturnValue({
            data: undefined,
            error: null,
            failureCount: 5,
            failureReason,
            isLoading: true,
        });

        rerender();

        expect(result.current.pauseDelayed).toBe(true);
    });

    it('uses a form it is given instead of fetching it', () => {
        useGetApprovalFormQueryMock.mockReturnValue({data: undefined, error: null, isLoading: false});

        const approvalForm = ApprovalFormFromJSON(definition);

        const {result} = renderHook(() => useApprovalForm('abc123', {approvalForm}));

        expect(useGetApprovalFormQueryMock).toHaveBeenLastCalledWith('abc123', false);
        expect(result.current.uiDefinition?.inputs).toHaveLength(3);
        expect(result.current.form.getValues()).toEqual({amount: '5', urgent: true});
    });

    it('derives the ui definition and seeds the form defaults from the inputs', () => {
        const {result} = renderHook(() => useApprovalForm('abc123'));

        expect(result.current.uiDefinition).toEqual({
            description: 'Spend approval',
            environmentId: 1,
            environmentName: expect.any(String),
            inputs: definition.inputs,
            title: 'Approve budget',
        });
        expect(result.current.form.getValues()).toEqual({amount: '5', urgent: true});
    });

    it('falls back to a default title when the definition has none', () => {
        useGetApprovalFormQueryMock.mockReturnValue({data: {inputs: undefined}, error: null, isLoading: false});

        const {result} = renderHook(() => useApprovalForm('abc123'));

        expect(result.current.uiDefinition).toMatchObject({
            environmentName: null,
            inputs: [],
            title: 'Approval Request',
        });
    });

    it('resumes the job with the converted values and reports the decision', async () => {
        const onSubmitted = vi.fn();

        mutateAsyncMock.mockResolvedValue(undefined);

        const {result} = renderHook(() => useApprovalForm('abc123', {onSubmitted}));

        await act(async () => {
            await result.current.handleSubmit({amount: ' 12 '}, true);
        });

        expect(mutateAsyncMock).toHaveBeenCalledWith({approved: true, data: {amount: 12}, id: 'abc123'});
        expect(onSubmitted).toHaveBeenCalledWith(true);
        expect(result.current.approved).toBe(true);
    });

    it('keeps the decision unset and surfaces the mutation error when resuming fails', async () => {
        const onSubmitted = vi.fn();

        mutateAsyncMock.mockRejectedValue(new Error('gone'));
        resumeJobMutationState.error = new Error('Approval expired');

        const {result} = renderHook(() => useApprovalForm('abc123', {onSubmitted}));

        await act(async () => {
            await result.current.handleSubmit({}, false);
        });

        expect(onSubmitted).not.toHaveBeenCalled();
        expect(result.current.approved).toBeNull();
        expect(result.current.submitError).toBe('Approval expired');
    });

    it('does nothing without an approval id', async () => {
        const {result} = renderHook(() => useApprovalForm(undefined));

        await act(async () => {
            await result.current.handleSubmit({}, true);
        });

        expect(mutateAsyncMock).not.toHaveBeenCalled();
    });

    it('routes the decision through submitOverride instead of resuming the job', async () => {
        const onSubmitted = vi.fn();
        const submitOverride = vi.fn().mockResolvedValue(undefined);

        const {result} = renderHook(() => useApprovalForm('abc123', {onSubmitted, submitOverride}));

        await act(async () => {
            await result.current.handleSubmit({amount: '3'}, false);
        });

        expect(submitOverride).toHaveBeenCalledWith({amount: 3}, false);
        expect(mutateAsyncMock).not.toHaveBeenCalled();
        expect(onSubmitted).toHaveBeenCalledWith(false);
        expect(result.current.approved).toBe(false);
        expect(result.current.submitted).toBe(true);
        expect(result.current.submitting).toBe(false);
        expect(result.current.submitError).toBeNull();
    });

    it('sends a picked file with an approval and leaves it out of a discard', async () => {
        const submitOverride = vi.fn().mockResolvedValue(undefined);
        const invoice = new File(['hello'], 'invoice.txt');

        const {result} = renderHook(() => useApprovalForm('abc123', {submitOverride}));

        await act(async () => {
            await result.current.handleSubmit({invoice}, true);
        });

        expect(submitOverride).toHaveBeenLastCalledWith({invoice: {content: 'aGVsbG8=', name: 'invoice.txt'}}, true);

        await act(async () => {
            await result.current.handleSubmit({invoice}, false);
        });

        expect(submitOverride).toHaveBeenLastCalledWith({}, false);
    });

    it('refuses a file that is too large and clears the message on the next submission', async () => {
        const invoice = new File(['hello'], 'invoice.txt');

        Object.defineProperty(invoice, 'size', {value: MAX_APPROVAL_FILE_SIZE + 1});

        mutateAsyncMock.mockResolvedValue(undefined);

        const {result} = renderHook(() => useApprovalForm('abc123'));

        await act(async () => {
            await result.current.handleSubmit({invoice}, true);
        });

        expect(mutateAsyncMock).not.toHaveBeenCalled();
        expect(result.current.submitError).toBe('invoice.txt is too large. The limit is 10 MB.');
        expect(result.current.submitting).toBe(false);

        await act(async () => {
            await result.current.handleSubmit({invoice}, false);
        });

        expect(mutateAsyncMock).toHaveBeenCalledWith({approved: false, data: {}, id: 'abc123'});
        expect(result.current.submitError).toBeNull();
    });

    it('surfaces a submitOverride failure without marking the approval submitted', async () => {
        const submitOverride = vi.fn().mockRejectedValue(new Error('Already resolved'));

        const {result} = renderHook(() => useApprovalForm('abc123', {submitOverride}));

        await act(async () => {
            await result.current.handleSubmit({}, true);
        });

        expect(result.current.submitError).toBe('Already resolved');
        expect(result.current.submitted).toBe(false);
        expect(result.current.approved).toBeNull();
    });

    it('uses a generic message when submitOverride rejects with a non-error value', async () => {
        const submitOverride = vi.fn().mockRejectedValue('nope');

        const {result} = renderHook(() => useApprovalForm('abc123', {submitOverride}));

        await act(async () => {
            await result.current.handleSubmit({}, true);
        });

        expect(result.current.submitError).toBe('Failed to submit the approval.');
    });

    describe('for a question', () => {
        const questionDefinition = {
            formTitle: 'Which region?',
            inputs: [
                {fieldName: 'question_0', fieldType: FieldType.SELECT},
                {fieldName: 'question_0_other', fieldType: FieldType.INPUT},
                {fieldName: 'question_1', fieldType: FieldType.SELECT},
            ],
            requestKind: 'QUESTION',
        };

        beforeEach(() => {
            useGetApprovalFormQueryMock.mockReturnValue({data: questionDefinition, error: null, isLoading: false});
        });

        it('answers in place of deciding', () => {
            const {result} = renderHook(() => useApprovalForm('abc123'));

            expect(result.current.answering).toBe(true);
            expect(result.current.uiDefinition?.title).toBe('Which region?');
        });

        it('falls back to Question as the title', () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {inputs: [], requestKind: 'QUESTION'},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc123'));

            expect(result.current.uiDefinition?.title).toBe('Question');
        });

        it('posts the answers without approved', async () => {
            const onSubmitted = vi.fn();

            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123', {onSubmitted}));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_1'});
            });

            expect(mutateAsyncMock).toHaveBeenCalledTimes(1);
            expect(mutateAsyncMock.mock.calls[0][0]).toEqual({data: {question_0: 'option_1'}, id: 'abc123'});
            expect(mutateAsyncMock.mock.calls[0][0]).not.toHaveProperty('approved');
            expect(onSubmitted).toHaveBeenCalledWith();
            expect(result.current.approved).toBeNull();
        });

        it('does not post fields that were left empty', async () => {
            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({
                    question_0: '',
                    question_0_other: '  Eu west  ',
                    question_1: [],
                });
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {question_0_other: 'Eu west'}, id: 'abc123'});
        });

        it('refuses to send a question with no answer', async () => {
            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({question_0: '', question_0_other: '   ', question_1: []});
            });

            expect(mutateAsyncMock).not.toHaveBeenCalled();
            expect(result.current.submitError).toBe('Answer at least one question.');
        });

        it('clears the refusal once an answer is sent', async () => {
            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({question_0: ''});
            });

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_0'});
            });

            expect(result.current.submitError).toBeNull();
        });

        it('keeps the server error for another failure', async () => {
            mutateAsyncMock.mockRejectedValue(new Error('This question was already answered or has expired.'));
            resumeJobMutationState.error = new Error('This question was already answered or has expired.');

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_0'});
            });

            expect(result.current.submitError).toBe('This question was already answered or has expired.');
        });

        it('routes the answer through answerOverride instead of resuming the job', async () => {
            const answerOverride = vi.fn().mockResolvedValue(undefined);
            const onSubmitted = vi.fn();

            const {result} = renderHook(() => useApprovalForm('abc123', {answerOverride, onSubmitted}));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_0', question_0_other: ' '});
            });

            expect(answerOverride).toHaveBeenCalledExactlyOnceWith({question_0: 'option_0'});
            expect(mutateAsyncMock).not.toHaveBeenCalled();
            expect(onSubmitted).toHaveBeenCalledWith();
            expect(result.current.submitted).toBe(true);
            expect(result.current.submitError).toBeNull();
        });

        it('checks the answer before answerOverride and shows why it failed', async () => {
            const answerOverride = vi.fn().mockRejectedValue(new Error('Already answered'));

            const {result} = renderHook(() => useApprovalForm('abc123', {answerOverride}));

            await act(async () => {
                await result.current.handleSubmit({question_0: ''});
            });

            expect(answerOverride).not.toHaveBeenCalled();
            expect(result.current.submitError).toBe('Answer at least one question.');

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_0'});
            });

            expect(result.current.submitError).toBe('Already answered');
            expect(result.current.submitted).toBe(false);
        });

        it('does not hand the answer to a decision handler', async () => {
            const submitOverride = vi.fn().mockResolvedValue(undefined);

            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123', {submitOverride}));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_0'});
            });

            expect(submitOverride).not.toHaveBeenCalled();
            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {question_0: 'option_0'}, id: 'abc123'});
        });
    });

    describe('for a restricted request', () => {
        const loadFailure = (status: number) => ({
            data: undefined,
            error: new ResponseError(new Response(null, {status})),
            isLoading: false,
        });

        beforeEach(() => {
            authenticationStore.setState({authenticated: false});
        });

        it('asks for a sign-in when nobody is signed in', () => {
            useGetApprovalFormQueryMock.mockReturnValue(loadFailure(401));

            const {result} = renderHook(() => useApprovalForm('abc'));

            expect(result.current.accessProblem).toBe('SIGN_IN_REQUIRED');
        });

        it('refuses instead of asking again when the signed-in account does not count', () => {
            authenticationStore.setState({authenticated: true});
            useGetApprovalFormQueryMock.mockReturnValue(loadFailure(401));

            const {result} = renderHook(() => useApprovalForm('abc'));

            expect(result.current.accessProblem).toBe('NOT_ALLOWED');
        });

        it('refuses a person who is not on the list', () => {
            useGetApprovalFormQueryMock.mockReturnValue(loadFailure(403));

            const {result} = renderHook(() => useApprovalForm('abc'));

            expect(result.current.accessProblem).toBe('NOT_ALLOWED');
        });

        it('reports no access problem for other failures', () => {
            useGetApprovalFormQueryMock.mockReturnValue(loadFailure(404));

            const {result} = renderHook(() => useApprovalForm('abc'));

            expect(result.current.accessProblem).toBeNull();
        });

        it('answers at the signed-in address when the list is set', async () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {...definition, requestKind: 'QUESTION', respondentsRestricted: true},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc'));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_1'});
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {question_0: 'option_1'}, id: 'abc', signedIn: true});
        });

        it('decides at the signed-in address when the list is set', async () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {...definition, respondentsRestricted: true},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc'));

            await act(async () => {
                await result.current.handleSubmit({}, false);
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({approved: false, data: {}, id: 'abc', signedIn: true});
        });

        it('posts from a chat card as before', async () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {...definition, requestKind: 'QUESTION', respondentsRestricted: true},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc', {inChat: true}));

            await act(async () => {
                await result.current.handleSubmit({question_0: 'option_1'});
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {question_0: 'option_1'}, id: 'abc'});
        });

        it('asks for a new sign-in when the session ended before the answer', async () => {
            authenticationStore.setState({authenticated: true});
            mutateAsyncMock.mockRejectedValue(new SignInRequiredError());
            resumeJobMutationState.error = new SignInRequiredError();
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {...definition, respondentsRestricted: true},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc'));

            await act(async () => {
                await result.current.handleSubmit({}, true);
            });

            expect(authenticationStore.getState().authenticated).toBe(false);
            expect(result.current.accessProblem).toBe('SIGN_IN_REQUIRED');
        });
    });

    describe('for a form', () => {
        const formDefinition = {
            formTitle: 'Order details',
            inputs: [
                {fieldLabel: 'Name', fieldName: 'name', fieldType: FieldType.INPUT, required: true},
                {fieldName: 'notes', fieldType: FieldType.TEXTAREA},
            ],
            requestKind: 'FORM',
        };

        beforeEach(() => {
            useGetApprovalFormQueryMock.mockReturnValue({data: formDefinition, error: null, isLoading: false});
        });

        it('answers in place of deciding', () => {
            const {result} = renderHook(() => useApprovalForm('abc123'));

            expect(result.current.answering).toBe(true);
            expect(result.current.formRequest).toBe(true);
            expect(result.current.uiDefinition?.title).toBe('Order details');
        });

        it('does not treat a question as a form', () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {inputs: [], requestKind: 'QUESTION'},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc123'));

            expect(result.current.formRequest).toBe(false);
        });

        it('falls back to Form as the title', () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {inputs: [], requestKind: 'FORM'},
                error: null,
                isLoading: false,
            });

            const {result} = renderHook(() => useApprovalForm('abc123'));

            expect(result.current.uiDefinition?.title).toBe('Form');
        });

        it('posts the values without approved', async () => {
            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({name: 'Ada', notes: ''}, true);
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {name: 'Ada'}, id: 'abc123'});
            expect(mutateAsyncMock.mock.calls[0][0]).not.toHaveProperty('approved');
        });

        it('sends the content of a file', async () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {inputs: [{fieldName: 'contract', fieldType: FieldType.FILE_INPUT}], requestKind: 'FORM'},
                error: null,
                isLoading: false,
            });

            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({contract: new File(['hello'], 'contract.txt')});
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({
                data: {contract: {content: 'aGVsbG8=', name: 'contract.txt'}},
                id: 'abc123',
            });
        });

        it('refuses a form without a required field', async () => {
            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({name: '   ', notes: 'rush'});
            });

            expect(mutateAsyncMock).not.toHaveBeenCalled();
            expect(result.current.submitError).toBe('Name is required.');
        });

        it('sends a form whose fields are all optional without any answer', async () => {
            useGetApprovalFormQueryMock.mockReturnValue({
                data: {inputs: [{fieldName: 'notes', fieldType: FieldType.TEXTAREA}], requestKind: 'FORM'},
                error: null,
                isLoading: false,
            });

            mutateAsyncMock.mockResolvedValue(undefined);

            const {result} = renderHook(() => useApprovalForm('abc123'));

            await act(async () => {
                await result.current.handleSubmit({notes: ''});
            });

            expect(mutateAsyncMock).toHaveBeenCalledWith({data: {}, id: 'abc123'});
        });
    });

    it('still posts approved for an approval', async () => {
        mutateAsyncMock.mockResolvedValue(undefined);

        const {result} = renderHook(() => useApprovalForm('abc123'));

        expect(result.current.answering).toBe(false);

        await act(async () => {
            await result.current.handleSubmit({}, false);
        });

        expect(mutateAsyncMock).toHaveBeenCalledWith({approved: false, data: {}, id: 'abc123'});
    });
});
