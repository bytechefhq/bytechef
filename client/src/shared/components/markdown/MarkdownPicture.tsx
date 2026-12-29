import {isByteChefPicture} from '@/shared/util/markdown-picture-utils';
import {ComponentPropsWithoutRef, MouseEvent, useContext} from 'react';

import {InsideMarkdownLinkContext} from './InsideMarkdownLinkContext';

interface MarkdownPictureProps extends Pick<ComponentPropsWithoutRef<'img'>, 'alt' | 'src' | 'title'> {
    onLinkClick?: (event: MouseEvent) => void;
}

const MarkdownPicture = ({alt, onLinkClick, src, title}: MarkdownPictureProps) => {
    const insideMarkdownLink = useContext(InsideMarkdownLinkContext);

    if (!src) {
        return alt;
    }

    if (isByteChefPicture(src, window.location.origin, document.baseURI)) {
        return <img alt={alt} src={src} title={title} />;
    }

    const label = alt || src;

    if (insideMarkdownLink) {
        return label;
    }

    return (
        <a
            className="underline underline-offset-2"
            href={src}
            onClick={onLinkClick}
            rel="noopener noreferrer"
            target="_blank"
        >
            {label}
        </a>
    );
};

export default MarkdownPicture;
