import {expect, it} from 'vitest';

import {isPersonEvent} from '../personEvents';

it('does not take an event that code made for one of a person', () => {
    const element = document.createElement('a');
    const events: Event[] = [];

    element.addEventListener('click', (event) => events.push(event));

    element.click();
    element.dispatchEvent(new MouseEvent('click'));

    expect(events.map(isPersonEvent)).toEqual([false, false]);
});
