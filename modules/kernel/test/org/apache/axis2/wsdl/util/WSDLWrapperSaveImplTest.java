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

package org.apache.axis2.wsdl.util;

import junit.framework.TestCase;

import javax.wsdl.Definition;
import javax.wsdl.factory.WSDLFactory;
import javax.xml.namespace.QName;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;

public class WSDLWrapperSaveImplTest extends TestCase {

    /**
     * The saved definition is read back with an ObjectInputStream, so other local users
     * must not get access to the file.
     */
    public void testSavedDefinitionIsOnlyAccessibleByOwner() throws Exception {
        QName name = new QName("urn:test", "Test");
        Definition definition = WSDLFactory.newInstance().newDefinition();
        definition.setQName(name);

        WSDLWrapperSaveImpl wrapper = new WSDLWrapperSaveImpl(definition);
        Field field = WSDLWrapperSaveImpl.class.getDeclaredField("savedDefinitionFile");
        field.setAccessible(true);
        File file = (File) field.get(wrapper);
        assertNotNull("definition was not saved", file);
        try {
            if (Files.getFileAttributeView(file.toPath(), PosixFileAttributeView.class) != null) {
                assertEquals("rw-------", PosixFilePermissions.toString(
                        Files.getPosixFilePermissions(file.toPath())));
            }
            Definition restored = wrapper.getUnwrappedDefinition();
            assertNotSame(definition, restored);
            assertEquals(name, restored.getQName());
        } finally {
            file.delete();
        }
    }
}
