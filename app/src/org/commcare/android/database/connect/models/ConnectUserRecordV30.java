package org.commcare.android.database.connect.models;

import org.commcare.android.storage.framework.Persisted;
import org.commcare.connect.core.utils.ConnectConstants;
import org.commcare.models.framework.Persisting;
import org.commcare.modern.database.Table;
import org.commcare.modern.models.MetaField;
import org.commcare.personalid.core.model.PersonalIdSessionData;

import java.util.Date;

import javax.annotation.Nullable;

@Table(ConnectUserRecordV30.STORAGE_KEY)
public class ConnectUserRecordV30 extends Persisted {

    public static final String STORAGE_KEY = "user_info";
    public static final String META_PIN = "pin";
    public static final String META_SECONDARY_PHONE_VERIFIED = "secondary_phone_verified";
    public static final String META_VERIFY_SECONDARY_PHONE_DATE = "verify_secondary_phone_by_date";
    public static final String META_EMAIL = "email";

    @Persisting(1)
    private String userId;

    @Persisting(2)
    private String password;

    @Persisting(3)
    private String name;

    @Persisting(4)
    private String primaryPhone;

    @Deprecated
    @Persisting(5)
    private String alternatePhone;

    @Persisting(6)
    private int registrationPhase;

    @Persisting(7)
    private Date lastPasswordDate;

    @Persisting(value = 8, nullable = true)
    private String connectToken;

    @Persisting(value = 9, nullable = true)
    private Date connectTokenExpiration;

    @Persisting(value = 10, nullable = true)
    @MetaField(META_PIN)
    private String pin;

    @Deprecated
    @Persisting(11)
    @MetaField(META_SECONDARY_PHONE_VERIFIED)
    private boolean secondaryPhoneVerified;

    @Deprecated
    @Persisting(12)
    @MetaField(META_VERIFY_SECONDARY_PHONE_DATE)
    private Date verifySecondaryPhoneByDate;

    @Persisting(value = 13, nullable = true)
    private String photo;

    @Persisting(value = 14)
    private boolean isDemo;

    @Persisting(value = 15)
    private String requiredLock = PersonalIdSessionData.PIN;

    @Persisting(value = 16)
    private boolean hasConnectAccess;

    @Persisting(value = 17, nullable = true)
    @MetaField(META_EMAIL)
    private String email;

    public ConnectUserRecordV30() {
        registrationPhase = ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED;
        lastPasswordDate = new Date();
        connectTokenExpiration = new Date();
        secondaryPhoneVerified = true;
        verifySecondaryPhoneByDate = new Date();
        alternatePhone = "";
    }

    public String getUserId() {
        return userId;
    }

    public String getPassword() {
        return password;
    }

    public String getName() {
        return name;
    }

    public String getPrimaryPhone() {
        return primaryPhone;
    }

    public int getRegistrationPhase() {
        return registrationPhase;
    }

    public Date getLastPasswordDate() {
        return lastPasswordDate;
    }

    public String getConnectToken() {
        return connectToken;
    }

    public Date getConnectTokenExpiration() {
        return connectTokenExpiration;
    }

    public String getPin() {
        return pin;
    }

    @Nullable
    public String getPhoto() {
        return photo;
    }

    public boolean isDemo() {
        return isDemo;
    }

    public String getRequiredLock() {
        return requiredLock;
    }

    public boolean hasConnectAccess() {
        return hasConnectAccess;
    }

    @Nullable
    public String getEmail() {
        return email;
    }

    public static ConnectUserRecordV30 fromV25(ConnectUserRecordV25 oldRecord) {
        ConnectUserRecordV30 newRecord = new ConnectUserRecordV30();
        newRecord.userId = oldRecord.getUserId();
        newRecord.password = oldRecord.getPassword();
        newRecord.name = oldRecord.getName();
        newRecord.primaryPhone = oldRecord.getPrimaryPhone();
        newRecord.pin = oldRecord.getPin();
        newRecord.alternatePhone = "";
        newRecord.registrationPhase = oldRecord.getRegistrationPhase();
        newRecord.lastPasswordDate = oldRecord.getLastPasswordDate();
        newRecord.connectToken = oldRecord.getConnectToken();
        newRecord.connectTokenExpiration = oldRecord.getConnectTokenExpiration();
        newRecord.secondaryPhoneVerified = true;
        newRecord.photo = oldRecord.getPhoto();
        newRecord.isDemo = oldRecord.isDemo();
        newRecord.requiredLock = oldRecord.getRequiredLock();
        newRecord.hasConnectAccess = oldRecord.hasConnectAccess();
        newRecord.email = null;
        return newRecord;
    }
}
