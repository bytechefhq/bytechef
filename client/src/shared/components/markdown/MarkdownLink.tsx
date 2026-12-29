import {getLinkTarget} from '@/shared/util/markdown-link-utils';
import {ComponentPropsWithoutRef} from 'react';
import {ExtraProps} from 'react-markdown';

import {InsideMarkdownLinkContext} from './InsideMarkdownLinkContext';

// eslint-disable-next-line @typescript-eslint/no-unused-vars
const MarkdownLink = ({children, node, ...props}: ComponentPropsWithoutRef<'a'> & ExtraProps) => (
    <a {...props} href={props.href || undefined} {...getLinkTarget(props.href, document.baseURI)}>
        <InsideMarkdownLinkContext.Provider value={true}>{children}</InsideMarkdownLinkContext.Provider>
    </a>
);

export default MarkdownLink;
