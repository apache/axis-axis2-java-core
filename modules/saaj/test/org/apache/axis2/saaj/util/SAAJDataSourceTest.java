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

package org.apache.axis2.saaj.util;

import org.apache.axis2.Constants;
import org.apache.axis2.context.MessageContext;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

public class SAAJDataSourceTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private MessageContext previous;

    @Before
    public void setUp() {
        previous = MessageContext.getCurrentMessageContext();
        MessageContext messageContext = new MessageContext();
        messageContext.setProperty(Constants.Configuration.ATTACHMENT_TEMP_DIR,
                folder.getRoot().getAbsolutePath());
        MessageContext.setCurrentMessageContext(messageContext);
    }

    @After
    public void tearDown() {
        MessageContext.setCurrentMessageContext(previous);
    }

    @Test
    public void testDiskCacheFileIsOnlyAccessibleByOwner() throws Exception {
        byte[] content = "attachment".getBytes("UTF-8");
        SAAJDataSource source = new SAAJDataSource(new ByteArrayInputStream(content),
                SAAJDataSource.MAX_MEMORY_DISK_CACHED, "text/plain", true);

        // getName() writes the content to disk
        assertNotNull(source.getName());
        File file = source.getDiskCacheFile();
        assertEquals(folder.getRoot().getAbsoluteFile(), file.getParentFile());
        if (Files.getFileAttributeView(file.toPath(), PosixFileAttributeView.class) != null) {
            assertEquals("rw-------", PosixFilePermissions.toString(
                    Files.getPosixFilePermissions(file.toPath())));
        }
        try (InputStream in = source.getInputStream()) {
            assertArrayEquals(content, in.readAllBytes());
        }
    }
}
