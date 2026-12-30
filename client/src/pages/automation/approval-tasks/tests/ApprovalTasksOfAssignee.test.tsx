import {AUTHORITIES} from '@/shared/constants';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useWorkspaceStore} from '../../stores/useWorkspaceStore';
import ApprovalTasks from '../ApprovalTasks';

import type {UserI} from '@/shared/models/user.model';

const fetchMock = vi.fn();

const toResponse = (body: object) =>
    new Response(JSON.stringify(body), {headers: {'Content-Type': 'application/json'}, status: 200});

const getRequestedDocuments = () =>
    fetchMock.mock.calls
        .map(([, request]) => (request as RequestInit | undefined)?.body)
        .filter((body): body is string => typeof body === 'string');

describe('ApprovalTasks of an assignee', () => {
    beforeEach(() => {
        fetchMock.mockReset();

        fetchMock.mockImplementation(async (url: string, request?: RequestInit) => {
            if (url.includes('/responses')) {
                return toResponse({});
            }

            if (url.includes('/approval-form/')) {
                return toResponse({formTitle: 'Send the report?', inputs: [], respondentsRestricted: true});
            }

            const body = String(request?.body);

            if (body.includes('query approvalTaskDecisionRoute')) {
                return toResponse({data: {approvalTask: {decisionRoute: 'FORM', id: '5'}}});
            }

            if (body.includes('query approvalTasks')) {
                return toResponse({
                    data: {
                        approvalTasks: [
                            {
                                assigneeId: '7',
                                createdDate: '2026-12-29T10:00:00Z',
                                id: '5',
                                jobResumeId: 'token',
                                name: 'Send the report?',
                                priority: 'MEDIUM',
                                status: 'OPEN',
                                version: 0,
                            },
                        ],
                    },
                });
            }

            return toResponse({data: {}});
        });

        vi.stubGlobal('fetch', fetchMock);

        authenticationStore.setState({
            account: {
                activated: true,
                authorities: [AUTHORITIES.USER],
                email: 'ana@example.com',
                id: 7,
                login: 'ana@example.com',
            } as unknown as UserI,
            authenticated: true,
        });

        useWorkspaceStore.setState({currentWorkspaceId: undefined});
    });

    afterEach(() => {
        vi.unstubAllGlobals();

        authenticationStore.setState({account: undefined, authenticated: false});
    });

    it('opens for a person without a workspace, who answers the request', async () => {
        const user = userEvent.setup();

        render(
            <MemoryRouter>
                <ApprovalTasks />
            </MemoryRouter>
        );

        await user.click(await screen.findByRole('heading', {name: 'Send the report?'}));

        expect((await screen.findAllByText('ana@example.com')).length).toBeGreaterThan(0);

        await user.click(await screen.findByRole('button', {name: 'Approve'}));

        await waitFor(() =>
            expect(fetchMock).toHaveBeenCalledWith(
                expect.stringContaining('/approval-form/token/responses'),
                expect.objectContaining({body: JSON.stringify({approved: true}), method: 'POST'})
            )
        );

        expect(getRequestedDocuments().some((body) => body.includes('query approvalTasks('))).toBe(true);
        expect(getRequestedDocuments().some((body) => body.includes('query users'))).toBe(false);
        expect(getRequestedDocuments().some((body) => body.includes('mutation'))).toBe(false);
    });
});
