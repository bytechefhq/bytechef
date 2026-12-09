import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useMcpServerListItemClick from '../hooks/useMcpServerListItemClick';

import type {MouseEvent} from 'react';

const createClickEvent = (currentTarget: HTMLElement, target: HTMLElement) =>
    ({currentTarget, target}) as unknown as MouseEvent;

describe('useMcpServerListItemClick', () => {
    let listItemElement: HTMLDivElement;

    beforeEach(() => {
        listItemElement = document.createElement('div');
    });

    it('selects the list item when the list item itself is clicked', () => {
        const onSelect = vi.fn();

        const {result} = renderHook(() => useMcpServerListItemClick(onSelect));

        result.current.handleMcpServerListItemClick(createClickEvent(listItemElement, listItemElement));

        expect(onSelect).toHaveBeenCalledTimes(1);
    });

    // Dropdown menu items are portaled outside the list item, but their clicks still bubble through the React tree.
    it('does not select the list item when a portaled dropdown menu item is clicked', () => {
        const onSelect = vi.fn();

        const {result} = renderHook(() => useMcpServerListItemClick(onSelect));

        const dropdownMenuItemElement = document.createElement('div');

        dropdownMenuItemElement.setAttribute('role', 'menuitem');

        result.current.handleMcpServerListItemClick(createClickEvent(listItemElement, dropdownMenuItemElement));

        expect(onSelect).not.toHaveBeenCalled();
    });

    it('does not select the list item when an interactive element inside the list item is clicked', () => {
        const onSelect = vi.fn();

        const {result} = renderHook(() => useMcpServerListItemClick(onSelect));

        const switchElement = document.createElement('button');

        listItemElement.appendChild(switchElement);

        result.current.handleMcpServerListItemClick(createClickEvent(listItemElement, switchElement));

        expect(onSelect).not.toHaveBeenCalled();
    });
});
