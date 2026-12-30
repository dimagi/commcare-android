package org.commcare.provider;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import androidx.annotation.NonNull;

import org.commcare.CommCareApplication;
import org.commcare.cases.model.Case;
import org.commcare.models.database.SqlStorage;
import org.commcare.android.database.user.models.ACase;
import org.commcare.utils.SessionUnavailableException;
import org.javarosa.core.reference.InvalidReferenceException;
import org.javarosa.core.reference.ReferenceManager;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Vector;

/**
 * The case data content provider defines the interface for external applications
 * to gain read only access to the current user's sandbox. External applications require
 * explicit permissions to access the content provider, and only data in the currently
 * logged in user's sandbox is provided.
 * 
 * The CaseDataAPI class is responsible for defining the data models and structures that
 * can be queried with the content provider.
 * 
 * Note that this content provider requires a permission to be granted for read access.
 * 
 * No write access is currently supported.
 * 
 * @author ctsims
 *
 */
public class CaseDataContentProvider extends ContentProvider {
    
    //Valid sql selectors
    private final HashMap<String, String> caseMetaIndexTable = new HashMap<>();
    
    
    //TODO: Caching - Use a cache table here or use an LRU or other system provided cache?
    
    @Override
    public String getType(@NonNull Uri uri) {
        int match = CaseDataAPI.UriMatch(uri);
        
        switch(match) {
        case CaseDataAPI.MetadataColumns.MATCH_CASES:
            return CaseDataAPI.MetadataColumns.CONTENT_TYPE;
        case CaseDataAPI.MetadataColumns.MATCH_CASE:
            return CaseDataAPI.MetadataColumns.CONTENT_TYPE_ITEM;
        case CaseDataAPI.DataColumns.MATCH_DATA:
            return CaseDataAPI.DataColumns.CONTENT_TYPE;
        case CaseDataAPI.IndexColumns.MATCH_INDEX:
            return CaseDataAPI.IndexColumns.CONTENT_TYPE;
        case CaseDataAPI.AttachmentColumns.MATCH_ATTACHMENTS:
            return CaseDataAPI.AttachmentColumns.CONTENT_TYPE;
        }
        
        return null;
    }


    @Override
    public boolean onCreate() {
        // Selection keys are matched case-insensitively, so index them
        // normalised: OWNER_ID is "owner_ID", the only metadata column
        // that is not already lowercase.
        caseMetaIndexTable.put(normalizeSelectionKey(CaseDataAPI.MetadataColumns.CASE_ID), Case.INDEX_CASE_ID);
        caseMetaIndexTable.put(normalizeSelectionKey(CaseDataAPI.MetadataColumns.CASE_TYPE), Case.INDEX_CASE_TYPE);
        caseMetaIndexTable.put(normalizeSelectionKey(CaseDataAPI.MetadataColumns.STATUS), Case.INDEX_CASE_STATUS);
        caseMetaIndexTable.put(normalizeSelectionKey(CaseDataAPI.MetadataColumns.OWNER_ID), Case.INDEX_OWNER_ID);
        return true;
    }

    static String normalizeSelectionKey(String key) {
        return key.toLowerCase(Locale.ROOT);
    }

    /**
     * Parses a case metadata selection such as "owner_id = ?" into the
     * storage index names and values to look up. Only the keys are
     * normalised; values keep their case, as ids are case-sensitive.
     *
     * @return a two-element array of index names and values, in order
     */
    static String[][] parseCaseMetadataSelection(String selection, String[] selectionArgs,
            Map<String, String> caseMetaIndexTable) {
        Vector<String> keys = new Vector<>();
        Vector<String> values = new Vector<>();
        int currentArgVal = 0;
        String[] selections = selection.split("(?i)\\sand\\s");
        for (String individualSelection : selections) {
            String[] parts = individualSelection.split("=", 2);

            if (parts.length != 2) { throw new RuntimeException("Malformed content provider selection string component: " + individualSelection); }
            String key = normalizeSelectionKey(parts[0].trim());
            if (!caseMetaIndexTable.containsKey(key)) {
                throw new RuntimeException("Invalid selection key for case metadata: " + key);
            }

            String indexName = caseMetaIndexTable.get(key);

            //remove any quotation marks and trim
            String value = parts[1].replace("\"", "").replace("'", "").trim();

            //replace all "?"'s with arguments
            while (value.contains("?")) {
                if (currentArgVal >= selectionArgs.length) { throw new RuntimeException("Selection string missing required arguments" + selection); }
                value = value.substring(0, value.indexOf("?")) + selectionArgs[currentArgVal] + value.substring(value.indexOf("?") + 1);
                currentArgVal++;
            }

            keys.add(indexName);
            values.add(value);
        }
        return new String[][]{keys.toArray(new String[keys.size()]), values.toArray(new String[values.size()])};
    }

    @Override
    public Cursor query(@NonNull Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        //first, determine whether we're logged in and whether we have a valid data set to even be iterating over.
        try {
            CommCareApplication.instance().getUserDbHandle();
        } catch(SessionUnavailableException sue) {
            //This implies that the user isn't logged in. In the future we should probably broadcast an intent
            //that notifies the other service to trigger a Login event.
            return null;
        }

        //Standard dispatcher following Android best practices
        int match = CaseDataAPI.UriMatch(uri);
        
        switch(match) {
        case CaseDataAPI.MetadataColumns.MATCH_CASES:
        case CaseDataAPI.MetadataColumns.MATCH_CASE:
            return queryCaseList(uri, selection, selectionArgs);
        case CaseDataAPI.DataColumns.MATCH_DATA:
            return queryCaseData(uri.getLastPathSegment());
        case CaseDataAPI.AttachmentColumns.MATCH_ATTACHMENTS:
            return queryCaseAttachments(uri.getLastPathSegment());
        case CaseDataAPI.IndexColumns.MATCH_INDEX:
            //Unimplemented
            return null;
        }
        throw new IllegalArgumentException("URI: " + uri.toString() +" is not a valid content path for CommCare Case Data");
    }
    



    //this is the complex case. Querying the full case database for metadata.
    private Cursor queryCaseList(Uri uri, String selection, String[] selectionArgs) {

        //Not cached yet. Long term this should be a priority.
        SqlStorage<ACase> storage = CommCareApplication.instance().getUserStorage(ACase.STORAGE_KEY, ACase.class);
        
        //What we'd really like to do here is raw DB queries, but sadly it looks like we don't actually index 
        //enough of the right fields for that, so we're going to deserialize the models. We'll consider 
        //revising this API
        
        MatrixCursor retCursor = new MatrixCursor(new String[] {CaseDataAPI.MetadataColumns._ID,
                                                                CaseDataAPI.MetadataColumns.CASE_ID, 
                                                                CaseDataAPI.MetadataColumns.CASE_NAME,
                                                                CaseDataAPI.MetadataColumns.CASE_TYPE,
                                                                CaseDataAPI.MetadataColumns.DATE_OPENED,
                                                                CaseDataAPI.MetadataColumns.LAST_MODIFIED,
                                                                CaseDataAPI.MetadataColumns.OWNER_ID,
                                                                CaseDataAPI.MetadataColumns.STATUS});
        
        //Allow for some selection processing, basically very simple AND filtering on indexes
        
        //If we don't have any selection args, skip all of this
        if(selection != null) {
            String[][] parsedSelection = parseCaseMetadataSelection(selection, selectionArgs, caseMetaIndexTable);
            Vector<String> keys = new Vector<>(Arrays.asList(parsedSelection[0]));
            Vector<String> values = new Vector<>(Arrays.asList(parsedSelection[1]));
        
            //If we're matching a specific case (or trying to), add that as well)
            if(CaseDataAPI.UriMatch(uri) != CaseDataAPI.MetadataColumns.MATCH_CASES)  {
                keys.add(ACase.INDEX_CASE_ID);
                values.add(uri.getLastPathSegment());
            }
            
            //Do the db records fetch (one at a time, so as to not overload our working memory)
            Vector<Integer> recordIds = storage.getIDsForValues(keys.toArray(new String[keys.size()]), values.toArray(new String[values.size()]));
            for(int i : recordIds) {
                Case c = storage.read(i);
                retCursor.addRow(new Object[] {c.getID(), c.getCaseId(), c.getName(), c.getTypeId(), c.getDateOpened(), c.getLastModified(), c.getUserId(), c.isClosed() ? "closed" : "open"});
            }
            return retCursor;
            
        }
        
        //Otherwise we either need to iterate over all cases, or just get back the one (these are actually both generalizations of the above
        //that should get centralized)

        //No Case
        if(CaseDataAPI.UriMatch(uri) == CaseDataAPI.MetadataColumns.MATCH_CASES)  {
            for(Case c: storage) {
                retCursor.addRow(new Object[] {c.getID(), c.getCaseId(), c.getName(), c.getTypeId(), c.getDateOpened(), c.getLastModified(), c.getUserId(), c.isClosed() ? "closed" : "open"});
            }
        } else {
            //Case defined.
            try {
                Case c = storage.getRecordForValue(ACase.INDEX_CASE_ID, uri.getLastPathSegment());
                retCursor.addRow(new Object[] {c.getID(), c.getCaseId(), c.getName(), c.getTypeId(), c.getDateOpened(), c.getLastModified(), c.getUserId(), c.isClosed() ? "closed" : "open"});
            } catch(NoSuchElementException nsee) {
                //No cases with a matching index.
                return retCursor;
            }
        }
        return retCursor;
    }

    /**
     *
     * @param caseId the caseId of the pertinent case
     * @return a Cursor over the multimedia attachments associated with this case
     */

    private Cursor queryCaseAttachments(String caseId) {

        //Demo only, we'll pull this out when we're doing this for real and centralize it/manage its lifecycle more carefully
        SqlStorage<ACase> storage = CommCareApplication.instance().getUserStorage(ACase.STORAGE_KEY, ACase.class);

        //Default projection.
        MatrixCursor retCursor = new MatrixCursor(new String[] {CaseDataAPI.DataColumns._ID,
                CaseDataAPI.DataColumns.CASE_ID,
                "attachment", "jr-source","file-source"});

        Case c;
        try {
            c = storage.getRecordForValue(ACase.INDEX_CASE_ID, caseId);
        } catch(NoSuchElementException nsee) {
            //No cases with a matching index.
            return retCursor;
        }
        int i = 0;

        Vector<String> attachments = c.getAttachments();

        for(String attachment: attachments) {

            String jrSource = c.getAttachmentSource(attachment);

            String fileSource;

            try {
                fileSource = ReferenceManager.instance().DeriveReference(jrSource).getLocalURI();
            } catch (InvalidReferenceException e) {
                e.printStackTrace();
                fileSource = "invalid";
            }

            retCursor.addRow(new Object[] {i, caseId, attachment, jrSource, fileSource});
            ++i;
        }

        return retCursor;

    }
    
    /**
     * Query the casedb for the key/value pairs for a specific case.
     */
    private Cursor queryCaseData(String caseId) {
        //Demo only, we'll pull this out when we're doing this for real and centralize it/manage its lifecycle more carefully
        SqlStorage<ACase> storage = CommCareApplication.instance().getUserStorage(ACase.STORAGE_KEY, ACase.class);
        
        //Default projection.
        MatrixCursor retCursor = new MatrixCursor(new String[] {CaseDataAPI.DataColumns._ID,
                                                                CaseDataAPI.DataColumns.CASE_ID, 
                                                                CaseDataAPI.DataColumns.DATUM_ID, 
                                                                CaseDataAPI.DataColumns.VALUE});

        Case c;
        try {
            c = storage.getRecordForValue(ACase.INDEX_CASE_ID, caseId);
        } catch(NoSuchElementException nsee) {
            //No cases with a matching index.
            return retCursor;
        }
        int i = 0;
        Hashtable<String, String> properties = c.getProperties();
        for(String key : properties.keySet()) {
            retCursor.addRow(new Object[] {i, caseId, key, c.getPropertyString(key)});
            ++i;
        }
        
        return retCursor;
    }


    /** All of the below are invalid due to the read-only nature of the content provider. It's not 100% clear from spec how to express
     * the read-only-ness. **/

    @Override
    public int update(@NonNull Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        // Case content provider is read only.
        //TODO: Throw an exception here? Read up on the spec 
        return 0;
    }

    @Override
    public int delete(@NonNull Uri uri, String selection, String[] selectionArgs) {
        // Case content provider is read only.
        return 0;
    }
    

    @Override
    public Uri insert(@NonNull Uri uri, ContentValues values) {
        // TODO Auto-generated method stub
        return null;
    }

}
