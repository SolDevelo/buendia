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

import org.apache.commons.io.IOUtils;
import org.openmrs.api.DatatypeService;
import org.openmrs.api.context.Context;
import org.openmrs.api.db.ClobDatatypeStorage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Keeps the XSLT that turns a submitted XForm into HL7 in the database. XForms reads it from
 * clob_datatype_storage under a fixed uuid (each form's ".xFormXslt" form resource points at it),
 * so a fresh database needs it before the first form is saved. The text ships in this module.
 */
public class XformXsltSeed {
    public static final String CLOB_UUID = "buendia_clob_xform_instance_xslt";
    static final String RESOURCE = "/obs.xFormXslt";

    /** Writes the module's XSLT when the row is missing or holds other text; true if it wrote. */
    public static boolean ensure() {
        String xslt = read();
        DatatypeService service = Context.getDatatypeService();
        ClobDatatypeStorage clob = service.getClobDatatypeStorageByUuid(CLOB_UUID);
        if (clob != null && xslt.equals(clob.getValue())) return false;
        if (clob == null) {
            clob = new ClobDatatypeStorage();
            clob.setUuid(CLOB_UUID);
        }
        clob.setValue(xslt);
        service.saveClobDatatypeStorage(clob);
        return true;
    }

    static String read() {
        try (InputStream in = XformXsltSeed.class.getResourceAsStream(RESOURCE)) {
            if (in == null) throw new IllegalStateException(RESOURCE + " is missing from the module");
            // Trimmed: core trims a saved value's leading and trailing whitespace, so the stored
            // text must compare equal to what was read, or the row is rewritten at every start.
            return IOUtils.toString(in, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + RESOURCE, e);
        }
    }
}
