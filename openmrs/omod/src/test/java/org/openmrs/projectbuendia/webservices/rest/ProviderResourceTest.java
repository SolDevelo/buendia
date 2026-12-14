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
import org.openmrs.Person;
import org.openmrs.PersonName;
import org.openmrs.Provider;
import org.openmrs.api.context.Context;
import org.openmrs.module.webservices.rest.SimpleObject;
import org.openmrs.test.SkipBaseSetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/** REST API tests for ProviderResource. */
@SkipBaseSetup public class ProviderResourceTest extends BaseApiRequestTest {
    // The provider in the base test data file.
    private static final String OBSERVER_UUID = "0a828bd6-d63c-4acc-b987-2400f2ab8c4c";

    public String[] getInitialDataFiles() {
        return new String[] {
            "org/openmrs/projectbuendia/webservices/rest/base-test-data.xml"
        };
    }

    @Override public String getURI() {
        return "/providers";
    }

    @Override public String getUuid() {
        return OBSERVER_UUID;
    }

    @Override public long getAllCount() {
        // The observer in the base test data.  The guest provider is created once, when
        // the resource is first built, and is not in the per-test database.
        return 1;
    }

    private SimpleObject post(String givenName, String familyName) throws Exception {
        SimpleObject input = new SimpleObject()
            .add("given_name", givenName)
            .add("family_name", familyName);
        return deserialize(handle(newPostRequest(getURI(), input)));
    }

    @Test public void createsPersonBackedProvider() throws Exception {
        SimpleObject response = post("Jane", "Mukendi");
        assertEquals("Jane Mukendi", response.get("full_name"));
        assertEquals("Jane", response.get("given_name"));
        assertEquals("Mukendi", response.get("family_name"));

        Provider stored = providerService.getProviderByUuid((String) response.get("uuid"));
        Person person = stored.getPerson();
        assertNotNull(person);
        assertEquals("Jane", person.getGivenName());
        assertEquals("Mukendi", person.getFamilyName());
    }

    @Test public void aBlankNamePartIsStoredAsPlaceholderAndAnsweredBlank() throws Exception {
        SimpleObject response = post("", "Kabila");
        assertEquals("Kabila", response.get("full_name"));
        assertEquals("", response.get("given_name"));
        assertEquals("Kabila", response.get("family_name"));
        Provider stored = providerService.getProviderByUuid((String) response.get("uuid"));
        assertEquals(".", stored.getPerson().getGivenName());

        response = post("Amani", "");
        assertEquals("Amani", response.get("full_name"));
        assertEquals("", response.get("family_name"));
    }

    @Test public void aProviderCreatedElsewhereShowsMiddleNameAndNoFamilyName() throws Exception {
        // As LIME or O3 may create one: core 2.x needs only a given name.
        Person person = new Person();
        person.addName(new PersonName("Jean", "Pierre", null));
        person.setGender("M");
        Context.getPersonService().savePerson(person);
        Provider provider = new Provider();
        provider.setPerson(person);
        provider.setIdentifier("LIME-1");
        providerService.saveProvider(provider);

        SimpleObject response = deserialize(handle(newGetRequest(getURI() + "/" + provider.getUuid())));
        assertEquals("Jean Pierre", response.get("full_name"));
        assertEquals("Jean", response.get("given_name"));
        assertEquals("", response.get("family_name"));
    }

    @Test public void bothNamesBlankIsRefused() throws Exception {
        assertExceptionOnRequest(newPostRequest(getURI(),
            new SimpleObject().add("given_name", " ").add("family_name", "")), "both names blank");
    }
}
