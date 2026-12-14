// Copyright 2015 The Project Buendia Authors
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not
// use this file except in compliance with the License.  You may obtain a copy
// of the License at: http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software distrib-
// uted under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES
// OR CONDITIONS OF ANY KIND, either express or implied.  See the License for
// specific language governing permissions and limitations under the License.

package org.projectbuendia.openmrs;

import org.junit.Test;
import org.openmrs.api.DatatypeService;
import org.openmrs.api.context.Context;
import org.openmrs.api.db.ClobDatatypeStorage;
import org.openmrs.test.BaseModuleContextSensitiveTest;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Tests {@link XformXsltSeed}. */
public class XformXsltSeedTest extends BaseModuleContextSensitiveTest {
    private final DatatypeService service = Context.getDatatypeService();

    private String stored() {
        return service.getClobDatatypeStorageByUuid(XformXsltSeed.CLOB_UUID).getValue();
    }

    @Test
    public void writesTheXsltOnAFreshDatabase() {
        assertTrue(XformXsltSeed.ensure());
        assertEquals(XformXsltSeed.read(), stored());
        assertTrue(stored().contains("xsl:stylesheet"));
    }

    @Test
    public void leavesAMatchingRowAlone() {
        XformXsltSeed.ensure();
        assertFalse(XformXsltSeed.ensure());
    }

    @Test
    public void replacesOtherText() {
        ClobDatatypeStorage clob = new ClobDatatypeStorage();
        clob.setUuid(XformXsltSeed.CLOB_UUID);
        clob.setValue("<old/>");
        service.saveClobDatatypeStorage(clob);

        assertTrue(XformXsltSeed.ensure());
        assertEquals(XformXsltSeed.read(), stored());
    }
}
