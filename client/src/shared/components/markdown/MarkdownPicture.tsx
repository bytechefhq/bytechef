import {isByteChefPicture} from '@/shared/util/markdown-picture-utils';
import {ComponentPropsWithoutRef, useContext} from 'react';

import {InsideMarkdownLinkContext} from './InsideMarkdownLinkContext';

type MarkdownPicturePropsType = Pick<ComponentPropsWithoutRef<'img'>, 'alt' | 'src' | 'title'>;

const MarkdownPicture = ({alt, src, title}: MarkdownPicturePropsType) => {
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
        <a className="underline underline-offset-2" href={src} rel="noopener noreferrer" target="_blank">
            {label}
        </a>
    );
};

export default MarkdownPicture;
