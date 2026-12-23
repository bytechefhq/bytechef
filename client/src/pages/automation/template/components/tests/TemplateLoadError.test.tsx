import {GraphQLResponseError} from '@/shared/middleware/graphqlFetcher';
import {render, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {describe, expect, it, vi} from 'vitest';

import TemplateLoadError from '../TemplateLoadError';

const CONNECTION_HINT = 'Check your connection and try again.';

const renderTemplateLoadError = (error: unknown) =>
    render(
        <MemoryRouter>
            <TemplateLoadError
                backLabel="Back to Projects"
                backTo="/automation/projects"
                error={error}
                isError
                isFetching={false}
                onRetry={vi.fn()}
            />
        </MemoryRouter>
    );

describe('TemplateLoadError', () => {
    it.each([
        {error: new Error('Failed to fetch'), message: `Failed to fetch. ${CONNECTION_HINT}`},
        {error: new Error('Failed to fetch.'), message: `Failed to fetch. ${CONNECTION_HINT}`},
        {error: new Error(''), message: CONNECTION_HINT},
        {error: undefined, message: CONNECTION_HINT},
    ])('asks to check the connection after a failed request: $message', ({error, message}) => {
        renderTemplateLoadError(error);

        expect(screen.getByText(message)).toBeInTheDocument();
    });

    it.each(['Access is denied', 'The template archive is damaged.'])(
        'shows only the server message: %s',
        (message) => {
            renderTemplateLoadError(new GraphQLResponseError(message));

            expect(screen.getByText(message)).toBeInTheDocument();
            expect(screen.queryByText(/Check your connection/)).not.toBeInTheDocument();
        }
    );

    it('shows no message for a server error without one', () => {
        renderTemplateLoadError(new GraphQLResponseError(''));

        expect(screen.getByText("Couldn't load this template")).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Try again'})).toBeInTheDocument();
        expect(screen.queryByText(/Check your connection/)).not.toBeInTheDocument();
    });
});
