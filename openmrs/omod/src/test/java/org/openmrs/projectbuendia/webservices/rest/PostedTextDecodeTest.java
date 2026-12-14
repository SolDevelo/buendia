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

import org.junit.Test;
import org.openmrs.web.xss.XSSRequestWrapper;
import org.owasp.encoder.Encode;
import org.springframework.mock.web.MockHttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequestWrapper;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/** PostedText undoes legacyui's XSS encoding of posted bodies, and only that. */
public class PostedTextDecodeTest {
    private static final String[] SAMPLES = {
        "O'Brien <b>&",
        "a typed &amp;amp; entity",
        "Ngoyi-Kabèya",
        "<form uuid=\"f\"><note>1 &lt; 2 &amp; \"q\"</note></form>",
        "{\"json\": \"inside a string\"}",
        "plain text"
    };

    private static MockHttpServletRequest post(String body) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/ws/rest/buendia/patients");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        request.setContentType("application/json");
        return request;
    }

    /**
     * What the REST module reads through legacyui's XSSRequestWrapper: its getInputStream()
     * runs Encode.forHtmlContent over the whole body (legacyui 2.1.0, javap).  The real
     * wrapper is off the test classpath (see the stand-in's comment); live row T1 covers it.
     */
    private static String encodedByXssWrapper(String text) {
        return Encode.forHtmlContent(text);
    }

    @Test public void oneDecodeRestoresWhatTheXssWrapperEncoded() {
        for (String sample : SAMPLES) {
            assertEquals(sample, PostedText.decode(encodedByXssWrapper(sample)));
        }
    }

    @Test public void theEncoderReallyEncodes() {
        assertEquals("O'Brien &lt;b&gt;&amp;", encodedByXssWrapper("O'Brien <b>&"));
    }

    @Test public void findsTheXssWrapperAnywhereInTheChain() {
        XSSRequestWrapper xss = new XSSRequestWrapper(post("{}"));
        assertTrue(PostedText.wasEncodedByXssFilter(xss));
        assertTrue(PostedText.wasEncodedByXssFilter(new HttpServletRequestWrapper(xss)));
        assertTrue(PostedText.wasEncodedByXssFilter(
            new HttpServletRequestWrapper(new HttpServletRequestWrapper(xss))));
    }

    @Test public void anUnwrappedRequestIsNotEncoded() {
        assertFalse(PostedText.wasEncodedByXssFilter(post("{}")));
        assertFalse(PostedText.wasEncodedByXssFilter(new HttpServletRequestWrapper(post("{}"))));
        assertFalse(PostedText.wasEncodedByXssFilter(null));
    }

    @Test public void decodesNestedMapsAndListsAndLeavesOtherValues() {
        Map<String, Object> obs = new LinkedHashMap<>();
        obs.put("value_text", "1 &lt; 2");
        obs.put("value_number", 72.5);
        List<Object> observations = new ArrayList<Object>(Arrays.asList(obs, "x &amp; y", 3));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("family_name", "O'Brien &lt;b&gt;&amp;");
        data.put("observations", observations);
        data.put("sex", null);
        data.put("voided", Boolean.TRUE);

        PostedText.decodeIfEncoded(data, new XSSRequestWrapper(post("{}")));

        assertEquals("O'Brien <b>&", data.get("family_name"));
        assertSame(observations, data.get("observations"));
        assertEquals("1 < 2", obs.get("value_text"));
        assertEquals(72.5, obs.get("value_number"));
        assertEquals("x & y", observations.get(1));
        assertEquals(3, observations.get(2));
        assertEquals(null, data.get("sex"));
        assertEquals(Boolean.TRUE, data.get("voided"));
    }

    @Test public void leavesTheBodyAloneWhenTheFilterDidNotWrapTheRequest() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("note", "a typed &amp; stays");
        PostedText.decodeIfEncoded(data, post("{}"));
        assertEquals("a typed &amp; stays", data.get("note"));
    }
}
