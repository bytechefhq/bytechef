import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import TrustedLogins from '../TrustedLogins';

const trustedLogin = {
    environmentId: 2,
    externalUserIdClaim: 'company_id',
    id: 7,
    issuerUri: 'https://login.example.com',
    name: 'Customer login',
};

const hoisted = vi.hoisted(() => ({
    createMutate: vi.fn(),
    deleteMutate: vi.fn(),
    queryState: {data: [] as unknown[] | undefined, error: null as Error | null, isLoading: false},
    updateMutate: vi.fn(),
}));

vi.mock('@/ee/shared/mutations/embedded/trustedLogins.mutations', () => ({
    useCreateTrustedLoginMutation: () => ({isPending: false, mutate: hoisted.createMutate}),
    useDeleteTrustedLoginMutation: () => ({isPending: false, mutate: hoisted.deleteMutate}),
    useUpdateTrustedLoginMutation: () => ({isPending: false, mutate: hoisted.updateMutate}),
}));

vi.mock('@/ee/shared/queries/embedded/trustedLogins.queries', () => ({
    TrustedLoginKeys: {trustedLogins: ['trustedLogins']},
    useGetTrustedLoginsQuery: () => hoisted.queryState,
}));

beforeEach(() => {
    windowResizeObserver();

    hoisted.queryState = {data: [trustedLogin], error: null, isLoading: false};
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('TrustedLogins', () => {
    it('should list the trusted logins of the environment', () => {
        render(<TrustedLogins />);

        expect(screen.getByText('Customer login')).toBeInTheDocument();
        expect(screen.getByText('https://login.example.com')).toBeInTheDocument();
        expect(screen.getByText('company_id')).toBeInTheDocument();
    });

    it('should say when there are none', () => {
        hoisted.queryState.data = [];

        render(<TrustedLogins />);

        expect(screen.getByRole('heading', {name: 'No Trusted Logins'})).toBeInTheDocument();
    });

    it('should create the first trusted login from the empty page', async () => {
        const user = userEvent.setup();

        hoisted.queryState.data = [];

        render(<TrustedLogins />);

        await user.click(screen.getByRole('button', {name: 'New Trusted Login'}));

        expect(screen.getByRole('button', {name: 'Create Trusted Login'})).toBeInTheDocument();
    });

    it('should not call a failed load an empty list', () => {
        hoisted.queryState = {data: undefined, error: new Error('failed'), isLoading: false};

        render(<TrustedLogins />);

        expect(screen.getByText('Some error occurred.')).toBeInTheDocument();
        expect(screen.queryByRole('heading', {name: 'No Trusted Logins'})).not.toBeInTheDocument();
    });

    it('should create a trusted login', async () => {
        const user = userEvent.setup();

        render(<TrustedLogins />);

        await user.click(screen.getByRole('button', {name: 'New Trusted Login'}));
        await user.type(screen.getByLabelText('Name'), 'Partner login');
        await user.type(screen.getByLabelText('Issuer URL'), 'https://partner.example.com/api/auth');
        await user.type(screen.getByLabelText('External user ID claim'), 'tenant');
        await user.click(screen.getByRole('button', {name: 'Create Trusted Login'}));

        expect(hoisted.createMutate).toHaveBeenCalledExactlyOnceWith({
            externalUserIdClaim: 'tenant',
            issuerUri: 'https://partner.example.com/api/auth',
            name: 'Partner login',
        });
    });

    it('should ask for the claim instead of assuming one', async () => {
        const user = userEvent.setup();

        render(<TrustedLogins />);

        await user.click(screen.getByRole('button', {name: 'New Trusted Login'}));
        await user.type(screen.getByLabelText('Name'), 'Partner login');
        await user.type(screen.getByLabelText('Issuer URL'), 'partner');
        await user.click(screen.getByRole('button', {name: 'Create Trusted Login'}));

        expect(await screen.findByText('External user ID claim is required.')).toBeInTheDocument();
        expect(screen.getByText(/Issuer URL must be a full address/)).toBeInTheDocument();
        expect(hoisted.createMutate).not.toHaveBeenCalled();
    });

    it('should update a trusted login', async () => {
        const user = userEvent.setup();

        render(<TrustedLogins />);

        await user.click(screen.getByRole('button', {name: 'Edit Customer login'}));
        await user.clear(screen.getByLabelText('Name'));
        await user.type(screen.getByLabelText('Name'), 'Renamed');
        await user.click(screen.getByRole('button', {name: 'Save'}));

        expect(hoisted.updateMutate).toHaveBeenCalledExactlyOnceWith({...trustedLogin, name: 'Renamed'});
    });

    it('should delete a trusted login only after it is confirmed', async () => {
        const user = userEvent.setup();

        render(<TrustedLogins />);

        await user.click(screen.getByRole('button', {name: 'Delete Customer login'}));

        expect(hoisted.deleteMutate).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', {name: 'Delete'}));

        expect(hoisted.deleteMutate).toHaveBeenCalledExactlyOnceWith(7);
    });
});
