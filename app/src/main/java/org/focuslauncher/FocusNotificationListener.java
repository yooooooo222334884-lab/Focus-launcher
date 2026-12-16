package org.focuslauncher;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
public class FocusNotificationListener extends NotificationListenerService {
 @Override public void onNotificationPosted(StatusBarNotification sbn) { }
 @Override public void onNotificationRemoved(StatusBarNotification sbn) { }
}