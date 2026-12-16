import {act, renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it} from 'vitest';

import useDataPillPanelStore from '../../stores/useDataPillPanelStore';
import useOpenDataPillPanel from '../useOpenDataPillPanel';

describe('useOpenDataPillPanel', () => {
    beforeEach(() => {
        useDataPillPanelStore.setState({dataPillPanelHasContent: false, dataPillPanelOpen: false});
    });

    it('opens the panel when it has something to render', () => {
        useDataPillPanelStore.setState({dataPillPanelHasContent: true});

        const {result} = renderHook(() => useOpenDataPillPanel());

        act(() => result.current());

        expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(true);
    });

    it('leaves the panel closed when it would render nothing', () => {
        const {result} = renderHook(() => useOpenDataPillPanel());

        act(() => result.current());

        expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(false);
    });

    it('reads the content flag at call time rather than at render time', () => {
        const {result} = renderHook(() => useOpenDataPillPanel());

        useDataPillPanelStore.setState({dataPillPanelHasContent: true});

        act(() => result.current());

        expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(true);
    });

    describe('when the field is focused before the content has loaded', () => {
        let field: HTMLInputElement;
        let otherField: HTMLInputElement;

        beforeEach(() => {
            field = document.createElement('input');
            otherField = document.createElement('input');

            document.body.append(field, otherField);

            field.focus();
        });

        afterEach(() => {
            field.remove();
            otherField.remove();
        });

        it('opens the panel once the content arrives', () => {
            const {result} = renderHook(() => useOpenDataPillPanel());

            act(() => result.current());

            expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(false);

            act(() => useDataPillPanelStore.getState().setDataPillPanelHasContent(true));

            expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(true);
        });

        it('leaves the panel closed when the field has lost focus by then', () => {
            const {result} = renderHook(() => useOpenDataPillPanel());

            act(() => result.current());

            otherField.focus();

            act(() => useDataPillPanelStore.getState().setDataPillPanelHasContent(true));

            expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(false);
        });

        it('leaves the panel closed when the field is gone by then', () => {
            const {result, unmount} = renderHook(() => useOpenDataPillPanel());

            act(() => result.current());

            unmount();

            act(() => useDataPillPanelStore.getState().setDataPillPanelHasContent(true));

            expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(false);
        });

        it('does not reopen a panel closed after the content arrived', () => {
            const {result} = renderHook(() => useOpenDataPillPanel());

            act(() => result.current());
            act(() => useDataPillPanelStore.getState().setDataPillPanelHasContent(true));
            act(() => useDataPillPanelStore.getState().setDataPillPanelOpen(false));
            act(() => useDataPillPanelStore.getState().setDataPillPanelHasContent(true));

            expect(useDataPillPanelStore.getState().dataPillPanelOpen).toBe(false);
        });
    });
});
