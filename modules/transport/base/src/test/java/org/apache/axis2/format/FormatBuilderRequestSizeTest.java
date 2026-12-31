/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the Apache License, Version 2.0 (the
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

package org.apache.axis2.format;

import junit.framework.TestCase;
import org.apache.axiom.om.OMElement;
import org.apache.axis2.builder.RequestSizeLimits;
import org.apache.axis2.context.ConfigurationContext;
import org.apache.axis2.context.MessageContext;
import org.apache.axis2.description.Parameter;
import org.apache.axis2.engine.AxisConfiguration;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * The format builders read the transport stream directly, so they have to
 * honour the same request-body ceiling as the other stream-reading builders:
 * the caller picks the builder by choosing the Content-Type.
 */
public class FormatBuilderRequestSizeTest extends TestCase {

    private MessageContext messageContext;

    protected void setUp() throws Exception {
        super.setUp();
        AxisConfiguration axisConfiguration = new AxisConfiguration();
        axisConfiguration.addParameter(
                new Parameter(RequestSizeLimits.SOAP_MAX_REQUEST_SIZE, "64"));
        ConfigurationContext configurationContext =
                new ConfigurationContext(axisConfiguration);
        messageContext = configurationContext.createMessageContext();
    }

    public void testBinaryBuilderRejectsOversizedBody() throws Exception {
        try {
            new BinaryBuilder().processDocument(
                    new ByteArrayInputStream(new byte[4096]),
                    "application/octet-stream", messageContext);
            fail("An over-sized binary body was copied in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testBinaryBuilderAcceptsBodyUnderCeiling() throws Exception {
        assertNotNull(new BinaryBuilder().processDocument(
                new ByteArrayInputStream(new byte[8]),
                "application/octet-stream", messageContext));
    }

    public void testPlainTextBuilderRejectsOversizedBody() throws Exception {
        char[] chars = new char[4096];
        Arrays.fill(chars, 'A');
        OMElement element = new PlainTextBuilder().processDocument(
                new ByteArrayInputStream(
                        new String(chars).getBytes(StandardCharsets.UTF_8)),
                "text/plain; charset=UTF-8", messageContext);
        try {
            element.getText();
            fail("An over-sized text body was read in full");
        } catch (Exception e) {
            assertExceedsCeiling(e);
        }
    }

    public void testPlainTextBuilderAcceptsBodyUnderCeiling() throws Exception {
        OMElement element = new PlainTextBuilder().processDocument(
                new ByteArrayInputStream("AAAAAAAA".getBytes(StandardCharsets.UTF_8)),
                "text/plain; charset=UTF-8", messageContext);
        assertEquals("AAAAAAAA", element.getText());
    }

    private void assertExceedsCeiling(Throwable e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause.getMessage() != null
                    && cause.getMessage().contains("exceeds the configured maximum")) {
                return;
            }
            cause = cause.getCause();
        }
        fail("Expected the request-size ceiling to be named, got: " + e);
    }
}
