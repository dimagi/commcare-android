package org.commcare.personalid.messaging;

import androidx.annotation.Nullable;

import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState;

import java.util.Collections;
import java.util.Date;
import java.util.List;

public class PersonalIdMessageChatData {
    private String messageId;
    private int type;
    private String message;
    private String userName;
    private Date timestamp;
    private int countUnread;
    private boolean isMessageRead;
    private final List<PersonalIdMessageAttachmentItem> attachments;
    private final boolean needsAppUpdate;
    @Nullable
    private final ConnectMessagingAttachmentState pendingDownloadState;
    @Nullable
    private final String format;

    // Constructor with parameters
    public PersonalIdMessageChatData(String messageId, int type, String message, String userName, Date timestamp, boolean isMessageRead) {
        this(messageId, type, message, userName, timestamp, isMessageRead, Collections.emptyList(), false, null);
    }

    public PersonalIdMessageChatData(String messageId, int type, String message, String userName, Date timestamp,
                                  boolean isMessageRead, List<PersonalIdMessageAttachmentItem> attachments,
                                  boolean needsAppUpdate,
                                  @Nullable ConnectMessagingAttachmentState pendingDownloadState) {
        this(messageId, type, message, userName, timestamp, isMessageRead, attachments, needsAppUpdate,
                pendingDownloadState, null);
    }

    public PersonalIdMessageChatData(String messageId, int type, String message, String userName, Date timestamp,
                                  boolean isMessageRead, List<PersonalIdMessageAttachmentItem> attachments,
                                  boolean needsAppUpdate,
                                  @Nullable ConnectMessagingAttachmentState pendingDownloadState,
                                  @Nullable String format) {
        this.format = format;
        this.messageId = messageId;
        this.type = type;
        this.message = message;
        this.userName = userName;
        this.timestamp = timestamp;
        this.isMessageRead = isMessageRead;
        this.attachments = attachments;
        this.needsAppUpdate = needsAppUpdate;
        this.pendingDownloadState = pendingDownloadState;
    }

    public List<PersonalIdMessageAttachmentItem> getAttachments() {
        return attachments;
    }

    public boolean needsAppUpdate() {
        return needsAppUpdate;
    }

    @Nullable
    public ConnectMessagingAttachmentState getPendingDownloadState() {
        return pendingDownloadState;
    }

    /** How the sender asked for the message to be shown, e.g. "card-html"; null for plain messages. */
    @Nullable
    public String getFormat() {
        return format;
    }

    public boolean isAwaitingDownload() {
        return pendingDownloadState != null;
    }

    public boolean hasRichContent() {
        // A card with no files still needs the rich row, to show its "can't be shown" notice
        return !attachments.isEmpty() || needsAppUpdate || isAwaitingDownload()
                || PersonalIdMessageCardSupport.isCard(format);
    }

    // Getters and setters
    public String getMessageId() {
        return messageId;
    }

    public int getType() {
        return type;
    }

    public void setType(int type) {
        this.type = type;
    }

    public Date getTimestamp() {
        return timestamp;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getUserName() {
        return userName;
    }

    public void setUserName(String userName) {
        this.userName = userName;
    }

    public int getCountUnread() {
        return countUnread;
    }

    public void setCountUnread(int countUnread) {
        this.countUnread = countUnread;
    }

    public boolean isMessageRead() {
        return isMessageRead;
    }

    public void setMessageRead(boolean messageRead) {
        isMessageRead = messageRead;
    }
}
