/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.security.sso.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import javax.xml.XMLConstants;
import javax.xml.crypto.dsig.CanonicalizationMethod;
import javax.xml.crypto.dsig.DigestMethod;
import javax.xml.crypto.dsig.Reference;
import javax.xml.crypto.dsig.SignatureMethod;
import javax.xml.crypto.dsig.SignedInfo;
import javax.xml.crypto.dsig.Transform;
import javax.xml.crypto.dsig.XMLSignature;
import javax.xml.crypto.dsig.XMLSignatureFactory;
import javax.xml.crypto.dsig.dom.DOMSignContext;
import javax.xml.crypto.dsig.keyinfo.KeyInfo;
import javax.xml.crypto.dsig.keyinfo.KeyInfoFactory;
import javax.xml.crypto.dsig.spec.C14NMethodParameterSpec;
import javax.xml.crypto.dsig.spec.TransformParameterSpec;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.bouncycastle.asn1.ASN1Encodable;
import org.bouncycastle.asn1.ASN1Integer;
import org.bouncycastle.asn1.DERBitString;
import org.bouncycastle.asn1.DERNull;
import org.bouncycastle.asn1.DERSequence;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.AlgorithmIdentifier;
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo;
import org.bouncycastle.asn1.x509.TBSCertificate;
import org.bouncycastle.asn1.x509.Time;
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("VA_FORMAT_STRING_USES_NEWLINE")
final class TestIdentityProviderServer implements AutoCloseable {

    static final String CLIENT_ID = "bytechef";

    private static final String EMAIL_CLAIM = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/emailaddress";
    private static final String GIVEN_NAME_CLAIM = "http://schemas.xmlsoap.org/ws/2005/05/identity/claims/givenname";

    private final X509Certificate certificate;
    private final HttpServer httpServer;
    private volatile String idToken;
    private final KeyPair keyPair;
    private volatile String metadataKeyDescriptors;
    private volatile String otherMetadataDescriptors = "";

    TestIdentityProviderServer() throws GeneralSecurityException, IOException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

        keyPairGenerator.initialize(2048);

        this.keyPair = keyPairGenerator.generateKeyPair();
        this.certificate = createCertificate(keyPair);
        this.metadataKeyDescriptors = createKeyDescriptor("signing");
        this.httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);

        httpServer.createContext("/.well-known/openid-configuration", exchange -> respond(exchange, getDiscovery()));
        httpServer.createContext("/jwks", exchange -> respond(exchange, getJwks()));
        httpServer.createContext("/metadata", exchange -> respond(exchange, getMetadata()));
        httpServer.createContext("/token", exchange -> respond(exchange, getTokenResponse()));

        httpServer.start();
    }

    @Override
    public void close() {
        httpServer.stop(0);
    }

    String createSamlResponse(String samlRequest, String nameId, String email) throws Exception {
        return createSamlResponse(samlRequest, new SamlAssertion(nameId, email, "Given", null));
    }

    String createSamlResponse(String samlRequest, SamlAssertion samlAssertion) throws Exception {
        return encode(sign(parse(createSamlResponseXml(samlRequest, samlAssertion))));
    }

    String createTamperedSamlResponse(String samlRequest, SamlAssertion samlAssertion, String tamperedEmail)
        throws Exception {

        String samlResponse = new String(
            sign(parse(createSamlResponseXml(samlRequest, samlAssertion))), StandardCharsets.UTF_8);

        String tamperedSamlResponse = samlResponse.replace(
            Objects.requireNonNull(samlAssertion.email()), tamperedEmail);

        return encode(tamperedSamlResponse.getBytes(StandardCharsets.UTF_8));
    }

    String createUnsignedSamlResponse(String samlRequest, SamlAssertion samlAssertion) throws Exception {
        return encode(createSamlResponseXml(samlRequest, samlAssertion));
    }

    private byte[] createSamlResponseXml(String samlRequest, SamlAssertion samlAssertion) throws Exception {
        Element authnRequestElement = parse(inflate(samlRequest)).getDocumentElement();

        Element issuerElement = (Element) authnRequestElement.getElementsByTagNameNS("*", "Issuer")
            .item(0);

        Instant now = Instant.now()
            .truncatedTo(ChronoUnit.SECONDS);

        String assertionConsumerServiceUrl = authnRequestElement.getAttribute("AssertionConsumerServiceURL");
        String requestId = authnRequestElement.getAttribute("ID");

        String audience = samlAssertion.audience() == null
            ? issuerElement.getTextContent() : samlAssertion.audience();
        String attributes = createSamlAttribute(GIVEN_NAME_CLAIM, samlAssertion.givenName());

        if (samlAssertion.email() != null) {
            attributes += createSamlAttribute(EMAIL_CLAIM, samlAssertion.email());
        }

        String responseXml = """
            <samlp:Response xmlns:samlp="urn:oasis:names:tc:SAML:2.0:protocol"
                xmlns:saml="urn:oasis:names:tc:SAML:2.0:assertion" ID="%1$s" Version="2.0" IssueInstant="%2$s"
                Destination="%3$s" InResponseTo="%4$s"><saml:Issuer>%5$s</saml:Issuer><samlp:Status><samlp:StatusCode
                Value="urn:oasis:names:tc:SAML:2.0:status:Success"/></samlp:Status><saml:Assertion ID="%6$s"
                Version="2.0" IssueInstant="%2$s"><saml:Issuer>%5$s</saml:Issuer><saml:Subject><saml:NameID
                Format="urn:oasis:names:tc:SAML:2.0:nameid-format:persistent">%7$s</saml:NameID
                ><saml:SubjectConfirmation Method="urn:oasis:names:tc:SAML:2.0:cm:bearer"
                ><saml:SubjectConfirmationData NotOnOrAfter="%8$s" Recipient="%3$s" InResponseTo="%4$s"
                /></saml:SubjectConfirmation></saml:Subject><saml:Conditions NotBefore="%9$s" NotOnOrAfter="%8$s"
                ><saml:AudienceRestriction><saml:Audience>%10$s</saml:Audience></saml:AudienceRestriction
                ></saml:Conditions><saml:AuthnStatement AuthnInstant="%2$s"><saml:AuthnContext
                ><saml:AuthnContextClassRef>urn:oasis:names:tc:SAML:2.0:ac:classes:Password</saml:AuthnContextClassRef
                ></saml:AuthnContext></saml:AuthnStatement><saml:AttributeStatement>%11$s</saml:AttributeStatement
                ></saml:Assertion></samlp:Response>
            """
            .formatted(
                "_" + UUID.randomUUID(), now, assertionConsumerServiceUrl, requestId, getIssuer(),
                "_" + UUID.randomUUID(), samlAssertion.nameId(), now.plusSeconds(300), now.minusSeconds(300), audience,
                attributes);

        return responseXml.getBytes(StandardCharsets.UTF_8);
    }

    static String createOtherCertificate() throws GeneralSecurityException, IOException {
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");

        keyPairGenerator.initialize(2048);

        return encodeCertificate(createCertificate(keyPairGenerator.generateKeyPair()));
    }

    String getCertificate() throws GeneralSecurityException {
        return encodeCertificate(certificate);
    }

    String getIssuer() {
        InetSocketAddress address = httpServer.getAddress();

        return "http://localhost:" + address.getPort();
    }

    static String getNameIdFormat(String samlRequest) throws Exception {
        Element authnRequestElement = parse(inflate(samlRequest)).getDocumentElement();

        Element nameIdPolicyElement = (Element) authnRequestElement.getElementsByTagNameNS("*", "NameIDPolicy")
            .item(0);

        return nameIdPolicyElement == null ? "" : nameIdPolicyElement.getAttribute("Format");
    }

    String getMetadataUri() {
        return getIssuer() + "/metadata";
    }

    void publishMetadataWithAnotherDescriptorWithoutCertificate() {
        this.otherMetadataDescriptors = """
            <md:IDPSSODescriptor protocolSupportEnumeration="urn:oasis:names:tc:SAML:1.1:protocol"
                ><md:SingleSignOnService Binding="urn:mace:shibboleth:1.0:profiles:AuthnRequest" Location="%s/saml1"
                /></md:IDPSSODescriptor>"""
            .formatted(getIssuer());
    }

    void publishMetadataWithoutCertificate() {
        this.metadataKeyDescriptors = "";
    }

    void publishMetadataWithOnlyAnEncryptionCertificate() throws GeneralSecurityException {
        this.metadataKeyDescriptors = createKeyDescriptor("encryption");
    }

    void issueIdToken(String nonce, String subject, String email) throws JOSEException {
        issueIdToken(nonce, subject, email, Map.of());
    }

    void issueIdToken(String nonce, String subject, String email, Map<String, Object> claims) throws JOSEException {
        Instant now = Instant.now();

        JWTClaimsSet.Builder claimsSetBuilder = new JWTClaimsSet.Builder()
            .audience(CLIENT_ID)
            .claim("email", email)
            .claim("nonce", nonce)
            .expirationTime(Date.from(now.plusSeconds(300)))
            .issueTime(Date.from(now))
            .issuer(getIssuer())
            .subject(subject);

        claims.forEach(claimsSetBuilder::claim);

        SignedJWT signedJwt = new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID("key")
                .build(),
            claimsSetBuilder.build());

        signedJwt.sign(new RSASSASigner(keyPair.getPrivate()));

        this.idToken = signedJwt.serialize();
    }

    private static String createSamlAttribute(String name, String value) {
        return """
            <saml:Attribute Name="%s"><saml:AttributeValue>%s</saml:AttributeValue></saml:Attribute>"""
            .formatted(name, value);
    }

    private static String encode(byte[] samlResponse) {
        Base64.Encoder encoder = Base64.getEncoder();

        return encoder.encodeToString(samlResponse);
    }

    private static X509Certificate createCertificate(KeyPair keyPair) throws GeneralSecurityException, IOException {
        AlgorithmIdentifier algorithmIdentifier = new AlgorithmIdentifier(
            PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE);
        Instant now = Instant.now();
        X500Name name = new X500Name("CN=test-identity-provider");

        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();

        V3TBSCertificateGenerator tbsCertificateGenerator = new V3TBSCertificateGenerator();

        tbsCertificateGenerator.setEndDate(new Time(Date.from(now.plus(1, ChronoUnit.DAYS))));
        tbsCertificateGenerator.setIssuer(name);
        tbsCertificateGenerator.setSerialNumber(new ASN1Integer(BigInteger.ONE));
        tbsCertificateGenerator.setSignature(algorithmIdentifier);
        tbsCertificateGenerator.setStartDate(new Time(Date.from(now.minus(1, ChronoUnit.DAYS))));
        tbsCertificateGenerator.setSubject(name);
        tbsCertificateGenerator.setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(publicKey.getEncoded()));

        TBSCertificate tbsCertificate = tbsCertificateGenerator.generateTBSCertificate();

        Signature signature = Signature.getInstance("SHA256withRSA");

        signature.initSign(keyPair.getPrivate());
        signature.update(tbsCertificate.getEncoded("DER"));

        DERSequence certificateSequence = new DERSequence(
            new ASN1Encodable[] {
                tbsCertificate, algorithmIdentifier, new DERBitString(signature.sign())
            });

        CertificateFactory certificateFactory = CertificateFactory.getInstance("X.509");

        return (X509Certificate) certificateFactory.generateCertificate(
            new ByteArrayInputStream(certificateSequence.getEncoded("DER")));
    }

    private String getDiscovery() {
        String issuer = getIssuer();

        return """
            {"issuer":"%1$s","authorization_endpoint":"%1$s/authorize","token_endpoint":"%1$s/token",
            "jwks_uri":"%1$s/jwks","response_types_supported":["code"],"subject_types_supported":["public"],
            "id_token_signing_alg_values_supported":["RS256"]}
            """
            .formatted(issuer);
    }

    private String getJwks() {
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
            .algorithm(JWSAlgorithm.RS256)
            .keyID("key")
            .build();

        JWKSet jwkSet = new JWKSet(rsaKey);

        return jwkSet.toString();
    }

    private String createKeyDescriptor(String use) throws GeneralSecurityException {
        return """
            <md:KeyDescriptor use="%s"><ds:KeyInfo xmlns:ds="http://www.w3.org/2000/09/xmldsig#"><ds:X509Data
                ><ds:X509Certificate>%s</ds:X509Certificate></ds:X509Data></ds:KeyInfo></md:KeyDescriptor>"""
            .formatted(use, encodeCertificate(certificate));
    }

    private static String encodeCertificate(X509Certificate certificate) throws GeneralSecurityException {
        Base64.Encoder encoder = Base64.getEncoder();

        return encoder.encodeToString(certificate.getEncoded());
    }

    private String getMetadata() {
        return """
            <md:EntityDescriptor xmlns:md="urn:oasis:names:tc:SAML:2.0:metadata" entityID="%1$s"><md:IDPSSODescriptor
                WantAuthnRequestsSigned="true"
                protocolSupportEnumeration="urn:oasis:names:tc:SAML:2.0:protocol">%2$s<md:SingleSignOnService
                Binding="urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect" Location="%1$s/saml"
                /></md:IDPSSODescriptor>%3$s</md:EntityDescriptor>
            """
            .formatted(getIssuer(), metadataKeyDescriptors, otherMetadataDescriptors);
    }

    private String getTokenResponse() {
        return """
            {"access_token":"access-token","token_type":"Bearer","expires_in":300,"id_token":"%s"}
            """
            .formatted(idToken);
    }

    private static byte[] inflate(String samlRequest) throws IOException {
        Base64.Decoder decoder = Base64.getDecoder();

        try (InputStream inputStream = new InflaterInputStream(
            new ByteArrayInputStream(decoder.decode(samlRequest)), new Inflater(true))) {

            return inputStream.readAllBytes();
        }
    }

    private static Document parse(byte[] xml) throws Exception {
        DocumentBuilderFactory documentBuilderFactory = DocumentBuilderFactory.newInstance();

        documentBuilderFactory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        documentBuilderFactory.setNamespaceAware(true);

        return documentBuilderFactory.newDocumentBuilder()
            .parse(new ByteArrayInputStream(xml));
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        String contentType = body.startsWith("<") ? "application/samlmetadata+xml" : "application/json";

        exchange.getResponseHeaders()
            .add("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);

        try (OutputStream outputStream = exchange.getResponseBody()) {
            outputStream.write(bytes);
        }
    }

    private byte[] sign(Document document) throws Exception {
        XMLSignatureFactory signatureFactory = XMLSignatureFactory.getInstance("DOM");

        Element responseElement = document.getDocumentElement();

        responseElement.setIdAttribute("ID", true);

        Reference reference = signatureFactory.newReference(
            "#" + responseElement.getAttribute("ID"), signatureFactory.newDigestMethod(DigestMethod.SHA256, null),
            List.of(
                signatureFactory.newTransform(Transform.ENVELOPED, (TransformParameterSpec) null),
                signatureFactory.newTransform(CanonicalizationMethod.EXCLUSIVE, (TransformParameterSpec) null)),
            null, null);

        SignedInfo signedInfo = signatureFactory.newSignedInfo(
            signatureFactory.newCanonicalizationMethod(
                CanonicalizationMethod.EXCLUSIVE, (C14NMethodParameterSpec) null),
            signatureFactory.newSignatureMethod(SignatureMethod.RSA_SHA256, null), List.of(reference));

        KeyInfoFactory keyInfoFactory = signatureFactory.getKeyInfoFactory();

        KeyInfo keyInfo = keyInfoFactory.newKeyInfo(
            List.of(keyInfoFactory.newX509Data(List.of(certificate))));

        XMLSignature xmlSignature = signatureFactory.newXMLSignature(signedInfo, keyInfo);

        Element statusElement = (Element) responseElement.getElementsByTagNameNS("*", "Status")
            .item(0);

        xmlSignature.sign(new DOMSignContext(keyPair.getPrivate(), responseElement, statusElement));

        TransformerFactory transformerFactory = TransformerFactory.newInstance();

        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        transformerFactory.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");

        Transformer transformer = transformerFactory.newTransformer();

        transformer.setOutputProperty(OutputKeys.OMIT_XML_DECLARATION, "yes");

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        transformer.transform(new DOMSource(document), new StreamResult(outputStream));

        return outputStream.toByteArray();
    }

    record SamlAssertion(
        String nameId, @Nullable String email, String givenName, @Nullable String audience) {
    }
}
