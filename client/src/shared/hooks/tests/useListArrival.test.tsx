import {LIST_ARRIVAL_HIGHLIGHT_MS, useListArrival} from '@/shared/hooks/useListArrival';
import {act, render, screen} from '@testing-library/react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({toast: vi.fn()}));

vi.mock('sonner', () => ({toast: hoisted.toast}));

interface ArrivalProbePropsI {
    itemIds?: Array<number | undefined>;
    onArrive?: (id: string) => void;
}

const ArrivalProbe = ({itemIds, onArrive}: ArrivalProbePropsI) => {
    const location = useLocation();

    const {arrivedId} = useListArrival({itemIds, itemName: 'connection', onArrive, paramName: 'connectionId'});

    return (
        <>
            <div>{`search ${location.search}`}</div>

            <div>{`arrived ${arrivedId ?? 'none'}`}</div>

            <ul>
                {(itemIds ?? []).map((itemId) => (
                    <li data-list-arrival={String(itemId) === arrivedId || undefined} key={itemId}>
                        {`row ${itemId}`}
                    </li>
                ))}
            </ul>
        </>
    );
};

const renderProbe = (props: ArrivalProbePropsI, initialEntry = '/automation/connections?connectionId=7&tagId=2') =>
    render(
        <MemoryRouter initialEntries={[initialEntry]}>
            <ArrivalProbe {...props} />
        </MemoryRouter>
    );

describe('useListArrival', () => {
    const scrollIntoView = vi.fn();

    beforeEach(() => {
        vi.useFakeTimers();

        hoisted.toast.mockReset();
        scrollIntoView.mockReset();

        Element.prototype.scrollIntoView = scrollIntoView;
    });

    afterEach(() => {
        vi.useRealTimers();
    });

    it('waits while the list is loading', () => {
        renderProbe({itemIds: undefined});

        expect(screen.getByText('search ?connectionId=7&tagId=2')).toBeInTheDocument();
        expect(screen.getByText('arrived none')).toBeInTheDocument();
    });

    it('marks the listed item, scrolls to it and drops only its parameter from the URL', () => {
        const onArrive = vi.fn();

        renderProbe({itemIds: [5, 7], onArrive});

        act(() => {
            vi.advanceTimersToNextFrame();
        });

        expect(screen.getByText('arrived 7')).toBeInTheDocument();
        expect(screen.getByText('search ?tagId=2')).toBeInTheDocument();
        expect(onArrive).toHaveBeenCalledExactlyOnceWith('7');
        expect(scrollIntoView).toHaveBeenCalledOnce();
        expect(scrollIntoView.mock.contexts[0]).toBe(screen.getByText('row 7'));
        expect(hoisted.toast).not.toHaveBeenCalled();
    });

    it('lets the mark fade after a moment', () => {
        renderProbe({itemIds: [7]});

        expect(screen.getByText('arrived 7')).toBeInTheDocument();

        act(() => {
            vi.advanceTimersByTime(LIST_ARRIVAL_HIGHLIGHT_MS);
        });

        expect(screen.getByText('arrived none')).toBeInTheDocument();
    });

    it('says so when the list does not have the item', () => {
        const onArrive = vi.fn();

        renderProbe({itemIds: [5], onArrive});

        expect(screen.getByText('arrived none')).toBeInTheDocument();
        expect(screen.getByText('search ?tagId=2')).toBeInTheDocument();
        expect(onArrive).not.toHaveBeenCalled();
        expect(hoisted.toast).toHaveBeenCalledExactlyOnceWith(
            'The connection is not in this list. It may belong to another environment.'
        );
    });

    it('does nothing without the parameter', () => {
        renderProbe({itemIds: [7]}, '/automation/connections');

        expect(screen.getByText('arrived none')).toBeInTheDocument();
        expect(hoisted.toast).not.toHaveBeenCalled();
    });
});
