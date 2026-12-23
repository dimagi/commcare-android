package org.commcare.personalid.core.network.parser;

import org.commcare.personalid.core.model.PersonalIdSessionData;
import org.json.JSONException;
import org.json.JSONObject;

public interface PersonalIdApiResponseParser {
    void parse(JSONObject json, PersonalIdSessionData sessionData) throws JSONException;
}