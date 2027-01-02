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

package org.apache.axis2.deployment;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.apache.axis2.Constants;

import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import junit.framework.TestCase;
import org.apache.commons.io.FileUtils;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;

public class WarBasedAxisConfiguratorTempDirTest extends TestCase {

    public void testArtifactsDirIsUnderContainerTempDir() throws Exception {
        File containerTempDir = Files.createTempDirectory("axis2-ctx-tmp").toFile();
        File stray = new File("_axis2");
        boolean strayExisted = stray.exists();

        ServletContext servletContext = mock(ServletContext.class);
        when(servletContext.getAttribute(ServletContext.TEMPDIR)).thenReturn(containerTempDir);
        when(servletContext.getResourceAsStream("/WEB-INF/conf/axis2.xml")).thenReturn(
                new ByteArrayInputStream("<axisconfig name=\"AxisJava2.0\"/>"
                        .getBytes(StandardCharsets.UTF_8)));
        ServletConfig servletConfig = mock(ServletConfig.class);
        when(servletConfig.getServletContext()).thenReturn(servletContext);

        try {
            WarBasedAxisConfigurator configurator = new WarBasedAxisConfigurator(servletConfig);
            File artifactsDir = (File) configurator.axisConfig.getParameterValue(
                    Constants.Configuration.ARTIFACTS_TEMP_DIR);
            assertEquals(new File(containerTempDir, "_axis2"), artifactsDir);
        } finally {
            if (!strayExisted) {
                stray.delete();
            }
            new File(containerTempDir, "_axis2").delete();
            containerTempDir.delete();
        }
    }

    /**
     * The fallback in java.io.tmpdir must not be a directory that another local account
     * can create, or write next to, beforehand.
     */
    public void testFallbackArtifactsDirIsPrivate() throws Exception {
        String previousTmpDir = System.getProperty("java.io.tmpdir");
        File tmp = Files.createTempDirectory("axis2-shared-tmp").toFile();
        File planted = new File(tmp, "_axis2");
        assertTrue(planted.mkdir());
        // A regular file: no directory can be created in it.
        File unusable = new File(tmp, "unusable");
        assertTrue(unusable.createNewFile());

        ServletContext servletContext = mock(ServletContext.class);
        when(servletContext.getAttribute(ServletContext.TEMPDIR)).thenReturn(unusable);
        when(servletContext.getResourceAsStream("/WEB-INF/conf/axis2.xml")).thenReturn(
                new ByteArrayInputStream("<axisconfig name=\"AxisJava2.0\"/>"
                        .getBytes(StandardCharsets.UTF_8)));
        ServletConfig servletConfig = mock(ServletConfig.class);
        when(servletConfig.getServletContext()).thenReturn(servletContext);

        System.setProperty("java.io.tmpdir", tmp.getAbsolutePath());
        try {
            WarBasedAxisConfigurator configurator = new WarBasedAxisConfigurator(servletConfig);
            File artifactsDir = (File) configurator.axisConfig.getParameterValue(
                    Constants.Configuration.ARTIFACTS_TEMP_DIR);
            assertTrue(artifactsDir.isDirectory());
            File parent = artifactsDir.getParentFile();
            assertEquals("not in a directory of its own", tmp, parent.getParentFile());
            if (Files.getFileAttributeView(parent.toPath(), PosixFileAttributeView.class) != null) {
                assertEquals("rwx------", PosixFilePermissions.toString(
                        Files.getPosixFilePermissions(parent.toPath())));
            }

            assertTrue(new File(parent, "generated.wsdl").createNewFile());
            configurator.cleanup();
            assertFalse("private directory was not removed", parent.exists());
            assertTrue(planted.exists());
        } finally {
            System.setProperty("java.io.tmpdir", previousTmpDir);
            FileUtils.deleteDirectory(tmp);
        }
    }
}
