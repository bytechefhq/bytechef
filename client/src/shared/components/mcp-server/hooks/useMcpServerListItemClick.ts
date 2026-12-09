import {MouseEvent, useCallback} from 'react';

import isCollapsibleRowClick, {ROW_INTERACTIVE_SELECTORS} from '../utils/isCollapsibleRowClick';

const SERVER_ROW_INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, 'svg'];

const useMcpServerListItemClick = (onSelect: () => void) => {
    const handleMcpServerListItemClick = useCallback(
        (event: MouseEvent) => {
            if (!isCollapsibleRowClick(event, SERVER_ROW_INTERACTIVE_SELECTORS)) {
                return;
            }

            onSelect();
        },
        [onSelect]
    );

    return {handleMcpServerListItemClick};
};

export default useMcpServerListItemClick;
