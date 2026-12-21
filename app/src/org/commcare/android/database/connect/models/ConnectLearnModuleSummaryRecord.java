package org.commcare.android.database.connect.models;

import org.commcare.android.storage.framework.Persisted;
import org.commcare.models.framework.Persisting;
import org.commcare.modern.database.Table;
import org.commcare.modern.models.MetaField;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.Serializable;
import java.util.Date;
import java.util.concurrent.TimeUnit;

@Table(ConnectLearnModuleSummaryRecord.STORAGE_KEY)
public class ConnectLearnModuleSummaryRecord extends Persisted implements Serializable {
    /**
     * Name of database that stores info for Connect learn modules
     */
    public static final String STORAGE_KEY = "connect_learn_modules";

    public static final String META_MODULE_ID = "module_id";
    public static final String META_SLUG = "slug";
    public static final String META_NAME = "name";
    public static final String META_DESCRIPTION = "description";
    public static final String META_ESTIMATE = "time_estimate";
    public static final String META_JOB_ID = "job_id";
    public static final String META_INDEX = "module_index";

    public static final String META_JOB_UUID = ConnectJobRecord.META_JOB_UUID;

    /**
     * Key the server sends the module id under, distinct from the {@link #META_MODULE_ID} column it
     * is stored in. Not a database field, so it is not a {@code META_} constant.
     */
    private static final String SERVER_ID = "id";
    private static final String SERVER_ESTIMATE_MINUTES = "time_estimate_minutes";

    /**
     * Stands in for the server id on modules migrated from before it was persisted, until the next
     * opportunities sync rewrites them.
     */
    public static final int UNKNOWN_MODULE_ID = 0;

    @Persisting(1)
    @MetaField(META_SLUG)
    private String slug;

    @Persisting(2)
    @MetaField(META_NAME)
    private String name;

    @Persisting(3)
    @MetaField(META_DESCRIPTION)
    private String description;

    @Persisting(4)
    @MetaField(META_ESTIMATE)
    private int timeEstimateHours;

    @Persisting(5)
    @MetaField(META_JOB_ID)
    private int jobId;

    @Persisting(6)
    @MetaField(META_INDEX)
    private int moduleIndex;

    @Persisting(7)
    private Date lastUpdate;

    @Persisting(8)
    @MetaField(META_JOB_UUID)
    private String jobUUID;

    /**
     * Server-assigned id for the module, matching {@link ConnectJobLearningRecord#getModuleId()}.
     * The only key that ties a completed-module record back to the module it completed.
     */
    @Persisting(9)
    @MetaField(META_MODULE_ID)
    private int moduleId;

    @Persisting(10)
    private int timeEstimateMinutes;

    public ConnectLearnModuleSummaryRecord() {

    }

    public static ConnectLearnModuleSummaryRecord fromJson(JSONObject json, int moduleIndex, ConnectJobRecord job) throws JSONException {
        ConnectLearnModuleSummaryRecord info = new ConnectLearnModuleSummaryRecord();
        info.moduleIndex = moduleIndex;
        info.slug = json.getString(META_SLUG);
        info.name = json.getString(META_NAME);
        info.description = json.getString(META_DESCRIPTION);
        info.timeEstimateHours = json.optInt(META_ESTIMATE);
        info.timeEstimateMinutes = json.optInt(SERVER_ESTIMATE_MINUTES, hoursToMinutes(info.timeEstimateHours));
        info.moduleId = json.getInt(SERVER_ID);
        info.lastUpdate = new Date();

        info.jobId = job.getJobId();
        info.jobUUID = job.getJobUUID();

        return info;
    }

    public static ConnectLearnModuleSummaryRecord fromV31(ConnectLearnModuleSummaryRecordV31 oldRecord) {
        ConnectLearnModuleSummaryRecord record = new ConnectLearnModuleSummaryRecord();
        record.slug = oldRecord.getSlug();
        record.name = oldRecord.getName();
        record.description = oldRecord.getDescription();
        record.timeEstimateHours = oldRecord.getTimeEstimate();
        record.timeEstimateMinutes = hoursToMinutes(oldRecord.getTimeEstimate());
        record.jobId = oldRecord.getJobId();
        record.moduleIndex = oldRecord.getModuleIndex();
        record.lastUpdate = oldRecord.getLastUpdate();
        record.jobUUID = oldRecord.getJobUUID();
        record.moduleId = oldRecord.getModuleId();
        return record;
    }

    private static int hoursToMinutes(int hours) {
        return (int)TimeUnit.HOURS.toMinutes(hours);
    }

    public void setJobId(int jobId) {
        this.jobId = jobId;
    }

    public int getModuleId() {
        return moduleId;
    }

    public String getSlug() {
        return slug;
    }

    public int getModuleIndex() {
        return moduleIndex;
    }

    public String getName() {
        return name;
    }

    public int getTimeEstimateHours() {
        return timeEstimateHours;
    }

    public int getTimeEstimateMinutes() {
        return timeEstimateMinutes;
    }

    public void setLastUpdate(Date lastUpdate) {
        this.lastUpdate = lastUpdate;
    }

    public void setJobUUID(String jobUUID) {
        this.jobUUID = jobUUID;
    }
}
