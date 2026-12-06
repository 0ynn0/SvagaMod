package com.github.andreyasadchy.xtra.devtools

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.chuckerteam.chucker.api.ChuckerInterceptor
import okhttp3.Interceptor

/** Loaded reflectively by [DevTools]. */
@Suppress("unused")
object DebugDevTools : DevTools.Hooks {

    override val isAvailable: Boolean = true

    override fun install(application: Application) {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) = EnvironmentChip.show(activity)
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    override fun svagaInterceptors(context: Context): List<Interceptor> = listOf(
        ChuckerInterceptor.Builder(context.applicationContext)
            .redactHeaders("Authorization", "Cookie", "Set-Cookie")
            .build(),
    )

    override fun openMenu(context: Context) {
        val intent = Intent(context, DevToolsActivity::class.java)
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
