/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */

package org.apache.axis2.builder;

import junit.framework.TestCase;
import org.apache.axiom.om.OMElement;
import org.apache.axiom.om.OMSourcedElement;
import org.apache.axiom.soap.SOAPEnvelope;
import org.apache.axis2.builder.unknowncontent.UnknownContentBuilder;
import org.apache.axis2.builder.unknowncontent.UnknownContentOMDataSource;
import org.apache.axis2.context.ConfigurationContext;
import org.apache.axis2.context.MessageContext;
import org.apache.axis2.description.Parameter;
import org.apache.axis2.engine.AxisConfiguration;
import org.apache.axis2.kernel.TransportUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Unit tests for the request-body ceilings applied by the message builders that
 * read the transport stream directly.
 */
public class RequestSizeLimitsTest extends TestCase {

    private AxisConfiguration axisConfiguration;
    private MessageContext messageContext;

    protected void setUp() throws Exception {
        super.setUp();
        axisConfiguration = new AxisConfiguration();
        ConfigurationContext configurationContext = new ConfigurationContext(axisConfiguration);
        messageContext = configurationContext.createMessageContext();
    }

    public void testDefaultsApplyWhenUnconfigured() {
        assertEquals(RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE,
                RequestSizeLimits.resolve(messageContext,
                        RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE,
                        RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE));
    }

    public void testConfiguredValueOverridesDefault() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE, "4096"));
        assertEquals(4096L, RequestSizeLimits.resolve(messageContext,
                RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE,
                RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE));
    }

    /** A negative value is the documented way back to the old unbounded behaviour. */
    public void testNegativeValueMeansUnlimited() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE, "-1"));
        assertEquals(RequestSizeLimits.UNLIMITED, RequestSizeLimits.resolve(messageContext,
                RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE,
                RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE));
    }

    /** A typo in axis2.xml must not silently remove the ceiling. */
    public void testGarbageValueFallsBackToTheDefault() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE, "not-a-number"));
        assertEquals(RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE,
                RequestSizeLimits.resolve(messageContext,
                        RequestSizeLimits.MULTIPART_MAX_REQUEST_SIZE,
                        RequestSizeLimits.DEFAULT_MULTIPART_MAX_REQUEST_SIZE));
    }

    public void testBoundedStreamPassesBodiesWithinTheLimit() throws Exception {
        InputStream in = BoundedInputStream.wrap(
                new ByteArrayInputStream(new byte[512]), 1024);
        assertEquals(512, readFully(in));
    }

    public void testBoundedStreamRejectsAnOversizedBody() {
        InputStream in = BoundedInputStream.wrap(
                new ByteArrayInputStream(new byte[4096]), 1024);
        try {
            readFully(in);
            fail("Reading past the ceiling should have failed");
        } catch (IOException expected) {
            assertTrue("The failure should name the limit",
                    expected.getMessage().contains("1024"));
        }
    }

    /**
     * Failing rather than reporting end-of-stream matters: a truncated body would
     * otherwise be parsed as if it were the whole message.
     */
    public void testBoundedStreamFailsRatherThanTruncatingByteAtATime() {
        InputStream in = BoundedInputStream.wrap(new ByteArrayInputStream(new byte[8]), 4);
        try {
            for (int i = 0; i < 8; i++) {
                in.read();
            }
            fail("Reading past the ceiling should have failed");
        } catch (IOException expected) {
            // expected
        }
    }

    public void testUnlimitedLeavesTheStreamUnwrapped() {
        InputStream original = new ByteArrayInputStream(new byte[8]);
        assertSame(original, BoundedInputStream.wrap(original, RequestSizeLimits.UNLIMITED));
    }

    private int readFully(InputStream in) throws IOException {
        byte[] buffer = new byte[256];
        int total = 0;
        int n;
        while ((n = in.read(buffer, 0, buffer.length)) != -1) {
            total += n;
        }
        return total;
    }

    /**
     * The ceilings the form builders had were avoidable: the caller picks the
     * builder by choosing the Content-Type, so multipart/related and a plain SOAP
     * body needed their own.
     */
    public void testMtomAndSoapCeilingsHaveDefaults() throws Exception {
        assertEquals(RequestSizeLimits.DEFAULT_MTOM_MAX_REQUEST_SIZE,
                RequestSizeLimits.resolve(messageContext,
                        RequestSizeLimits.MTOM_MAX_REQUEST_SIZE,
                        RequestSizeLimits.DEFAULT_MTOM_MAX_REQUEST_SIZE));
        assertEquals(RequestSizeLimits.DEFAULT_SOAP_MAX_REQUEST_SIZE,
                RequestSizeLimits.resolve(messageContext,
                        RequestSizeLimits.SOAP_MAX_REQUEST_SIZE,
                        RequestSizeLimits.DEFAULT_SOAP_MAX_REQUEST_SIZE));
    }

    public void testMtomCeilingIsConfigurable() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.MTOM_MAX_REQUEST_SIZE, "8192"));
        assertEquals(8192L, RequestSizeLimits.resolve(messageContext,
                RequestSizeLimits.MTOM_MAX_REQUEST_SIZE,
                RequestSizeLimits.DEFAULT_MTOM_MAX_REQUEST_SIZE));
    }

    public void testSoapCeilingCanBeOptedOut() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "-1"));
        assertEquals(RequestSizeLimits.UNLIMITED, RequestSizeLimits.resolve(messageContext,
                RequestSizeLimits.SOAP_MAX_REQUEST_SIZE,
                RequestSizeLimits.DEFAULT_SOAP_MAX_REQUEST_SIZE));
    }

    /**
     * application/xml is registered for every configuration, so the plain SOAP
     * ceiling was avoided by sending the same body with that Content-Type.
     */
    public void testApplicationXMLBuilderIsBounded() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        try {
            readPOXText(1000);
            fail("An over-sized application/xml body was read in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testApplicationXMLBuilderAcceptsABodyUnderTheCeiling() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        assertEquals("AAAAAAAA", readPOXText(8));
    }

    /**
     * DataSourceBuilder copies the whole body into a byte[], so it was unbounded
     * for any content type a deployment registers it for.
     */
    public void testDataSourceBuilderIsBounded() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        try {
            new DataSourceBuilder().processDocument(
                    new ByteArrayInputStream(new byte[4096]), "application/octet-stream",
                    messageContext);
            fail("An over-sized body was copied in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testDataSourceBuilderAcceptsABodyUnderTheCeiling() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        assertNotNull(new DataSourceBuilder().processDocument(
                new ByteArrayInputStream(new byte[8]), "application/octet-stream",
                messageContext));
    }

    /**
     * A content type with no registered builder falls through to a default SOAP
     * or POX parse in TransportUtils, which has to honour the same ceiling.
     */
    public void testUnregisteredContentTypeIsBoundedForSOAP() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "256"));
        try {
            buildWithoutABuilder(soapBody(4096));
            fail("An over-sized body with an unregistered content type was read in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testUnregisteredContentTypeIsBoundedForREST() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "256"));
        messageContext.setDoingREST(true);
        try {
            buildWithoutABuilder("<a>" + padding(4096) + "</a>");
            fail("An over-sized body with an unregistered content type was read in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testUnregisteredContentTypeAcceptsABodyUnderTheCeiling() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "256"));
        assertNotNull(buildWithoutABuilder(soapBody(8)));
    }

    /**
     * The opt-in fallback builder hands the stream on as a data handler instead
     * of parsing it, so the ceiling has to travel with the stream.
     */
    public void testUnknownContentBuilderIsBounded() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        try {
            readUnknownContent(4096);
            fail("An over-sized body was read in full through the fallback builder");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testUnknownContentBuilderAcceptsABodyUnderTheCeiling() throws Exception {
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        assertEquals(8, readUnknownContent(8));
    }

    private int readUnknownContent(int length) throws Exception {
        OMSourcedElement element = (OMSourcedElement) new UnknownContentBuilder().processDocument(
                new ByteArrayInputStream(new byte[length]), "application/x-no-such-builder",
                messageContext);
        InputStream in = ((UnknownContentOMDataSource) element.getDataSource())
                .getContent().getInputStream();
        int total = 0;
        byte[] buffer = new byte[512];
        for (int n; (n = in.read(buffer)) != -1; ) {
            total += n;
        }
        return total;
    }

    private OMElement buildWithoutABuilder(String body) throws Exception {
        OMElement element = TransportUtils.createDocumentElement(
                "application/x-no-such-builder", messageContext,
                new ByteArrayInputStream(body.getBytes("UTF-8")));
        // The fallback parses lazily; read the body the way a receiver does.
        element.build();
        return element;
    }

    private static String soapBody(int length) {
        return "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"><s:Body><a>"
                + padding(length) + "</a></s:Body></s:Envelope>";
    }

    private static String padding(int length) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            sb.append('A');
        }
        return sb.toString();
    }

    /** Builds an application/xml body and reads its content the way a receiver does. */
    private String readPOXText(int length) throws Exception {
        StringBuilder sb = new StringBuilder("<a>");
        for (int i = 0; i < length; i++) {
            sb.append('A');
        }
        sb.append("</a>");
        SOAPEnvelope envelope = (SOAPEnvelope) new ApplicationXMLBuilder().processDocument(
                new ByteArrayInputStream(sb.toString().getBytes("UTF-8")),
                "application/xml", messageContext);
        return envelope.getBody().getFirstElement().getText();
    }

    private static void assertExceedsCeiling(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c.getMessage() != null && c.getMessage().contains("exceeds the configured maximum")) {
                return;
            }
        }
        fail("Expected the request-size ceiling to be hit, got " + t);
    }
}
