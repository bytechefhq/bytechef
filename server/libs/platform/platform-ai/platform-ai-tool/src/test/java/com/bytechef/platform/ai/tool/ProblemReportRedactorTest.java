/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.platform.ai.tool;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * @author Ivica Cardic
 */
class ProblemReportRedactorTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "mail jane.doe+x@acme.co.uk now|mail [email removed] now",
        "mail \u010dedo.\u010dar@acme.com now|mail [email removed] now",
        "mail \u010d\u0161@acme.com now|mail [email removed] now",
        "open https://acme.example.com/a?b=c now|open [url removed] now",
        "open postgres://admin:pw@db/prod now|open [url removed] now",
        "open www.acme.com/x now|open [url removed] now",
        "open acme.example.com/x now|open [host removed] now",
        "open shop.acme.hr. Then|open [host removed]. Then",
        "open localhost:8080/api now|open [host removed] now",
        "open db.acme.internal now|open [host removed] now",
        "open db-prod:5432 now|open [host removed] now",
        "used sk-abcdefghijklmnop now|used [secret removed] now",
        "used glpat-abcdefghij now|used [secret removed] now",
        "used hf_abcdefghij now|used [secret removed] now",
        "used SG.abcdef.ghijkl now|used [secret removed] now",
        "used xoxb-123-abc now|used [secret removed] now",
        "used AKIAIOSFODNN7EXAMPLE now|used [secret removed] now",
        "used 9f86d081884c7d659a2feaa0c55ad015 now|used [secret removed] now",
        "used wJalrXUtnFEMI/K7MDENG/bPxRfiCYEXAMPLEKEY now|used [secret removed] now",
        "used MTIzNDU2Nzg5MDEyMzQ1Njc4.GabcDE.abcdefghijklmnopqrstuvwxyz now|used [secret removed] now",
        "jwt eyJhbGciOi.eyJzdWIi.c2ln now|jwt [secret removed] now",
        "header Authorization: Bearer abcdefgh now|header [secret removed]",
        "sent bearer abcdefghij now|sent [secret removed] now",
        "sent basic dXNlcjpwYXNz= now|sent [secret removed] now",
        "with password=hunter2 now|with [secret removed]",
        "with password: correct horse battery|with [secret removed]",
        "with pwd=hunter2|with [secret removed]",
        "with pass: hunter2|with [secret removed]",
        "with api key: hunter2|with [secret removed]",
        "with client_secret: hunter2|with [secret removed]",
        "with cookie: a=b; c=d|with [secret removed]",
        "the password is hunter2 now|the [secret removed] now",
        "id 123e4567-e89b-12d3-a456-426614174000 now|id [id removed] now",
        "opened workflow 1050 now|opened workflow [id removed] now",
        "opened workflowId=1050 now|opened workflowId=[id removed] now",
        "used connection id 1051 now|used connection id [id removed] now",
        "for customer id 12345678 now|for customer id [id removed] now",
        "read /Users/jane/report.csv now|read [path removed] now",
        "read /Users/Jane Doe/report.csv now|read [path removed] now",
        "read C:\\Users\\jane\\report.csv now|read [path removed] now",
        "host 10.20.30.40 now|host [address removed] now",
        "host 2001:db8:0:0:0:0:2:1 now|host [address removed] now",
        "host fe80::1ff:fe23:4567:890a now|host [address removed] now",
        "host fd00::1 now|host [address removed] now",
        "host FD00::1 now|host [address removed] now",
        "host ::1 now|host [address removed] now",
        "host fd00:: now|host [address removed] now",
        "host fd00::/8 now|host [address removed]/8 now",
        "host 2001:db8::1. Then|host [address removed]. Then",
        "host fd00::1: refused|host [address removed]: refused",
        "host:fd00::1 now|host:[address removed] now",
        "host [fd00::1]:8080 now|host [[address removed]]:8080 now",
        "host fe80::1%en0 now|host [address removed] now",
        "host ::ffff:10.20.30.40 now|host [address removed] now",
        "host 64:ff9b::10.20.30.40 now|host [address removed] now",
        "call +385 91 123 4567 now|call [number removed] now"
    })
    void testRedactRemovesSensitiveValues(String text, String redactedText) {
        assertThat(ProblemReportRedactor.redact(text)).isEqualTo(redactedText);
    }

    @Test
    void testRedactRemovesAPrivateKey() {
        String text = "Key -----BEGIN RSA PRIVATE KEY-----\nabc\ndef\n-----END RSA PRIVATE KEY----- now";

        assertThat(ProblemReportRedactor.redact(text)).isEqualTo("Key [secret removed] now");
    }

    @Test
    void testRedactRemovesAQuotedSecretWithEscapedQuotes() {
        assertThat(ProblemReportRedactor.redact("{\"password\": \"hun\\\"ter2\"}\nnext"))
            .doesNotContain("hun", "ter2")
            .endsWith("\nnext");
    }

    @ParameterizedTest
    @ValueSource(
        strings = {
            "The googleSheets/v1/insertRow action got the wrong column",
            "A basic understanding of the token limit", "ByteChef 0.40.0 on 2026-12-15 failed with a TypeError",
            "Started at 2026-12-15 10:20:30", "IllegalArgumentException in updateWorkflow",
            "OAuth2AuthenticationException was thrown", "com.bytechef.component.exception.ProviderException",
            "WorkflowFacade.java:120 in workflow.json", "The token is missing and the password is required",
            "1. Enter the password:\n2. Click save", "HTTP 404 after 3 steps", "The bearer authentication failed",
            "The skeletonWorkflow task stayed empty", "Used std::vector and Facade::add", "Split on :: in the text",
            "Took 10:20:30 at most"
        })
    void testRedactKeepsOrdinaryText(String text) {
        assertThat(ProblemReportRedactor.redact(text)).isEqualTo(text);
    }

    @Test
    void testRedactDefusesMentions() {
        assertThat(ProblemReportRedactor.redact("ask @octocat")).isEqualTo("ask octocat");
    }

    @Test
    void testRedactOfNullIsEmpty() {
        assertThat(ProblemReportRedactor.redact(null)).isEmpty();
    }
}
