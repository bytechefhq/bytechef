import {mockScrollIntoView, render, screen, stubMutation, userEvent, waitFor} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AppInstancePromotionTargetExtension from '../AppInstancePromotionTargetExtension';

const hoisted = vi.hoisted(() => ({
    useAppInstancePromotionSourceQueryMock: vi.fn(),
    useAppInstancePromotionTargetsQueryMock: vi.fn(),
    useAppInstanceVersionsQueryMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppInstancePromotionSourceQuery: hoisted.useAppInstancePromotionSourceQueryMock,
    useAppInstancePromotionTargetsQuery: hoisted.useAppInstancePromotionTargetsQueryMock,
    useAppInstanceVersionsQuery: hoisted.useAppInstanceVersionsQueryMock,
    useLinkAppInstancePromotionTargetMutation: vi.fn(),
}));

const {useLinkAppInstancePromotionTargetMutation} = await import('@/shared/middleware/graphql');

const linkMutation = stubMutation(vi.mocked(useLinkAppInstancePromotionTargetMutation));

const appVersions = [
    {id: '3', name: 'v3'},
    {id: '2', name: 'v2'},
];

const mockSource = (appInstance: Record<string, unknown>) => {
    hoisted.useAppInstancePromotionSourceQueryMock.mockReturnValue({
        data: {
            appInstance: {
                currentDeployment: null,
                id: '21',
                linkedInstances: [],
                pendingPromotion: null,
                ...appInstance,
            },
        },
        isLoading: false,
    });
};

const renderExtension = (onParametersChange = vi.fn()) => {
    render(
        <MemoryRouter>
            <AppInstancePromotionTargetExtension
                appInstanceId="21"
                onParametersChange={onParametersChange}
                targetEnvironmentId="2"
            />
        </MemoryRouter>
    );

    return onParametersChange;
};

describe('AppInstancePromotionTargetExtension', () => {
    beforeAll(() => {
        mockScrollIntoView();

        Element.prototype.hasPointerCapture = vi.fn(() => false);
        Element.prototype.setPointerCapture = vi.fn();
        Element.prototype.releasePointerCapture = vi.fn();
    });

    beforeEach(() => {
        vi.clearAllMocks();

        mockSource({});

        hoisted.useAppInstanceVersionsQueryMock.mockReturnValue({
            data: {appInstanceVersions: appVersions},
            isLoading: false,
        });

        hoisted.useAppInstancePromotionTargetsQueryMock.mockReturnValue({
            data: {appInstancePromotionTargets: [{environmentId: '2', id: '31', name: 'crm-prod', status: 'ACTIVE'}]},
            isLoading: false,
        });
    });

    it('shows the linked counterpart', () => {
        mockSource({
            linkedInstances: [
                {environmentId: '1', id: '30', name: 'crm-staging', status: 'ACTIVE'},
                {environmentId: '2', id: '31', name: 'crm-prod', status: 'ACTIVE'},
            ],
        });

        renderExtension();

        expect(screen.getByText('Linked instance')).toBeInTheDocument();
        expect(screen.getByText('crm-prod')).toBeInTheDocument();
        expect(screen.queryByText('Link an existing instance')).not.toBeInTheDocument();
        expect(screen.queryByText('crm-staging')).not.toBeInTheDocument();
    });

    it('offers link and create when there is none', () => {
        renderExtension();

        expect(screen.getByText('Link an existing instance')).toBeInTheDocument();
        expect(screen.getByText('Create a new instance')).toBeInTheDocument();
    });

    it('links an existing instance on confirm', async () => {
        renderExtension();

        await userEvent.click(screen.getByRole('combobox', {name: 'Instance to link'}));
        await userEvent.click(await screen.findByRole('option', {name: 'crm-prod'}));
        await userEvent.click(screen.getByRole('button', {name: 'Link instance'}));

        expect(linkMutation.mutate).toHaveBeenCalledWith({sourceInstanceId: '21', targetInstanceId: '31'});
    });

    it('defaults the version picker to the source current version', async () => {
        mockSource({currentDeployment: {appVersion: {id: '2', name: 'v2'}, id: '9'}});

        const onParametersChange = renderExtension();

        expect(screen.getByRole('combobox', {name: 'Version to deploy'})).toHaveTextContent('v2');

        await waitFor(() => expect(onParametersChange).toHaveBeenLastCalledWith({appVersionId: '2'}));
    });

    it('defaults to the newest version when the source has no deployment', async () => {
        const onParametersChange = renderExtension();

        expect(screen.getByRole('combobox', {name: 'Version to deploy'})).toHaveTextContent('v3');

        await waitFor(() => expect(onParametersChange).toHaveBeenLastCalledWith({appVersionId: '3'}));
    });

    it('reports nothing until the source and versions are known', () => {
        hoisted.useAppInstancePromotionSourceQueryMock.mockReturnValue({data: undefined, isLoading: true});

        const onParametersChange = renderExtension();

        expect(onParametersChange).not.toHaveBeenCalled();
    });

    it('shows a version required message and a create-version link when the app has none', () => {
        hoisted.useAppInstanceVersionsQueryMock.mockReturnValue({data: {appInstanceVersions: []}, isLoading: false});

        renderExtension();

        expect(screen.getByText(/A version is required to promote this instance/)).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Create a version'})).toHaveAttribute(
            'href',
            '/automation/apps/instances/21'
        );
    });
});
