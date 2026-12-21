import {render, screen} from '@/shared/util/test-utils';
import {describe, expect, it, vi} from 'vitest';

import McpToolPermissionsField, {McpToolPermissionsFieldProps} from '../McpToolPermissionsField';

const tools = [
    {name: 'search', readOnly: true},
    {name: 'send', readOnly: false},
];

const permissions = {
    readOnlyToolsPermission: 'allow',
    toolFilterType: 'permissions',
    writeToolsPermission: 'ask',
};

const renderField = (props: Partial<McpToolPermissionsFieldProps> = {}) => {
    const onChange = vi.fn();

    render(
        <McpToolPermissionsField
            askAvailable
            connectionId="4"
            onChange={onChange}
            parameters={permissions}
            query={{data: tools, error: null, isLoading: false}}
            {...props}
        />
    );

    return onChange;
};

describe('McpToolPermissionsField', () => {
    it('stores the read-only tools of a new element once they are loaded', () => {
        expect(renderField({isNew: true})).toHaveBeenCalledExactlyOnceWith({
            ...permissions,
            knownReadOnlyTools: ['search'],
        });
    });

    it('changes nothing when a saved element or an up to date new one is opened', () => {
        expect(renderField()).not.toHaveBeenCalled();
        expect(
            renderField({isNew: true, parameters: {...permissions, knownReadOnlyTools: ['search']}})
        ).not.toHaveBeenCalled();
        expect(renderField({isNew: true, parameters: {toolFilterType: 'all'}})).not.toHaveBeenCalled();
    });

    it('says why there is no list', () => {
        renderField({connectionId: undefined, query: {data: undefined, error: null, isLoading: false}});

        expect(screen.getByText('Select a connection to see the tools of this server.')).toBeInTheDocument();
    });

    it('shows the reason of a failed list', () => {
        renderField({query: {data: undefined, error: new Error('Server not reachable'), isLoading: false}});

        expect(
            screen.getByText('The tools of this server could not be listed: Server not reachable')
        ).toBeInTheDocument();
    });
});
