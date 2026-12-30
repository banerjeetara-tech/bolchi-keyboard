package box;
import android.app.*; import android.content.*; import android.os.*; import android.graphics.drawable.Icon;
/** am broadcast -n com.whatsapp/box.Answer --es who Rahul --es text "...": a message arrives. The Reply button of its notification comes back here and is written in the log. */
public class Answer extends BroadcastReceiver {
  static long time = 0;
  @Override public void onReceive(Context c, Intent i) {
    NotificationManager nm = c.getSystemService(NotificationManager.class); nm.createNotificationChannel(new NotificationChannel("m", "Messages", NotificationManager.IMPORTANCE_HIGH));
    Bundle r = RemoteInput.getResultsFromIntent(i);
    if (r != null) { android.util.Log.i("TRIAL", "SENT TO " + i.getStringExtra("who") + ": " + r.getCharSequence("reply")); nm.cancel(7); return; }
    String who = i.getStringExtra("who"); Person p = new Person.Builder().setName(who).setKey(who).build(), me = new Person.Builder().setName("You").build();
    PendingIntent pi = PendingIntent.getBroadcast(c, 5, new Intent(c, Answer.class).putExtra("who", who), PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Action a = new Notification.Action.Builder(Icon.createWithResource(c, android.R.drawable.ic_menu_send), "Reply", pi).addRemoteInput(new RemoteInput.Builder("reply").setLabel("Reply").build()).build();
    long now = System.currentTimeMillis();
    nm.notify(7, new Notification.Builder(c, "m").setSmallIcon(android.R.drawable.ic_dialog_email).setWhen(now).setShowWhen(true).setStyle(new Notification.MessagingStyle(me).addMessage(i.getStringExtra("text").replace('\u00a0', ' '), now, p)).addAction(a).build());
  }
}
