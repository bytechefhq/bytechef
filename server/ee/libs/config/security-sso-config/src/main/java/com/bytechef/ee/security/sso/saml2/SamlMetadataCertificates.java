/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.saml2;

import com.bytechef.ee.platform.user.util.SamlCertificateUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.cert.CertificateEncodingException;
import java.security.cert.X509Certificate;
import java.util.Base64;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.jspecify.annotations.Nullable;
import org.springframework.security.saml2.Saml2Exception;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class SamlMetadataCertificates {

    private static final String METADATA_NAMESPACE = "urn:oasis:names:tc:SAML:2.0:metadata";
    private static final String SIGNATURE_NAMESPACE = "http://www.w3.org/2000/09/xmldsig#";

    private SamlMetadataCertificates() {
    }

    static InputStream addMissingSigningCertificate(InputStream metadata, String signingCertificate) {
        try {
            Document document = parse(metadata);

            NodeList descriptors = document.getElementsByTagNameNS(METADATA_NAMESPACE, "IDPSSODescriptor");

            for (int i = 0; i < descriptors.getLength(); i++) {
                Element descriptor = (Element) descriptors.item(i);

                if (!hasSigningCertificate(descriptor)) {
                    addSigningCertificate(descriptor, SamlCertificateUtils.parse(signingCertificate));
                }
            }

            return new ByteArrayInputStream(serialize(document));
        } catch (
            CertificateEncodingException | IOException | ParserConfigurationException | SAXException
            | TransformerException exception) {

            throw new Saml2Exception(exception);
        }
    }

    private static void addSigningCertificate(Element descriptor, X509Certificate certificate)
        throws CertificateEncodingException {

        Document document = descriptor.getOwnerDocument();
        Base64.Encoder encoder = Base64.getEncoder();

        Element certificateElement = document.createElementNS(SIGNATURE_NAMESPACE, "ds:X509Certificate");

        certificateElement.setTextContent(encoder.encodeToString(certificate.getEncoded()));

        Element dataElement = document.createElementNS(SIGNATURE_NAMESPACE, "ds:X509Data");

        dataElement.appendChild(certificateElement);

        Element keyInfoElement = document.createElementNS(SIGNATURE_NAMESPACE, "ds:KeyInfo");

        keyInfoElement.appendChild(dataElement);

        Element keyDescriptorElement = document.createElementNS(METADATA_NAMESPACE, "md:KeyDescriptor");

        keyDescriptorElement.setAttribute("use", "signing");
        keyDescriptorElement.appendChild(keyInfoElement);

        descriptor.insertBefore(keyDescriptorElement, findKeyDescriptorPosition(descriptor));
    }

    private static @Nullable Node findKeyDescriptorPosition(Element descriptor) {
        Node node = descriptor.getFirstChild();

        while (node != null) {
            boolean precedesKeyDescriptors =
                "Signature".equals(node.getLocalName()) || "Extensions".equals(node.getLocalName());

            if (node instanceof Element && !precedesKeyDescriptors) {
                return node;
            }

            node = node.getNextSibling();
        }

        return null;
    }

    private static boolean hasSigningCertificate(Element descriptor) {
        NodeList keyDescriptors = descriptor.getElementsByTagNameNS(METADATA_NAMESPACE, "KeyDescriptor");

        for (int i = 0; i < keyDescriptors.getLength(); i++) {
            Element keyDescriptor = (Element) keyDescriptors.item(i);

            NodeList certificates = keyDescriptor.getElementsByTagNameNS(SIGNATURE_NAMESPACE, "X509Certificate");

            if (!"encryption".equals(keyDescriptor.getAttribute("use")) && certificates.getLength() > 0) {
                return true;
            }
        }

        return false;
    }

    private static Document parse(InputStream metadata)
        throws IOException, ParserConfigurationException, SAXException {

        DocumentBuilderFactory documentBuilderFactory = DocumentBuilderFactory.newInstance();

        documentBuilderFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        documentBuilderFactory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        documentBuilderFactory.setNamespaceAware(true);

        DocumentBuilder documentBuilder = documentBuilderFactory.newDocumentBuilder();

        return documentBuilder.parse(metadata);
    }

    private static byte[] serialize(Document document) throws TransformerException {
        TransformerFactory transformerFactory = TransformerFactory.newInstance();

        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");

        Transformer transformer = transformerFactory.newTransformer();

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        transformer.transform(new DOMSource(document), new StreamResult(outputStream));

        return outputStream.toByteArray();
    }
}
