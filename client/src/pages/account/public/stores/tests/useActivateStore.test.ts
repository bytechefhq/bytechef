import {useActivateStore} from '@/pages/account/public/stores/useActivateStore';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const stubFetch = () => {
    const fetchMock = vi.fn();

    vi.stubGlobal('fetch', fetchMock);

    return fetchMock;
};

describe('useActivateStore', () => {
    beforeEach(() => {
        document.cookie = 'XSRF-TOKEN=xsrf-token';

        useActivateStore.setState({
            activationErrorMessage: '',
            activationFailure: false,
            activationSuccess: false,
            loading: false,
        });
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('marks the activation successful on 200', async () => {
        stubFetch().mockResolvedValue(new Response(null, {status: 200}));

        await useActivateStore.getState().activate('activation-key');

        const state = useActivateStore.getState();

        expect(state.activationSuccess).toBe(true);
        expect(state.activationFailure).toBe(false);
        expect(state.loading).toBe(false);
    });

    it('marks the activation failed on a non-200 response', async () => {
        stubFetch().mockResolvedValue(new Response(null, {status: 500}));

        await useActivateStore.getState().activate('activation-key');

        const state = useActivateStore.getState();

        expect(state.activationSuccess).toBe(false);
        expect(state.activationFailure).toBe(true);
        expect(state.loading).toBe(false);
    });

    it('explains that the link is no longer valid when no user holds the activation key', async () => {
        stubFetch().mockResolvedValue(
            new Response(JSON.stringify({entityClass: 'AdminUserDTO', errorKey: 100}), {status: 500})
        );

        await useActivateStore.getState().activate('used-activation-key');

        const state = useActivateStore.getState();

        expect(state.activationErrorMessage).toBe(
            'This link is no longer valid. If you already activated your account, log in.'
        );
        expect(state.activationFailure).toBe(true);
        expect(state.loading).toBe(false);
    });

    it('asks for an invitation when the installation already has an organization', async () => {
        stubFetch().mockResolvedValue(
            new Response(JSON.stringify({entityClass: 'AdminUserDTO', errorKey: 101}), {status: 400})
        );

        await useActivateStore.getState().activate('activation-key');

        const state = useActivateStore.getState();

        expect(state.activationErrorMessage).toBe(
            'This ByteChef installation already has an organization. Ask its administrator for an invitation.'
        );
        expect(state.activationFailure).toBe(true);
    });

    it('gives no explanation when the activation fails for another reason', async () => {
        stubFetch().mockResolvedValue(new Response(JSON.stringify({title: 'Internal Server Error'}), {status: 500}));

        await useActivateStore.getState().activate('activation-key');

        const state = useActivateStore.getState();

        expect(state.activationErrorMessage).toBe('');
        expect(state.activationFailure).toBe(true);
    });

    it('clears the explanation when a new activation starts', async () => {
        useActivateStore.setState({activationErrorMessage: 'An earlier error', activationFailure: true});

        stubFetch().mockRejectedValue(new TypeError('Failed to fetch'));

        await useActivateStore.getState().activate('activation-key');

        expect(useActivateStore.getState().activationErrorMessage).toBe('');
    });

    it('marks the activation failed and stops loading when the request fails at the network level', async () => {
        stubFetch().mockRejectedValue(new TypeError('Failed to fetch'));

        await expect(useActivateStore.getState().activate('activation-key')).resolves.toBeUndefined();

        const state = useActivateStore.getState();

        expect(state.activationSuccess).toBe(false);
        expect(state.activationFailure).toBe(true);
        expect(state.loading).toBe(false);
    });

    it('allows a new activation attempt after a network failure', async () => {
        const fetchMock = stubFetch();

        fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'));
        fetchMock.mockResolvedValueOnce(new Response(null, {status: 200}));

        await useActivateStore.getState().activate('activation-key');

        await useActivateStore.getState().activate('activation-key');

        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(useActivateStore.getState().activationSuccess).toBe(true);
    });
});
