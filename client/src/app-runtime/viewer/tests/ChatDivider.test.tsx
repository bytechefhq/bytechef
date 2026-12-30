import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {ChatDivider} from '../ChatDivider';

describe('ChatDivider', () => {
    const onChange = vi.fn();

    const renderDivider = (isChatRight = false) => {
        render(
            <div data-testid="page">
                <ChatDivider isChatRight={isChatRight} minimumWidth={28} onChange={onChange} width={40} />
            </div>
        );

        vi.spyOn(screen.getByTestId('page'), 'getBoundingClientRect').mockReturnValue(new DOMRect(0, 0, 1000, 800));

        const divider = screen.getByRole('separator');

        divider.setPointerCapture = vi.fn();

        return divider;
    };

    beforeEach(() => onChange.mockReset());

    it.each([
        [false, 30],
        [true, 70],
    ])('follows the pointer (chat on the right: %s)', (isChatRight, width) => {
        const divider = renderDivider(isChatRight);

        fireEvent.pointerMove(divider, {clientX: 300});

        expect(onChange).not.toHaveBeenCalled();

        fireEvent.pointerDown(divider, {button: 0, clientX: 400});
        fireEvent.pointerMove(divider, {clientX: 300});

        expect(onChange).toHaveBeenCalledExactlyOnceWith(width);
    });

    it.each(['pointerUp', 'pointerCancel', 'lostPointerCapture'] as const)('ends on %s', (name) => {
        const divider = renderDivider();

        fireEvent.pointerDown(divider, {button: 0});
        fireEvent[name](divider);
        fireEvent.pointerMove(divider, {clientX: 300});

        expect(onChange).not.toHaveBeenCalled();
    });
});
