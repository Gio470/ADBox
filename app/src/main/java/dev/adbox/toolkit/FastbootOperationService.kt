package dev.adbox.toolkit

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager

/** Shared foreground lifetime for connections, recording and firmware operations. */
class FastbootOperationService:Service(){
    private var lock:PowerManager.WakeLock?=null
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onCreate(){super.onCreate();ensureChannel(this);lock=(getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"ADBox:ActiveOperation").apply{setReferenceCounted(false)}}
    // Held for as long as the service runs: when the phone sleeps, Android suspends its USB port and the connection is gone.
    @android.annotation.SuppressLint("WakelockTimeout")
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
        val title=synchronized(reasons){reasons.values.lastOrNull()?:"Connected"}
        val notification=notification(this,title,"",-1)
        try{startForeground(ID,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)}
        catch(e:IllegalStateException){android.util.Log.w("ADBox","Not allowed in the background",e);stopSelf();return START_NOT_STICKY}
        if(lock?.isHeld!=true)lock?.acquire()
        return START_NOT_STICKY
    }
    override fun onDestroy(){if(lock?.isHeld==true)lock?.release();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
    companion object{
        private const val CHANNEL="adbox-connections";private const val ID=42
        private val reasons=linkedMapOf<String,String>()
        private fun ensureChannel(context:Context){(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(CHANNEL,"Connections",NotificationManager.IMPORTANCE_LOW))}
        private fun notification(context:Context,title:String,text:String,percent:Int):Notification{
            ensureChannel(context)
            val open=PendingIntent.getActivity(context,0,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            return Notification.Builder(context,CHANNEL).setSmallIcon(R.drawable.ic_adbox_mark).setContentTitle(title).setContentText(text.ifBlank{null}).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).apply{if(percent==-2)setProgress(0,0,true)else if(percent>=0)setProgress(100,percent.coerceIn(0,100),false)}.build()
        }
        fun retain(context:Context,key:String,title:String){synchronized(reasons){reasons[key]=title};startService(context)}
        fun release(context:Context,key:String){val empty=synchronized(reasons){reasons.remove(key);reasons.isEmpty()};if(empty)context.stopService(Intent(context,FastbootOperationService::class.java))else startService(context)}
        /**
         * Android refuses this from the background. The operation itself must not fail over it. startForegroundService would also crash
         * the app when the operation ends before the service gets to show its notification.
         */
        private fun startService(context:Context){try{context.startService(Intent(context,FastbootOperationService::class.java))}catch(e:IllegalStateException){android.util.Log.w("ADBox","Foreground service not started",e)}}
        fun start(context:Context,title:String)=retain(context,"operation",title)
        fun stop(context:Context)=release(context,"operation")
        fun update(context:Context,title:String,text:String,percent:Int=-1){if(synchronized(reasons){reasons.isNotEmpty()})(context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID,notification(context,title,text,percent))}
    }
}
