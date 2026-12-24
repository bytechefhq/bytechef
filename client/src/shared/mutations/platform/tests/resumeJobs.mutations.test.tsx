import {act, createTestQueryClientWrapper, renderHook, resetAll} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {SignInRequiredError, useResumeJobMutation} from '../resumeJobs.mutations';

describe('useResumeJobMutation', () => {
    const fetchSpy = vi.fn<typeof fetch>();
    const originalFetch = global.fetch;

    beforeEach(() => {
        global.fetch = fetchSpy;
    });

    afterEach(() => {
        global.fetch = originalFetch;

        resetAll();
    });

    async function submitDecision(status: number, body: string | null = null) {
        fetchSpy.mockResolvedValue(new Response(body, {status}));

        const {result} = renderHook(() => useResumeJobMutation(), {wrapper: createTestQueryClientWrapper()});

        let submission: Promise<void> | undefined;

        act(() => {
            submission = result.current.mutateAsync({approved: true, data: {}, id: 'resume-1'});
        });

        return submission!;
    }

    it('posts the decision to the resume endpoint', async () => {
        await submitDecision(204);

        expect(fetchSpy).toHaveBeenCalledWith('/job/resume/resume-1', {
            body: JSON.stringify({approved: true}),
            headers: {'Content-Type': 'application/json'},
            method: 'POST',
        });
    });

    it('asks the user to try again when the workflow is still preparing', async () => {
        await expect(submitDecision(409)).rejects.toThrow('Still preparing — try again in a moment.');
    });

    it('tells the user the request stays open for an identified approver', async () => {
        await expect(submitDecision(403)).rejects.toThrow('It is still open');
    });

    it('says to open the form and sign in when the person is not allowed', async () => {
        await expect(submitDecision(403, JSON.stringify({title: 'Not allowed'}))).rejects.toThrow(
            "You can't answer this here. Open the form and sign in to answer."
        );
    });

    it('keeps the approver message for another refusal', async () => {
        await expect(submitDecision(403, JSON.stringify({title: 'Reviewer required'}))).rejects.toThrow(
            'It is still open'
        );
    });

    it('tells the user the workflow failed', async () => {
        await expect(submitDecision(422)).rejects.toThrow(
            'The workflow failed, so this decision can no longer be applied.'
        );
    });

    it('tells the user the approval can no longer be submitted when it is gone', async () => {
        await expect(submitDecision(410)).rejects.toThrow('has expired or was already resolved');
    });

    it('shows why the server rejected the form inputs', async () => {
        await expect(
            submitDecision(400, JSON.stringify({detail: "The approval form is incomplete: 'Reason' is required."}))
        ).rejects.toThrow("The approval form is incomplete: 'Reason' is required.");
    });

    it('reports the status of a rejection without details', async () => {
        await expect(submitDecision(400)).rejects.toThrow('Submission failed (HTTP 400).');
    });

    it('reports the status of any other failure', async () => {
        await expect(submitDecision(500)).rejects.toThrow('Submission failed (HTTP 500).');
    });

    describe('for an answer', () => {
        async function submitAnswer(status: number) {
            fetchSpy.mockResolvedValue(new Response(null, {status}));

            const {result} = renderHook(() => useResumeJobMutation(), {wrapper: createTestQueryClientWrapper()});

            let submission: Promise<void> | undefined;

            act(() => {
                submission = result.current.mutateAsync({data: {question_0: 'option_1'}, id: 'resume-1'});
            });

            return submission!;
        }

        it('posts the answer without approved', async () => {
            await submitAnswer(204);

            expect(fetchSpy).toHaveBeenCalledWith('/job/resume/resume-1', {
                body: JSON.stringify({question_0: 'option_1'}),
                headers: {'Content-Type': 'application/json'},
                method: 'POST',
            });
        });

        it('says that an answered request is closed', async () => {
            await expect(submitAnswer(410)).rejects.toThrow('This request was already answered or has expired.');
        });
    });

    describe('at the signed-in address', () => {
        async function submitAnswer(status: number, body: string | null = null) {
            fetchSpy.mockResolvedValue(new Response(body, {status}));

            const {result} = renderHook(() => useResumeJobMutation(), {wrapper: createTestQueryClientWrapper()});

            let submission: Promise<void> | undefined;

            act(() => {
                submission = result.current.mutateAsync({data: {question_0: 'option_1'}, id: 'abc', signedIn: true});
            });

            return submission!;
        }

        afterEach(() => {
            document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT';
        });

        it('posts to the signed-in address when the list is set', async () => {
            document.cookie = 'XSRF-TOKEN=token-1';

            await submitAnswer(204);

            expect(fetchSpy).toHaveBeenCalledTimes(1);
            expect(fetchSpy).toHaveBeenCalledWith('/api/platform/internal/approval-form/abc/responses', {
                body: JSON.stringify({question_0: 'option_1'}),
                headers: {'Content-Type': 'application/json', 'X-XSRF-TOKEN': 'token-1'},
                method: 'POST',
            });
        });

        it('posts to /job/resume when there is no list', async () => {
            await submitDecision(204);

            expect(fetchSpy).toHaveBeenCalledTimes(1);
            expect(fetchSpy.mock.calls[0][0]).toBe('/job/resume/resume-1');
        });

        it('reports that a sign-in is needed', async () => {
            await expect(submitAnswer(401)).rejects.toBeInstanceOf(SignInRequiredError);
        });

        it('says who to ask when the person is not on the list', async () => {
            await expect(submitAnswer(403, JSON.stringify({title: 'Not allowed'}))).rejects.toThrow(
                "You can't answer this. Ask the person who set it up for access."
            );
        });

        it('keeps the approver message for a rule approval', async () => {
            await expect(submitAnswer(403, JSON.stringify({title: 'Approver required'}))).rejects.toThrow(
                'It is still open'
            );
        });

        it('asks for a reload when the refusal says nothing about the request', async () => {
            await expect(submitAnswer(403)).rejects.toThrow('Reload the page and try again.');
        });

        it.each([
            [409, 'Still preparing'],
            [410, 'This request was already answered or has expired.'],
            [422, 'The workflow failed, so this decision can no longer be applied.'],
        ])('keeps the text of a %s', async (status, message) => {
            await expect(submitAnswer(status)).rejects.toThrow(message);
        });
    });
});
