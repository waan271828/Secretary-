package com.secretary.planner

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

internal fun Context.privateMode() = Build.VERSION.SDK_INT>=30 && DeviceFeatures.prefs(this).getBoolean("lockPlanner",false)
internal fun Context.authenticate(success:()->Unit):CancellationSignal {
    val cancel=CancellationSignal()
    if(Build.VERSION.SDK_INT>=30){
        val auth=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        BiometricPrompt.Builder(this).setTitle("Unlock Secretary").setAllowedAuthenticators(auth).build()
            .authenticate(cancel,mainExecutor,object:BiometricPrompt.AuthenticationCallback(){
                override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){success()}
            })
    }
    return cancel
}
@Composable internal fun Unlock(activity:MainActivity,success:()->Unit){
    var attempt by remember{mutableIntStateOf(0)}
    DisposableEffect(attempt){
        val cancel=activity.authenticate(success)
        onDispose{cancel.cancel()}
    }
    Surface(Modifier.fillMaxSize()){
        Box(contentAlignment=Alignment.Center){MotionButton({attempt++}){Text("Unlock Secretary")}}
    }
}
@Composable internal fun PrivacyControl(activity:MainActivity,refresh:()->Unit){
    if(Build.VERSION.SDK_INT>=30){
        var locked by remember{mutableStateOf(activity.privateMode())}
        if(activity.getSystemService(KeyguardManager::class.java).isDeviceSecure){
            SettingToggle("Lock Secretary","Use strong biometrics or your device screen lock. Task previews and widget actions are hidden.",locked,{value->
                activity.authenticate {
                    locked=value
                    DeviceFeatures.prefs(activity).edit().putBoolean("lockPlanner",value).apply()
                    val flag=android.view.WindowManager.LayoutParams.FLAG_SECURE
                    if(value)activity.window.addFlags(flag)else activity.window.clearFlags(flag)
                    activity.getSystemService(android.app.NotificationManager::class.java).cancelAll()
                    refresh()
                }
            })
        }else Text("Set a device PIN to enable app lock.")
    }
}

internal object Diagnostics {
    fun record(c:Context,event:String){
        val prefs=c.getSharedPreferences("planner-health",0)
        val log=prefs.getString("log","").orEmpty()
        prefs.edit().putString("log",("${java.time.LocalDateTime.now().withNano(0)}  $event\n"+log)
            .lines().take(25).joinToString("\n")).apply()
    }
}
@Composable internal fun HourSettings(c:Context,start:String,end:String,label:String,from:Int,to:Int){
    val prefs=DeviceFeatures.prefs(c)
    var a by remember{mutableIntStateOf(prefs.getInt(start,from))}
    var b by remember{mutableIntStateOf(prefs.getInt(end,to))}
    val quiet=start=="quietStart"
    Text(label,style=MaterialTheme.typography.titleMedium)
    NumberChoice("From",a,(0..(if(quiet)23 else b-1)).toList()){a=it;prefs.edit().putInt(start,it).apply()}
    NumberChoice("Until",b,if(quiet)(0..23).toList()else (a+1..24).toList()){b=it;prefs.edit().putInt(end,it).apply()}
    if(quiet)Text("Equal hours turn quiet time off. Focus alarms are separate.")
}
