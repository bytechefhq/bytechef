import {render, screen, userEvent} from '@/shared/util/test-utils';
import {useState} from 'react';
import {beforeEach, expect, it, vi} from 'vitest';

import WorkflowsStepFilterInput from '../WorkflowsStepFilterInput';

const hoisted = vi.hoisted(() => ({stepId: 'workflows'}));

vi.mock('@/components/Dialog', () => ({
    useDialogSteps: () => ({currentStep: {id: hoisted.stepId}}),
}));

const FilterInput = ({hidden}: {hidden?: boolean}) => {
    const [filterQuery, setFilterQuery] = useState('');

    return <WorkflowsStepFilterInput filterQuery={filterQuery} hidden={hidden} onFilterQueryChange={setFilterQuery} />;
};

beforeEach(() => {
    hoisted.stepId = 'workflows';
});

it('filters as you type and clears again', async () => {
    render(<FilterInput />);

    const filterInput = screen.getByRole('searchbox', {name: 'Filter workflows'});

    await userEvent.type(filterInput, 'hello');

    expect(filterInput).toHaveValue('hello');

    await userEvent.click(screen.getByRole('button', {name: 'Clear search'}));

    expect(filterInput).toHaveValue('');
});

it('does not promise the slash shortcut, which dialogs ignore', () => {
    render(<FilterInput />);

    expect(screen.queryByText('/')).not.toBeInTheDocument();
});

it('shows only on the workflows step once the workflows are loaded', () => {
    const {rerender} = render(<FilterInput hidden />);

    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();

    hoisted.stepId = 'basic';

    rerender(<FilterInput />);

    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
});
