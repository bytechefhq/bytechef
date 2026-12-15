import {HttpMethod} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import EndpointForm from '../EndpointForm';

const onClose = vi.fn();
const onSave = vi.fn();

const endpoint = {
    description: '',
    httpMethod: HttpMethod.Post,
    id: 'e1',
    operationId: 'placeOrder',
    parameters: [],
    path: '/stores/{storeId}/orders',
    responses: [],
    summary: 'Place an order',
};

beforeEach(() => {
    windowResizeObserver();

    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.releasePointerCapture = vi.fn();
    Element.prototype.scrollIntoView = vi.fn();
    Element.prototype.setPointerCapture = vi.fn();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('EndpointForm with its nested editors', () => {
    it('keeps the endpoint open when a parameter is added, and saves the parameter with the endpoint', async () => {
        render(<EndpointForm endpoint={endpoint} onClose={onClose} onSave={onSave} open />);

        const endpointDialog = screen.getByRole('dialog', {name: 'Edit Endpoint'});

        await userEvent.click(within(endpointDialog).getAllByRole('button', {name: 'Add'})[0]);

        const parameterDialog = await screen.findByRole('dialog', {name: 'Add Parameter'});

        await userEvent.type(within(parameterDialog).getByLabelText('Name'), 'storeId');

        await userEvent.click(within(parameterDialog).getByRole('button', {name: 'Add'}));

        await waitFor(() => {
            expect(screen.queryByRole('dialog', {name: 'Add Parameter'})).not.toBeInTheDocument();
        });

        expect(onSave).not.toHaveBeenCalled();
        expect(onClose).not.toHaveBeenCalled();
        expect(screen.getByRole('dialog', {name: 'Edit Endpoint'})).toBeInTheDocument();
        expect(screen.getByText('storeId')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Update'}));

        await waitFor(() => {
            expect(onSave).toHaveBeenCalledTimes(1);
        });

        expect(onSave.mock.calls[0][0].parameters).toEqual([expect.objectContaining({name: 'storeId'})]);
    });

    it('makes a path parameter required and locks the Required box', async () => {
        render(<EndpointForm endpoint={endpoint} onClose={onClose} onSave={onSave} open />);

        const endpointDialog = screen.getByRole('dialog', {name: 'Edit Endpoint'});

        await userEvent.click(within(endpointDialog).getAllByRole('button', {name: 'Add'})[0]);

        const parameterDialog = await screen.findByRole('dialog', {name: 'Add Parameter'});
        const requiredCheckbox = within(parameterDialog).getByRole('checkbox', {name: 'Required'});

        expect(requiredCheckbox).not.toBeChecked();
        expect(requiredCheckbox).toBeEnabled();

        await userEvent.type(within(parameterDialog).getByLabelText('Name'), 'storeId');

        await userEvent.click(within(parameterDialog).getByRole('combobox', {name: 'Location'}));
        await userEvent.click(await screen.findByRole('option', {name: 'Path'}));

        expect(requiredCheckbox).toBeChecked();
        expect(requiredCheckbox).toBeDisabled();

        await userEvent.click(within(parameterDialog).getByRole('button', {name: 'Add'}));

        await userEvent.click(screen.getByRole('button', {name: 'Update'}));

        await waitFor(() => {
            expect(onSave).toHaveBeenCalledTimes(1);
        });

        expect(onSave.mock.calls[0][0].parameters).toEqual([
            expect.objectContaining({in: 'path', name: 'storeId', required: true}),
        ]);
    });
});
