package org.openmrs.projectbuendia.webservices.rest;

import org.openmrs.Person;
import org.openmrs.PersonName;
import org.openmrs.Provider;
import org.openmrs.api.context.Context;
import org.openmrs.validator.ValidateUtil;
import org.openmrs.module.webservices.rest.SimpleObject;
import org.openmrs.module.webservices.rest.web.RequestContext;
import org.openmrs.module.webservices.rest.web.annotation.Resource;
import org.openmrs.module.webservices.rest.web.representation.Representation;
import org.projectbuendia.openmrs.webservices.rest.RestController;

import java.util.Collection;

import static org.openmrs.projectbuendia.Utils.getRequiredString;

@Resource(
    name = RestController.PATH + "/providers",
    supportedClass = Provider.class,
    supportedOpenmrsVersions = "2.0.* - 9.*"
)
public class ProviderResource extends BaseResource<Provider> {
    public ProviderResource() {
        super("providers", Representation.DEFAULT);
        DbUtils.ensureRequiredObjectsExist();
    }

    @Override protected Collection<Provider> listItems(RequestContext context) {
        return providerService.getAllProviders(false /* include retired */);
    }

    @Override protected Provider createItem(SimpleObject data, RequestContext context) {
        String givenName = getRequiredString(data, "given_name");
        String familyName = getRequiredString(data, "family_name");
        String name = (givenName + " " + familyName).trim();
        if (name.isEmpty()) {
            throw new InvalidObjectDataException("Both name fields are empty");
        }

        // Core 2.x answers Provider.getName() from the provider's person only, and its
        // name validator needs a given name, so the provider gets a person whose blank
        // name parts are stored as "." (PatientResource.normalizeName), as for patients.
        Person person = new Person();
        person.addName(new PersonName(
            PatientResource.normalizeName(givenName), null,
            PatientResource.normalizeName(familyName)));
        person.setGender("U");
        Provider provider = new Provider();
        provider.setCreator(DbUtils.getAuthenticatedUser());
        provider.setPerson(person);
        provider.setName(name);
        // Validated before the person is saved, so a refused provider leaves no orphan person.
        // A name part is limited to the person_name column (given and family: 50 characters).
        ValidateUtil.validate(person);
        ValidateUtil.validate(provider);
        Context.getPersonService().savePerson(person);
        return providerService.saveProvider(provider);
    }

    @Override protected Provider retrieveItem(String uuid) {
        return providerService.getProviderByUuid(uuid);
    }

    @Override protected void populateJson(SimpleObject json, Provider provider, RequestContext context) {
        Person person = provider.getPerson();
        if (person == null) {
            // Core 2.x names a provider from its person only (Provider.getName() is null
            // without one); a fresh 2.x install has no person-less providers.
            json.add("full_name", "");
            return;
        }
        // Built from the name parts rather than PersonName.getFullName(), which follows
        // the site's name layout and would show the "." placeholder.  Providers created
        // elsewhere (LIME, O3) may have a middle name and no family name.
        String givenName = namePart(person.getGivenName());
        String middleName = namePart(person.getMiddleName());
        String familyName = namePart(person.getFamilyName());
        StringBuilder fullName = new StringBuilder();
        for (String part : new String[] {givenName, middleName, familyName}) {
            if (!part.isEmpty()) {
                fullName.append(fullName.length() > 0 ? " " : "").append(part);
            }
        }
        json.add("full_name", fullName.toString());
        json.add("given_name", givenName);
        json.add("family_name", familyName);
    }

    /** A stored name part as the tablet shows it: "" for a missing part or the "." placeholder. */
    private static String namePart(String stored) {
        String part = PatientResource.denormalizeName(stored);
        return part == null ? "" : part.trim();
    }
}
