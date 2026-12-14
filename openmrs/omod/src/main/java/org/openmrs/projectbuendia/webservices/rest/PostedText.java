// Copyright 2026 The Project Buendia Authors
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not
// use this file except in compliance with the License.  You may obtain a copy
// of the License at: http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software distrib-
// uted under the License is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES
// OR CONDITIONS OF ANY KIND, either express or implied.  See the License for
// specific language governing permissions and limitations under the License.

package org.openmrs.projectbuendia.webservices.rest;

import org.apache.commons.lang3.StringEscapeUtils;

import java.util.List;
import java.util.ListIterator;
import java.util.Map;

import javax.servlet.ServletRequest;
import javax.servlet.ServletRequestWrapper;

/**
 * Undoes the HTML encoding that the legacyui module's XSS filter applies to posted
 * bodies, so the text a tablet posts is stored as typed, as it was on OpenMRS 1.10.
 *
 * On core 2.x, legacyui registers org.openmrs.web.xss.XSSFilter on every URL.  For a
 * non-GET request it wraps the request in XSSRequestWrapper, which HTML-encodes the
 * whole body (every &amp;, &lt; and &gt;) before the REST module parses the JSON.  One
 * unescape restores the text as typed (except characters the encoder itself replaces with
 * a space: DEL, noncharacters, lone surrogates).  A body the filter did not wrap is left
 * alone, because decoding unencoded text would corrupt it.
 *
 * This assumes the client sends &amp;, &lt; and &gt; as themselves inside JSON strings, as the
 * tablet's org.json does; a client that JSON-escapes them (Gson's HTML-safe default
 * writes & as a unicode escape) would have a typed entity decoded once more.
 *
 * The check looks for the wrapper in the request chain.  XSSRequestWrapper encodes in
 * getInputStream() only; the REST module reads the body there (Jackson), so an outer
 * wrapper that read getReader() instead would bypass the encoding unseen.
 */
class PostedText {
    static final String XSS_WRAPPER_CLASS = "org.openmrs.web.xss.XSSRequestWrapper";
    private static final int MAX_WRAPPER_DEPTH = 16;

    private PostedText() { }

    /** Whether the XSS filter's wrapper is in the request's wrapper chain. */
    static boolean wasEncodedByXssFilter(ServletRequest request) {
        for (int i = 0; request != null && i < MAX_WRAPPER_DEPTH; i++) {
            if (XSS_WRAPPER_CLASS.equals(request.getClass().getName())) {
                return true;
            }
            if (!(request instanceof ServletRequestWrapper)) {
                return false;
            }
            request = ((ServletRequestWrapper) request).getRequest();
        }
        return false;
    }

    /** Decodes every string in the posted data in place, if the XSS filter encoded the request. */
    static void decodeIfEncoded(Map<String, Object> data, ServletRequest request) {
        if (data != null && wasEncodedByXssFilter(request)) {
            decodeMap(data);
        }
    }

    /** Decodes every string value in the map, recursively through nested maps and lists. */
    static void decodeMap(Map<String, Object> map) {
        for (Map.Entry<String, Object> entry : map.entrySet()) {
            entry.setValue(decode(entry.getValue()));
        }
    }

    @SuppressWarnings("unchecked")
    static Object decode(Object value) {
        if (value instanceof String) {
            return StringEscapeUtils.unescapeHtml4((String) value);
        }
        if (value instanceof Map) {
            decodeMap((Map<String, Object>) value);
            return value;
        }
        if (value instanceof List) {
            for (ListIterator<Object> it = ((List<Object>) value).listIterator(); it.hasNext(); ) {
                it.set(decode(it.next()));
            }
            return value;
        }
        return value;
    }
}
