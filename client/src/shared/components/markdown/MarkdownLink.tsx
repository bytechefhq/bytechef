import {ComponentPropsWithoutRef} from 'react';
import {ExtraProps} from 'react-markdown';

import {InsideMarkdownLinkContext} from './InsideMarkdownLinkContext';

// eslint-disable-next-line @typescript-eslint/no-unused-vars
const MarkdownLink = ({children, node, ...props}: ComponentPropsWithoutRef<'a'> & ExtraProps) => (
    <a {...props}>
        <InsideMarkdownLinkContext.Provider value={true}>{children}</InsideMarkdownLinkContext.Provider>
    </a>
);

export default MarkdownLink;
