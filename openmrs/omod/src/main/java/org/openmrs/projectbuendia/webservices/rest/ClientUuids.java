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

import org.openmrs.Patient;
import org.openmrs.api.context.Context;
import org.openmrs.projectbuendia.Utils;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Client-generated UUIDs on create (EVO-48).  A tablet names a record before the
 * server has it, so a create it sends twice (a retry after a timeout) is stored
 * once.  Core keeps uuid unique per table, not across tables, so this class also
 * refuses a UUID that already names a record of another kind.
 */
public class ClientUuids {
    private static final Pattern CANONICAL = Pattern.compile(
        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final Object[] STRIPES = new Object[64];

    static {
        for (int i = 0; i < STRIPES.length; i++) STRIPES[i] = new Object();
    }

    private ClientUuids() { }

    /** Returns the UUID in lower case, or throws InvalidObjectDataException (HTTP 400). */
    public static String normalize(Object value) {
        if (!(value instanceof String)) {
            throw new InvalidObjectDataException("Property \"uuid\" must be a string");
        }
        String uuid = ((String) value).toLowerCase();
        if (!CANONICAL.matcher(uuid).matches()) {
            throw new InvalidObjectDataException(
                "Property \"uuid\" is not a UUID (8-4-4-4-12 hex digits): " + value);
        }
        return uuid;
    }

    /**
     * The lock that serialises the check-then-create for one UUID.  Buendia runs
     * one server in one JVM; core's unique uuid index backs this up.
     */
    public static Object lockFor(String uuid) {
        return STRIPES[Math.floorMod(uuid.hashCode(), STRIPES.length)];
    }

    /**
     * Throws UuidConflictException (HTTP 409) if the UUID already names a person
     * (a patient, or a provider's or user's person), an encounter, an observation or
     * an order.  Voided records count: their row still holds the uuid.  Called only
     * after the resource found no record of its own kind with this uuid.
     */
    public static void requireUnused(String uuid) {
        String found = findKind(uuid);
        if (found != null) {
            throw new UuidConflictException(String.format(
                "uuid %s already belongs to %s", uuid, found));
        }
    }

    /**
     * Throws UuidConflictException (HTTP 409) unless the posted "patient_uuid" names
     * the patient the existing record belongs to.
     */
    public static void requireSamePatient(Patient owner, Map data, String kind) {
        String posted = Utils.getRequiredString(data, "patient_uuid");
        String stored = owner == null ? null : owner.getUuid();
        if (stored == null || !stored.equalsIgnoreCase(posted)) {
            throw new UuidConflictException(String.format(
                "uuid %s already belongs to %s of another patient (%s)",
                data.get("uuid"), kind, stored));
        }
    }

    private static String findKind(String uuid) {
        if (Context.getPersonService().getPersonByUuid(uuid) != null) return "a person";
        if (Context.getEncounterService().getEncounterByUuid(uuid) != null) return "an encounter";
        if (Context.getObsService().getObsByUuid(uuid) != null) return "an observation";
        if (Context.getOrderService().getOrderByUuid(uuid) != null) return "an order";
        return null;
    }
}
