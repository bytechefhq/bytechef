import {render, screen, within} from '@testing-library/react';
import {describe, expect, it} from 'vitest';

import ApiCollectionView from '../ApiCollectionView';
import {SAMPLE_API_COLLECTION} from '../fixtures/sampleApiCollection';

describe('ApiCollectionView', () => {
    it('shows the collection header', () => {
        render(<ApiCollectionView data={{...SAMPLE_API_COLLECTION, endpoints: []}} />);

        expect(screen.getByRole('heading', {name: 'Customers API'})).toBeInTheDocument();
        expect(screen.getByText('Enabled')).toBeInTheDocument();
        expect(screen.getByText('PRODUCTION')).toBeInTheDocument();
        expect(screen.getByText('API v1')).toBeInTheDocument();
        expect(screen.getByText('Project CRM v2')).toBeInTheDocument();
    });

    it('lists every endpoint with its method, path, workflow and enabled state', () => {
        render(<ApiCollectionView data={SAMPLE_API_COLLECTION} />);

        const [, getRow, postRow, deleteRow] = within(screen.getByRole('table', {name: 'Endpoints'})).getAllByRole(
            'row'
        );

        expect(within(getRow).getByText('GET')).toBeInTheDocument();
        expect(within(getRow).getByText('/v1/customers/{id}')).toBeInTheDocument();
        expect(within(getRow).getByText('Look up a customer')).toBeInTheDocument();
        expect(within(getRow).getByText('Enabled')).toBeInTheDocument();

        expect(within(postRow).getByText('POST')).toBeInTheDocument();

        expect(within(deleteRow).getByText('DELETE')).toBeInTheDocument();
        expect(within(deleteRow).getByText('e0a4c9d2-51b7-4c6e-9f38-2d7b6a0c4f15')).toBeInTheDocument();
        expect(within(deleteRow).getByText('Disabled')).toBeInTheDocument();
    });

    it('says when the collection has no endpoints', () => {
        render(<ApiCollectionView data={{enabled: false, endpoints: [], name: 'Empty API'}} />);

        expect(screen.getByText('This API collection has no endpoints.')).toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
    });
});
