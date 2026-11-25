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

import org.junit.Before;
import org.junit.Test;
import org.openmrs.Concept;
import org.openmrs.ConceptName;
import org.openmrs.Encounter;
import org.openmrs.EncounterType;
import org.openmrs.Patient;
import org.openmrs.api.context.Context;
import org.openmrs.module.webservices.rest.SimpleObject;
import org.openmrs.module.webservices.rest.web.RequestContext;
import org.openmrs.web.test.BaseModuleWebContextSensitiveTest;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * EVO-48: client-generated UUIDs on create.  Calls the resources' create() against
 * core's standard test dataset; the HTTP status of each exception is mapped by
 * RestController (@ResponseStatus) and measured by the live table (evo-48/live48.sh).
 * Each test runs inside one rolled-back transaction, so the per-uuid lock and the
 * separate commits of a real request are tested only by the live table (row E6).
 */
public class ClientUuidCreateTest extends BaseModuleWebContextSensitiveTest {
    // Core's standard test dataset (standardTestDataset.xml).
    private static final String PATIENT = "da7f524f-27ce-4bb2-86d6-6d1d05312bd5";
    private static final String OTHER_PATIENT = "5946f880-b197-400b-9caa-a3c661d23041";
    private static final String PROVIDER = "c2299800-cca9-11e0-9572-0800200c9a66";

    private EncounterResource encounters;
    private PatientResource patients;
    private OrderResource orders;
    private RequestContext context;
    private String conceptUuid;

    @Before public void setUp() {
        for (String name : new String[] {"ADULTINITIAL", "ADULTRETURN"}) {
            if (Context.getEncounterService().getEncounterType(name) == null) {
                Context.getEncounterService().saveEncounterType(new EncounterType(name, "EVO-48 test"));
            }
        }
        Concept concept = new Concept();
        concept.addName(new ConceptName("EVO-48 note", Locale.ENGLISH));
        concept.setDatatype(Context.getConceptService().getConceptDatatypeByName("Text"));
        concept.setConceptClass(Context.getConceptService().getConceptClassByName("Misc"));
        conceptUuid = Context.getConceptService().saveConcept(concept).getUuid();

        encounters = new EncounterResource();
        patients = new PatientResource();
        orders = new OrderResource();
        context = new RequestContext();
        context.setRequest(new MockHttpServletRequest("POST", "/ws/rest/buendia/test"));
    }

    private static String newUuid() {
        return UUID.randomUUID().toString();
    }

    private SimpleObject obs(String uuid, String text) {
        SimpleObject o = new SimpleObject().add("concept_uuid", conceptUuid).add("value_text", text);
        return uuid == null ? o : o.add("uuid", uuid);
    }

    private SimpleObject encounter(String uuid, String patient, SimpleObject... obs) {
        SimpleObject e = new SimpleObject().add("patient_uuid", patient)
            .add("time", "2026-11-20T10:00:00.000Z");
        e.add("observations", new ArrayList<>(Arrays.asList(obs)));
        return uuid == null ? e : e.add("uuid", uuid);
    }

    private SimpleObject order(String uuid, String patient) {
        return new SimpleObject().add("uuid", uuid).add("patient_uuid", patient)
            .add("provider_uuid", PROVIDER).add("instructions", "EVO-48 paracetamol 1 g")
            .add("start_time", "2026-11-25T08:00:00.000Z");
    }

    private int encounterCount(String patientUuid) {
        Patient p = Context.getPatientService().getPatientByUuid(patientUuid);
        return Context.getEncounterService().getEncountersByPatient(p).size();
    }

    /** Makes a repeat read the stored row, not the object the first create left in the session. */
    private static void flushAndClear() {
        Context.flushSession();
        Context.clearSession();
    }

    private static Object field(Object json, String key) {
        return ((Map) json).get(key);
    }

    private static void assertConflict(Runnable create, String expected) {
        try {
            create.run();
            fail("expected UuidConflictException");
        } catch (UuidConflictException e) {
            assertTrue(e.getMessage(), e.getMessage().contains(expected));
        }
    }

    @Test public void encounterKeepsClientUuid() {
        String uuid = newUuid();
        Object json = encounters.create(encounter(uuid, PATIENT), context);
        assertEquals(uuid, field(json, "uuid"));
        assertNotNull(Context.getEncounterService().getEncounterByUuid(uuid));
    }

    @Test public void repeatedEncounterReturnsExistingAndAddsNoRow() {
        String uuid = newUuid();
        Object first = encounters.create(encounter(uuid, PATIENT, obs(null, "first")), context);
        int count = encounterCount(PATIENT);
        flushAndClear();
        Object second = encounters.create(encounter(uuid, PATIENT, obs(null, "first")), context);
        assertEquals(first, second);
        assertEquals(count, encounterCount(PATIENT));
        // D3: a different body with the same uuid returns the stored record too.
        Object third = encounters.create(encounter(uuid, PATIENT, obs(null, "other")), context);
        assertEquals(first, third);
        assertEquals(count, encounterCount(PATIENT));
    }

    @Test public void encounterUuidOfAnotherPatientIs409() {
        final String uuid = newUuid();
        encounters.create(encounter(uuid, PATIENT), context);
        final int count = encounterCount(OTHER_PATIENT);
        assertConflict(new Runnable() {
            public void run() { encounters.create(encounter(uuid, OTHER_PATIENT), context); }
        }, "an encounter of another patient");
        assertEquals(count, encounterCount(OTHER_PATIENT));
    }

    @Test public void encounterUuidOfAnObsIs409() {
        final String obsUuid = newUuid();
        encounters.create(encounter(newUuid(), PATIENT, obs(obsUuid, "x")), context);
        assertConflict(new Runnable() {
            public void run() { encounters.create(encounter(obsUuid, PATIENT), context); }
        }, "already belongs to an observation");
    }

    @Test public void obsKeepClientUuids() {
        String encounterUuid = newUuid(), a = newUuid(), b = newUuid();
        encounters.create(encounter(encounterUuid, PATIENT, obs(a, "a"), obs(b, "b")), context);
        assertEquals(encounterUuid, Context.getObsService().getObsByUuid(a).getEncounter().getUuid());
        assertEquals("b", Context.getObsService().getObsByUuid(b).getValueText());
    }

    @Test public void obsUuidOfAnEncounterIs409AndWritesNothing() {
        final String existing = newUuid(), fresh = newUuid();
        encounters.create(encounter(existing, PATIENT), context);
        assertConflict(new Runnable() {
            public void run() { encounters.create(encounter(fresh, PATIENT, obs(existing, "x")), context); }
        }, "already belongs to an encounter");
        assertEquals(null, Context.getEncounterService().getEncounterByUuid(fresh));
    }

    @Test public void patientKeepsClientUuid() {
        String uuid = newUuid(), obsUuid = newUuid();
        SimpleObject data = new SimpleObject().add("uuid", uuid).add("given_name", "Pat")
            .add("family_name", "Uuid").add("sex", "M");
        data.add("observations", new ArrayList<>(Collections.singletonList(obs(obsUuid, "initial"))));
        Object json = patients.create(data, context);
        assertEquals(uuid, field(json, "uuid"));
        assertEquals(uuid, Context.getObsService().getObsByUuid(obsUuid).getPerson().getUuid());
    }

    @Test public void repeatedPatientWithMsfIdReturnsExisting() {
        String uuid = newUuid();
        Object first = patients.create(patientData(uuid, "E48-T1"), context);
        flushAndClear();
        Object second = patients.create(patientData(uuid, "E48-T1"), context);
        assertEquals(first, second);
        assertEquals(1, Context.getPatientService().getPatientIdentifiers(
            "E48-T1", null, null, null, null).size());
    }

    @Test public void patientUuidOfAPersonIs409() {
        final String providerPerson = Context.getProviderService().getProviderByUuid(PROVIDER)
            .getPerson().getUuid();
        assertConflict(new Runnable() {
            public void run() { patients.create(patientData(providerPerson, null), context); }
        }, "already belongs to a person");
    }

    private SimpleObject patientData(String uuid, String msfId) {
        SimpleObject data = new SimpleObject().add("uuid", uuid).add("given_name", "Pat")
            .add("family_name", "Uuid").add("sex", "F");
        return msfId == null ? data : data.add("id", msfId);
    }

    @Test public void orderKeepsClientUuid() {
        String uuid = newUuid();
        Object json = orders.create(order(uuid, PATIENT), context);
        assertEquals(uuid, field(json, "uuid"));
        assertNotNull(Context.getOrderService().getOrderByUuid(uuid));
    }

    @Test public void repeatedOrderReturnsExisting() {
        String uuid = newUuid();
        Object first = orders.create(order(uuid, PATIENT), context);
        int count = encounterCount(PATIENT);
        flushAndClear();
        Object second = orders.create(order(uuid, PATIENT), context);
        assertEquals(first, second);
        assertEquals(count, encounterCount(PATIENT));  // no second order encounter
    }

    @Test public void orderUuidOfAnotherPatientIs409() {
        final String uuid = newUuid();
        orders.create(order(uuid, PATIENT), context);
        assertConflict(new Runnable() {
            public void run() { orders.create(order(uuid, OTHER_PATIENT), context); }
        }, "an order of another patient");
    }

    @Test public void orderUuidOfAnEncounterIs409() {
        final String encounterUuid = newUuid();
        encounters.create(encounter(encounterUuid, PATIENT), context);
        int count = encounterCount(PATIENT);
        assertConflict(new Runnable() {
            public void run() { orders.create(order(encounterUuid, PATIENT), context); }
        }, "already belongs to an encounter");
        assertEquals(count, encounterCount(PATIENT));  // the order's encounter was not written either
    }

    @Test(expected = InvalidObjectDataException.class) public void malformedUuidIs400() {
        encounters.create(encounter("not-a-uuid", PATIENT), context);
    }

    @Test public void createWithoutUuidStillWorks() {
        Object json = encounters.create(encounter(null, PATIENT), context);
        Encounter stored = Context.getEncounterService().getEncounterByUuid((String) field(json, "uuid"));
        assertNotNull(stored);
    }

    @Test public void otherResourcesStillRefuseUuid() {
        try {
            new LocationResource().create(new SimpleObject().add("uuid", newUuid())
                .add("name", "EVO-48 ward").add("parent_uuid", "8d6c993e-c2cc-11de-8d13-0010c6dffd0f"), context);
            fail("expected InvalidObjectDataException");
        } catch (InvalidObjectDataException e) {
            assertEquals("Property \"uuid\" is not allowed", e.getMessage());
        }
    }

    @Test public void nullUuidMeansNone() {
        SimpleObject data = encounter(null, PATIENT);
        data.put("uuid", null);
        Object json = encounters.create(data, context);
        assertNotNull(Context.getEncounterService().getEncounterByUuid((String) field(json, "uuid")));
    }

    @Test public void nullObsUuidMeansNone() {
        SimpleObject item = obs(null, "x");
        item.put("uuid", null);
        Object json = encounters.create(encounter(newUuid(), PATIENT, item), context);
        assertEquals(1, ((List) field(json, "observations")).size());
    }

    @Test(expected = InvalidObjectDataException.class) public void repeatWithoutPatientIs400() {
        String uuid = newUuid();
        encounters.create(encounter(uuid, PATIENT), context);
        flushAndClear();
        SimpleObject repeat = encounter(uuid, PATIENT);
        repeat.remove("patient_uuid");
        encounters.create(repeat, context);
    }

    @Test public void emptyOrNumericUuidIs400() {
        for (Object bad : new Object[] {"", 42}) {
            SimpleObject data = encounter(null, PATIENT);
            data.put("uuid", bad);
            try {
                encounters.create(data, context);
                fail("expected InvalidObjectDataException for " + bad);
            } catch (InvalidObjectDataException expected) { }
        }
    }

    @Test public void upperCaseUuidIsStoredLowerCase() {
        String uuid = newUuid();
        Object first = encounters.create(encounter(uuid.toUpperCase(), PATIENT), context);
        assertEquals(uuid, field(first, "uuid"));
        flushAndClear();
        assertEquals(first, encounters.create(encounter(uuid, PATIENT), context));
    }

    @Test public void obsUuidTwiceOrEqualToItsEncounterIs400() {
        String encounterUuid = newUuid(), obsUuid = newUuid();
        SimpleObject[][] bad = {
            {obs(obsUuid, "a"), obs(obsUuid, "b")},
            {obs(encounterUuid, "a")}};
        for (SimpleObject[] items : bad) {
            try {
                encounters.create(encounter(encounterUuid, PATIENT, items), context);
                fail("expected InvalidObjectDataException");
            } catch (InvalidObjectDataException expected) { }
            assertEquals(null, Context.getEncounterService().getEncounterByUuid(encounterUuid));
        }
    }

    @Test public void initialObsUuidConflictLeavesNoPatient() {
        final String existing = newUuid(), patientUuid = newUuid();
        encounters.create(encounter(existing, PATIENT), context);
        final SimpleObject data = patientData(patientUuid, null);
        data.add("observations", new ArrayList<>(Collections.singletonList(obs(existing, "x"))));
        assertConflict(new Runnable() {
            public void run() { patients.create(data, context); }
        }, "already belongs to an encounter");
        assertEquals(null, Context.getPersonService().getPersonByUuid(patientUuid));
    }

    @Test public void missingRegistrationTypeLeavesNoPatient() {
        EncounterType initial = Context.getEncounterService().getEncounterType("ADULTINITIAL");
        initial.setName("RENAMED");
        Context.getEncounterService().saveEncounterType(initial);
        String uuid = newUuid();
        try {
            patients.create(patientData(uuid, null), context);
            fail("expected InvalidObjectDataException");
        } catch (InvalidObjectDataException expected) { }
        assertEquals(null, Context.getPersonService().getPersonByUuid(uuid));
    }
}
