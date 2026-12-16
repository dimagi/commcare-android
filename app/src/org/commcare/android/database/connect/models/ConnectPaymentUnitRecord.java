package org.commcare.android.database.connect.models;

import org.commcare.android.storage.framework.Persisted;
import org.commcare.models.framework.Persisting;
import org.commcare.modern.database.Table;
import org.commcare.modern.models.MetaField;
import org.commcare.utils.JsonExtensions;
import org.javarosa.core.services.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;

@Table(ConnectPaymentUnitRecord.STORAGE_KEY)
public class ConnectPaymentUnitRecord extends Persisted implements Serializable {
    /**
     * Name of database that stores Connect payment units
     */
    public static final String STORAGE_KEY = "connect_payment_units";

    public static final String META_JOB_ID = "job_id";
    //NOTE: Server sends id, but local DB already using unit_id
    public static final String META_ID = "id";
    public static final String META_UNIT_ID = "unit_id";
    public static final String META_NAME = "name";
    public static final String META_TOTAL = "max_total";
    public static final String META_DAILY = "max_daily";
    public static final String META_AMOUNT = "amount";
    public static final String META_JOB_UUID = ConnectJobRecord.META_JOB_UUID;
    public static final String META_PAYMENT_UNIT_UUID = "payment_unit_id";
    public static final String META_DISPLAY_NAME = "display_name";

    public static final int NO_DAILY_LIMIT = -1;

    @Persisting(1)
    @MetaField(META_JOB_ID)
    private int jobId;

    @Persisting(2)
    @MetaField(META_UNIT_ID)
    private int unitId;

    @Persisting(3)
    @MetaField(META_NAME)
    private String name;

    @Persisting(4)
    @MetaField(META_TOTAL)
    private int maxTotal;

    @Persisting(5)
    @MetaField(META_DAILY)
    private int maxDaily;

    @Persisting(6)
    @MetaField(META_AMOUNT)
    private int amount;

    @Persisting(7)
    @MetaField(META_JOB_UUID)
    private String jobUUID;

    @Persisting(8)
    @MetaField(META_PAYMENT_UNIT_UUID)
    private String unitUUID;

    @Persisting(value = 9, nullable = true)
    @MetaField(META_DISPLAY_NAME)
    private String displayName;

    public ConnectPaymentUnitRecord() {

    }

    public static ConnectPaymentUnitRecord fromJson(JSONObject json, ConnectJobRecord job) {
        try {
        ConnectPaymentUnitRecord paymentUnit = new ConnectPaymentUnitRecord();

            paymentUnit.jobId = job.getJobId();
            paymentUnit.jobUUID = job.getJobUUID();

            paymentUnit.unitId = json.getInt(META_ID);
            paymentUnit.unitUUID = json.getString(META_PAYMENT_UNIT_UUID);

            paymentUnit.name = json.getString(META_NAME);
            paymentUnit.displayName = JsonExtensions.optNonBlankStringSafe(json, META_DISPLAY_NAME);
            paymentUnit.maxTotal = json.getInt(META_TOTAL);
            paymentUnit.maxDaily = JsonExtensions.optIntSafe(json, META_DAILY, NO_DAILY_LIMIT);
            paymentUnit.amount = json.getInt(META_AMOUNT);

            return paymentUnit;
        } catch(JSONException e) {
            Logger.exception("Error parsing Connect payment", e);
            return null;
        }
    }

    public static ConnectPaymentUnitRecord fromV31(ConnectPaymentUnitRecordV31 oldRecord) {
        ConnectPaymentUnitRecord paymentUnit = new ConnectPaymentUnitRecord();
        paymentUnit.jobId = oldRecord.getJobId();
        paymentUnit.jobUUID = oldRecord.getJobUUID();
        paymentUnit.unitId = oldRecord.getUnitId();
        paymentUnit.unitUUID = oldRecord.getUnitUUID();
        paymentUnit.name = oldRecord.getName();
        paymentUnit.maxTotal = oldRecord.getMaxTotal();
        paymentUnit.maxDaily = oldRecord.getMaxDaily();
        paymentUnit.amount = oldRecord.getAmount();
        paymentUnit.displayName = null;
        return paymentUnit;
    }

    public int getJobId() {
        return jobId;
    }

    public void setJobId(int jobId) {
        this.jobId = jobId;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return displayName != null ? displayName : name;
    }

    public int getMaxTotal() {
        return maxTotal;
    }

    public void setMaxTotal(int max) {
        maxTotal = max;
    }

    public int getMaxDaily() {
        return maxDaily;
    }

    public boolean hasDailyLimit() {
        return maxDaily != NO_DAILY_LIMIT;
    }

    public boolean isDailyLimitReached(int visitsToday) {
        return hasDailyLimit() && visitsToday >= maxDaily;
    }

    public int getAmount() {
        return amount;
    }

    public void setJobUUID(String jobUUID) {
        this.jobUUID = jobUUID;
    }

    public String getUnitUUID() {
        return unitUUID;
    }
}
