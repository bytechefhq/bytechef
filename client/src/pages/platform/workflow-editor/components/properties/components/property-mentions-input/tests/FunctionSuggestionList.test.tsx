import {
    EvaluatorFunctionCategory,
    EvaluatorFunctionDefinition,
    EvaluatorFunctionType,
} from '@/shared/middleware/graphql';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {SuggestionProps} from '@tiptap/suggestion';
import {type Ref, createRef} from 'react';
import {describe, expect, it, vi} from 'vitest';

import FunctionSuggestionList, {FunctionSuggestionListRefType} from '../FunctionSuggestionList';

function definition(name: string, overrides: Partial<EvaluatorFunctionDefinition> = {}): EvaluatorFunctionDefinition {
    return {
        category: 'STRING',
        description: `${name} description`,
        example: `${name}(...)`,
        name,
        parameters: [],
        returnType: 'STRING',
        summary: `${name} description`,
        title: name,
        ...overrides,
    } as EvaluatorFunctionDefinition;
}

// The list only consumes command and items; the remaining SuggestionProps fields are irrelevant here.
function renderFunctionSuggestionList(
    items: EvaluatorFunctionDefinition[],
    command: SuggestionProps<EvaluatorFunctionDefinition>['command'],
    ref?: Ref<FunctionSuggestionListRefType>
) {
    const props = {command, items} as unknown as SuggestionProps<EvaluatorFunctionDefinition>;

    return render(<FunctionSuggestionList {...props} ref={ref} />);
}

describe('FunctionSuggestionList', () => {
    it('renders the function names with a description on every row', () => {
        renderFunctionSuggestionList([definition('concat'), definition('contains')], vi.fn());

        expect(screen.getByText('concat')).toBeInTheDocument();
        expect(screen.getByText('contains')).toBeInTheDocument();
        expect(screen.getByText('concat description')).toBeInTheDocument();
        expect(screen.getByText('contains description')).toBeInTheDocument();
    });

    it('shows parameter types without names and no example for a single function', () => {
        renderFunctionSuggestionList(
            [
                definition('substring', {
                    parameters: [{description: '', name: 'value', required: true, type: EvaluatorFunctionType.String}],
                }),
            ],
            vi.fn()
        );

        expect(screen.getByText('(String): String')).toBeInTheDocument();
        expect(screen.queryByText('substring(...)')).not.toBeInTheDocument();
    });

    it('collapses a function with overloads and expands its variations on click', () => {
        const command = vi.fn();
        const items = [
            definition('contains', {
                description: 'Checks for a boolean element.',
                parameters: [{description: '', name: 'element', required: true, type: EvaluatorFunctionType.Boolean}],
                summary: 'Checks for an element.',
            }),
            definition('contains', {
                description: 'Checks for a map element.',
                parameters: [{description: '', name: 'element', required: true, type: EvaluatorFunctionType.Map}],
                summary: 'Checks for an element.',
            }),
            definition('concat'),
        ];
        const ref = createRef<FunctionSuggestionListRefType>();

        renderFunctionSuggestionList(items, command, ref);

        expect(screen.getAllByText('contains')).toHaveLength(1);
        expect(screen.getAllByRole('listitem')).toHaveLength(2);
        expect(screen.getByText('(value1)')).toBeInTheDocument();
        expect(screen.queryByText('(Boolean): String')).not.toBeInTheDocument();
        expect(screen.queryByText('Checks for a boolean element.')).not.toBeInTheDocument();
        expect(screen.getByText('Checks for an element.')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: '2 variations'}));

        expect(screen.getByText('(Boolean): String')).toBeInTheDocument();
        expect(screen.getByText('(Object): String')).toBeInTheDocument();
        expect(screen.getByText('Checks for a boolean element.')).toBeInTheDocument();
        expect(screen.getByText('Checks for a map element.')).toBeInTheDocument();
        expect(command).not.toHaveBeenCalled();

        fireEvent.click(screen.getByRole('button', {name: '2 variations'}));

        expect(screen.queryByText('(Object): String')).not.toBeInTheDocument();

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'ArrowDown'})} as never);
        });

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'Enter'})} as never);
        });

        expect(command).toHaveBeenCalledWith(items[2]);
    });

    it('groups functions under category headers in category order', () => {
        renderFunctionSuggestionList(
            [
                definition('size', {category: EvaluatorFunctionCategory.Collection}),
                definition('concat', {category: EvaluatorFunctionCategory.String}),
                definition('sort', {category: EvaluatorFunctionCategory.Collection}),
            ],
            vi.fn()
        );

        const listItems = screen.getAllByRole('listitem');

        expect(listItems.map((listItem) => listItem.textContent)).toEqual([
            expect.stringMatching(/^Stringconcat/),
            expect.stringMatching(/^Arraysize/),
            expect.stringMatching(/^sort/),
        ]);
    });

    it('renders an empty state when there are no items', () => {
        renderFunctionSuggestionList([], vi.fn());

        expect(screen.getByText('No functions found.')).toBeInTheDocument();
    });

    it('calls command with the clicked definition', () => {
        const command = vi.fn();
        const items = [definition('concat'), definition('contains')];

        renderFunctionSuggestionList(items, command);

        fireEvent.click(screen.getByText('contains'));

        expect(command).toHaveBeenCalledWith(items[1]);
    });

    it('selects the highlighted item on Enter via the ref handler', () => {
        const command = vi.fn();
        const items = [definition('concat'), definition('contains')];
        const ref = createRef<FunctionSuggestionListRefType>();

        renderFunctionSuggestionList(items, command, ref);

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'ArrowDown'})} as never);
        });

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'Enter'})} as never);
        });

        expect(command).toHaveBeenCalledWith(items[1]);
    });

    it('wraps to the last item on ArrowUp and ignores keys it does not handle', () => {
        const command = vi.fn();
        const items = [definition('concat'), definition('contains')];
        const ref = createRef<FunctionSuggestionListRefType>();

        renderFunctionSuggestionList(items, command, ref);

        let handled = false;

        act(() => {
            handled = ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'a'})} as never);
        });

        expect(handled).toBe(false);

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'ArrowUp'})} as never);
        });

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'Enter'})} as never);
        });

        expect(command).toHaveBeenCalledWith(items[1]);
    });

    it('scrolls the last item into view when ArrowUp wraps around from the first row', () => {
        const ref = createRef<FunctionSuggestionListRefType>();

        renderFunctionSuggestionList(
            [definition('concat'), definition('contains'), definition('format')],
            vi.fn(),
            ref
        );

        const scrollIntoViewMock = vi.mocked(Element.prototype.scrollIntoView);

        scrollIntoViewMock.mockClear();

        act(() => {
            ref.current!.onKeyDown({event: new KeyboardEvent('keydown', {key: 'ArrowUp'})} as never);
        });

        expect(scrollIntoViewMock).toHaveBeenLastCalledWith({block: 'nearest'});
        expect(scrollIntoViewMock.mock.contexts.at(-1)).toBe(screen.getAllByRole('listitem')[2]);
    });
});
