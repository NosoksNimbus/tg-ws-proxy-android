package org.flowseal.tgwsproxy

import android.content.Context
import android.util.Log
import org.amnezia.awg.backend.GoBackend

private const val TAG = "WarpManager"

/**
 * The library's GoBackend runs PreUp/PostUp/PreDown/PostDown hooks through a
 * TunnelActionHandler; with the plain one-argument constructor it is null and starting a
 * tunnel crashes with a NullPointerException. We give it a handler that does nothing
 * (WARP configs have no hook scripts). Done by reflection so this does not depend on the
 * handler's exact method list or on how the library accepts it (constructor or setter).
 */
internal fun makeBackend(app: Context): GoBackend {
    try {
        val hCls = Class.forName("org.amnezia.awg.backend.TunnelActionHandler")
        val handler = java.lang.reflect.Proxy.newProxyInstance(
            hCls.classLoader, arrayOf(hCls),
            java.lang.reflect.InvocationHandler { _, m, _ ->
                when (m.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    else -> null
                }
            },
        )
        GoBackend::class.java.constructors.firstOrNull {
            it.parameterTypes.size == 2 &&
                it.parameterTypes[0] == Context::class.java &&
                it.parameterTypes[1] == hCls
        }?.let { return it.newInstance(app, handler) as GoBackend }

        // Older builds: one-arg constructor plus a setter.
        val b = GoBackend::class.java.constructors
            .first { it.parameterTypes.size == 1 && it.parameterTypes[0] == Context::class.java }
            .newInstance(app) as GoBackend
        GoBackend::class.java.methods.firstOrNull {
            it.name.contains("TunnelActionHandler", ignoreCase = true) &&
                it.parameterTypes.size == 1 && it.parameterTypes[0] == hCls
        }?.invoke(b, handler)
        return b
    } catch (e: Exception) {
        Log.w(TAG, "backend setup fallback: $e")
        // Last resort: in 2.3.7 the (Context, TunnelActionHandler) constructor is
        // the only one, so a null handler must never be passed.
        val hCls = Class.forName("org.amnezia.awg.backend.TunnelActionHandler")
        val ctor = GoBackend::class.java.constructors.first {
            it.parameterTypes.size == 2 && it.parameterTypes[1] == hCls
        }
        val handler = java.lang.reflect.Proxy.newProxyInstance(
            hCls.classLoader, arrayOf(hCls),
            java.lang.reflect.InvocationHandler { _, m, _ ->
                when (m.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Integer.TYPE -> 0
                    java.lang.Long.TYPE -> 0L
                    else -> null
                }
            },
        )
        return ctor.newInstance(app, handler) as GoBackend
    }
}
