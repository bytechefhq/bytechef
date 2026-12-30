import {ComponentPropsWithoutRef, useContext} from 'react';

import {InsideMarkdownLinkContext} from '@/components/InsideMarkdownLinkContext';
import {useAutomationChatConfig} from '@/hooks/useAutomationChatConfig';
import {isByteChefPicture} from '@/utils/markdown-picture-utils';

type MarkdownPicturePropsType = Pick<ComponentPropsWithoutRef<'img'>, 'alt' | 'src' | 'title'>;

export function MarkdownPicture({alt, src, title}: MarkdownPicturePropsType) {
    const {byteChefOrigin} = useAutomationChatConfig();
    const insideMarkdownLink = useContext(InsideMarkdownLinkContext);

    if (!src) {
        return alt;
    }

    if (isByteChefPicture(src, byteChefOrigin, document.baseURI)) {
        return <img alt={alt} src={src} title={title} />;
    }

    const label = alt || src;

    if (insideMarkdownLink) {
        return label;
    }

    return (
        <a className="underline underline-offset-2" href={src} rel="noopener noreferrer" target="_blank">
            {label}
        </a>
    );
}
