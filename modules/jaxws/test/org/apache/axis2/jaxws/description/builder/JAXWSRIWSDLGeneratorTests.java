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

package org.apache.axis2.jaxws.description.builder;

import junit.framework.TestCase;
import org.apache.axis2.Constants;
import org.apache.axis2.description.AxisService;
import org.apache.axis2.description.WSDL11ToAxisServiceBuilder;
import org.apache.axis2.engine.AxisConfiguration;
import org.apache.commons.io.FileUtils;

import jakarta.jws.WebService;
import jakarta.xml.ws.WebServiceException;
import javax.wsdl.Definition;
import javax.xml.namespace.QName;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;

public class JAXWSRIWSDLGeneratorTests extends TestCase {

    private static final String NAMESPACE = "urn:pay";

    @WebService(serviceName = "PayService", targetNamespace = NAMESPACE)
    public static class Pay {
        public String pay(String order) {
            return order;
        }
    }

    public static class NotAService {
    }

    private String previousTmpDir;
    private File tmp;

    @Override
    protected void setUp() throws Exception {
        previousTmpDir = System.getProperty("java.io.tmpdir");
        tmp = Files.createTempDirectory("axis2-wsgen").toFile();
        System.setProperty("java.io.tmpdir", tmp.getAbsolutePath());
    }

    @Override
    protected void tearDown() throws Exception {
        System.setProperty("java.io.tmpdir", previousTmpDir);
        FileUtils.deleteDirectory(tmp);
    }

    /**
     * Another local account can create a directory in the shared temp directory before
     * the server does. The WSDL and schema files in it must not be used.
     */
    public void testFilesPlantedInSharedTempDirAreNotUsed() throws Exception {
        File planted = new File(tmp, "_axis2" + Pay.class.getName() + "_PayService");
        assertTrue(planted.mkdir());
        write(new File(planted, "evil.wsdl"),
                "<definitions xmlns='http://schemas.xmlsoap.org/wsdl/' targetNamespace='urn:planted'/>");
        write(new File(planted, "evil.xsd"),
                "<schema xmlns='http://www.w3.org/2001/XMLSchema' targetNamespace='urn:planted'/>");

        AxisService service = newService(Pay.class, null);
        JAXWSRIWSDLGenerator generator = new JAXWSRIWSDLGenerator(service);

        assertEquals(NAMESPACE, generator.getWSDL(service).getTargetNamespace());
        assertNotNull(generator.getSchema(service, "PayService_schema1.xsd"));
        assertNull("planted schema was read", generator.getSchema(service, "evil.xsd"));
        assertEquals("planted directory was written to", 2, planted.list().length);
    }

    public void testOutputDirectoryIsPrivate() throws Exception {
        AxisService service = newService(Pay.class, null);
        new JAXWSRIWSDLGenerator(service).getWSDL(service);

        File[] created = tmp.listFiles();
        assertEquals(1, created.length);
        Path directory = created[0].toPath();
        if (Files.getFileAttributeView(directory, PosixFileAttributeView.class) != null) {
            assertEquals("rwx------",
                    PosixFilePermissions.toString(Files.getPosixFilePermissions(directory)));
        }
    }

    /**
     * With useGeneratedWSDLinJAXWS an AxisService is built from the Definition, which
     * reads the generated schema files again.
     */
    public void testAxisServiceCanBeBuiltFromGeneratedWSDL() throws Exception {
        AxisService service = newService(Pay.class, null);
        Definition definition = new JAXWSRIWSDLGenerator(service).getWSDL(service);

        AxisService built = new WSDL11ToAxisServiceBuilder(definition,
                new QName(NAMESPACE, "PayService"), "PayPort").populateService();
        assertNotNull(built.getOperation(new QName(NAMESPACE, "pay")));
        assertNotNull(built.getSchemaElement(new QName(NAMESPACE, "pay")));
    }

    public void testNothingIsLeftWhenGenerationFails() throws Exception {
        AxisService service = newService(NotAService.class, null);
        try {
            new JAXWSRIWSDLGenerator(service).getWSDL(service);
            fail("NotAService has no WebService annotation");
        } catch (WebServiceException e) {
            assertEquals(0, tmp.list().length);
        }
    }

    /**
     * The configured value is the start of the output directory's name, not its parent.
     */
    public void testConfiguredArtifactsDirIsStartOfOutputName() throws Exception {
        File artifacts = new File(tmp, "artifacts");
        AxisService service = newService(Pay.class, artifacts);
        assertEquals(NAMESPACE,
                new JAXWSRIWSDLGenerator(service).getWSDL(service).getTargetNamespace());

        File output = new File(artifacts.getPath() + Pay.class.getName() + "_PayService");
        assertTrue(new File(output, "PayService.wsdl").isFile());
        assertFalse("output is next to the configured directory, not in it", artifacts.exists());
        assertEquals("only the configured location is used", 1, tmp.list().length);
    }

    private static AxisService newService(Class<?> implementation, File artifacts) throws Exception {
        AxisConfiguration configuration = new AxisConfiguration();
        if (artifacts != null) {
            configuration.addParameter(Constants.Configuration.ARTIFACTS_TEMP_DIR, artifacts);
        }
        AxisService service = new AxisService("PayService");
        service.addParameter(Constants.SERVICE_CLASS, implementation.getName());
        configuration.addService(service);
        return service;
    }

    private static void write(File file, String content) throws Exception {
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
    }
}
